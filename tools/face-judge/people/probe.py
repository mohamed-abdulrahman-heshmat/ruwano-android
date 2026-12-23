"""probe.py <timm name> <px> <n train> <n test> [cuda|cpu]: a straight line on a model's own features: how much it already knows of women and men, before any training"""
import sys,time,numpy as np,torch
if len(sys.argv)>5 and sys.argv[5]=='cpu': torch.set_num_threads(4)
import tvstub,timm,data as D,sets
dev=sys.argv[5] if len(sys.argv)>5 else 'cuda'
n,P,NT,NV=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),int(sys.argv[4]); m=timm.create_model(n,pretrained=True,num_classes=0).to(dev).eval(); c=m.pretrained_cfg; mu,sd=[torch.tensor(c[k]).view(1,3,1,1).to(dev) for k in('mean','std')]
@torch.no_grad()
def feat(names,k,body):
    f=D.Faces(names); g=((f.y[:,0]>=0)&(f.y[:,1]!=1)&(f.y[:,3]>=(80 if body else 45))).nonzero().squeeze(1); g=g[torch.randperm(len(g),generator=torch.Generator().manual_seed(0))[:k]]; X=[];Y=[]
    for b in g.split(64):
        x,y=f.get(b); v=D.viewb(x,y,P,False,y[:,3]*.45) if body else D.view(x,y[:,4:8],P,torch.full((len(b),),.25),(y[:,3]*.45).clamp(max=200),rand=False); X.append(m((v.to(dev)-mu)/sd).float().cpu()); Y.append(y[:,0].cpu())
    return torch.cat(X),torch.cat(Y).float()
from sklearn.linear_model import LogisticRegression as LR
for w,tr,te,b in(('people',['body_train_a','body_train_b'],['body_test'],1),('faces',['miap_train_a','miap_train_b','ff_train'],['miap_test'],0)):
    t=time.time(); A,ya=feat(tr,NT,b); B,yb=feat(te,NV,b); s=A.std(0)+1e-6; u=A.mean(0); r=LR(C=.003,max_iter=300,class_weight='balanced').fit(((A-u)/s).numpy(),ya.numpy()); l=torch.from_numpy(r.decision_function(((B-u)/s).numpy())); print(n,w,{k:round(v,1) for k,v in sets.score(l,yb).items()},'%.0fs'%(time.time()-t),flush=True)
