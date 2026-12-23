"""logits.py: every held-out face and person judged by the shipped small net (128, processor) and the new large one; saved for bars.py"""
import sys,torch,numpy as np,data as D,sets; from fuse_load import load; from onnxm import M
torch.cuda.set_per_process_memory_fraction(.6); big,P=load('clipm:vit_medium_patch32_clip_224.tinyclip_laion400m:224'); ms=M('../../../app/src/main/assets/models/face_judge.onnx'); o={}
@torch.no_grad()
def ask(v): g,a=big(v.to(D.dev)); return g.float().cpu(),a.float().softmax(1)[:,:2].sum(1).cpu()
N=int(sys.argv[1])
for n in('body_val','body_test'):
    f=D.Faces([n]); k=((f.y[:,0]>=0)&(f.y[:,3]>=80)).nonzero().squeeze(1); k=k[torch.randperm(len(k),generator=torch.Generator().manual_seed(1))[:N]]; x,y=f.get(k); r=[ask(D.viewb(x[i:i+64],y[i:i+64],P,False,y[i:i+64,3]*.45)) for i in range(0,len(x),64)]
    o[n]=np.stack([torch.cat([q[0] for q in r]).numpy(),torch.cat([q[1] for q in r]).numpy(),y[:,0].numpy(),y[:,1].numpy()])
for t,name,px,seed in sets.SETS:
    if t not in('ff sharp','ff 32px','real','TEST real'): continue
    x,y=sets.faces(name); g=torch.randperm(len(x),generator=torch.Generator().manual_seed(1))[:N]; x,y=x[g],y[g]; p=torch.full((len(x),),float(px)) if px else (y[:,3]*.45).clamp(max=200); S=[];B=[]
    for i in range(0,len(x),64):
        c=lambda Q:D.view(x[i:i+64],y[i:i+64,4:8],Q,torch.full((len(x[i:i+64]),),.05),p[i:i+64],rand=False)
        S.append(ms(c(128))[0]); B.append(ask(c(P))[0])
    o[t]=np.stack([torch.cat(S).numpy(),torch.cat(B).numpy(),y[:,0].numpy()])
np.savez('logits.npz',**o); print({k:v.shape for k,v in o.items()})
