"""pack224.py <n>: held-out people and faces as the app would cut them, 224 x 224 bytes, for Run.java on the phone"""
import sys,torch,numpy as np,data as D,sets
n=int(sys.argv[1]); torch.set_num_threads(3)
f=D.Faces(['body_test']); k=torch.from_numpy(np.load('clip_body_test.npz')['k'])[:n]; x,y=f.get(k); v=torch.cat([D.viewb(x[i:i+50],y[i:i+50],224,False,y[i:i+50,3]*.45).cpu() for i in range(0,n,50)]); a=[(v,y[:,0])]
for name in('miap_test','veil'):
    x,y=sets.faces(name); g=torch.randperm(len(x),generator=torch.Generator().manual_seed(0))[:n if name=='miap_test' else n//2]; x,y=x[g],y[g]; p=(y[:,3]*.45).clamp(max=200) if name=='miap_test' else torch.full((len(x),),90.)
    a.append((torch.cat([D.view(x[i:i+50],y[i:i+50,4:8],224,torch.full((len(x[i:i+50]),),.05),p[i:i+50],rand=False).cpu() for i in range(0,len(x),50)]),y[:,0]))
v=torch.cat([q[0] for q in a]); y=torch.cat([q[1] for q in a]); s=torch.cat([torch.full((len(q[1]),),i) for i,q in enumerate(a)])
(v*255).round().byte().permute(0,2,3,1).numpy().tofile('p224.raw'); np.savez('p224.npz',y=y.numpy(),s=s.numpy()); print(len(v))
