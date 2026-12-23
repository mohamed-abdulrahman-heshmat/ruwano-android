"""compare.py <big tag:name:px> [<small tag:name:px | shipped>] : the same held-out pictures today's app was measured on (1500 people, 1500 faces a set)"""
import sys,torch,numpy as np,data as D,sets; from fuse_load import load
torch.cuda.set_per_process_memory_fraction(.6)
sh=lambda r:'%.1f (women %.1f, men %.1f, auc %.1f)'%(r['right'],r['women'],r['men'],r['auc'])
@torch.no_grad()
def ask(m,v): return torch.cat([m(v[i:i+64].to(D.dev))[0].float().cpu() for i in range(0,len(v),64)])
big,P=load(sys.argv[1]); S=sys.argv[2] if len(sys.argv)>2 else 'shipped'
if S=='shipped':
    from onnxm import M; ms=M('../../../app/src/main/assets/models/face_judge.onnx'); sp=128; small=lambda v:ms(v)[0]
else: ms,sp=load(S); small=lambda v:ask(ms,v)
z=np.load('clip_body_test.npz'); f=D.Faces(['body_test']); k=torch.from_numpy(z['k']); x,y=f.get(k); l=torch.cat([ask(big,D.viewb(x[i:i+64],y[i:i+64],P,False,y[i:i+64,3]*.45)) for i in range(0,len(x),64)]); c=torch.from_numpy(z['l'])
print('people',len(k),'| before',sh(sets.score(c,y[:,0])),'| new',sh(sets.score(l,y[:,0])),flush=True); np.savez('new_body.npz',l=l.numpy(),y=y[:,0].numpy(),c=c.numpy())
for t,name,px,seed in sets.SETS:
    if t not in ('TEST real','ff 32px','ff card','veil','veil 32px'): continue
    x,y=sets.faces(name); g=torch.randperm(len(x),generator=torch.Generator().manual_seed(0))[:1500]; x,y=x[g],y[g]; r=y[:,4:8] if seed is None else sets.cards(y[:,4:8],seed); p=torch.full((1500,),float(px))[:len(x)] if px else (y[:,3]*.45).clamp(max=200)
    cut=lambda Q:torch.cat([D.view(x[i:i+64],r[i:i+64],Q,torch.full((len(x[i:i+64]),),.05),p[i:i+64],rand=False).cpu() for i in range(0,len(x),64)])
    a=small(cut(sp)); b=ask(big,cut(P)); Y=y[:,0]; print(t,len(x),'| small',sh(sets.score(a,Y)),'| large',sh(sets.score(b,Y)),flush=True)
    for bar in(1.5,2.5,4.): u=a.abs()<bar; print('    asked again under',bar,'%.0f%%'%(u.float().mean()*100),*('| weight %.1f: %s'%(w,sh(sets.score(torch.where(u,(1-w)*a+w*b,a),Y))) for w in(.5,.7,1.)),flush=True)
