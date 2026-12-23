"""The held-out faces, looked at the way the app sees them; the same pictures for every model."""
import torch,data as D
_c={}
def cards(rect,seed,lo=.8,hi=1.3):
    """The picture cut by a card's edges close to the face, as on lists and shops."""
    g=torch.Generator().manual_seed(seed); f=96*D.FACE; q=torch.empty(len(rect),4).uniform_(lo,hi,generator=g)*f*torch.tensor([-1,-1,1,1.])+96
    r=rect.float(); return torch.cat([torch.maximum(r[:,:2],q[:,:2]),torch.minimum(r[:,2:],q[:,2:])],1)
def faces(n):
    if n not in _c:
        f=D.Faces([n]); x,y=f.get(torch.arange(len(f))); k=(y[:,0]>=0)&((y[:,2]>=2)|(y[:,2]<0));
        if n.startswith('miap'): k&=y[:,3]*.45>=18
        _c[n]=(x[k],y[k])
    return _c[n]
SETS=[('ff sharp','ff_validation',90,None),('ff 32px','ff_validation',32,None),('ff card','ff_validation',60,1),('real','miap_val',0,None),('real card','miap_val',0,2),('TEST real','miap_test',0,None),('veil','veil',90,None),('veil 32px','veil',32,None),('people','body_val',0,None),('TEST people','body_test',0,None)]
@torch.no_grad()
def run(model,P,name,px,seed,margin=.05,bs=64,flip=False,shift=((0,0),)):
    x,y=faces(name); out=[]
    r=y[:,4:8] if seed is None else cards(y[:,4:8],seed)
    p=torch.full((len(x),),float(px)) if px else (y[:,3]*.45).clamp(max=200)
    for i in range(0,len(x),bs):
        s=slice(i,i+bs); g=0
        for dx,dy in shift:
            v=D.view(x[s],r[s],P,torch.full((len(x[s]),),margin),p[s],rand=False,dx=dx,dy=dy)
            with torch.autocast(D.dev,enabled=False): a=model(v)[0]; a=(a+model(v.flip(3))[0])/2 if flip else a
            g=g+a.float()/len(shift)
        out.append(g.cpu())
    return torch.cat(out),y[:,0],p
def score(l,y):
    ok=(l>=0)==(y==1); w=ok[y==1].float().mean(); m=ok[y==0].float().mean(); r=l.argsort().argsort().float()+1; n1=(y==1).sum(); n0=(y==0).sum(); auc=(r[y==1].sum()-n1*(n1+1)/2)/(n1*n0)
    return dict(right=ok.float().mean().item()*100,women=w.item()*100,men=m.item()*100,auc=auc.item()*100)
def table(model,P,sets=None,**k):
    out={}
    for t,n,px,seed in SETS:
        if sets is not None and t not in sets: continue
        if t in ('people','TEST people'):
            try: out[t]=people(model,P,n)
            except FileNotFoundError: pass
            continue
        try: l,y,p=run(model,P,n,px,seed,**k)
        except FileNotFoundError: continue
        out[t]=score(l,y)
    return out
@torch.no_grad()
def people(model,P,n,bs=64,raw=False):
    if n not in _c:
        f=D.Faces([n]); k=(f.y[:,3]>=80).nonzero().squeeze(1); k=k[torch.randperm(len(k),generator=torch.Generator().manual_seed(0))[:5000]]; _c[n]=f.get(k)+(k,)
    x,y,k=_c[n]; L=[];C=[]
    for i in range(0,len(x),bs):
        v=D.viewb(x[i:i+bs],y[i:i+bs],P,False,y[i:i+bs,3]*.45)
        with torch.autocast(D.dev,enabled=False): g,a=model(v)
        L.append(g.float().cpu()); C.append((a.float().softmax(1) if a.min()<0 else a)[:,:2].sum(1).cpu())
    l,c=torch.cat(L),torch.cat(C); m=y[:,0]>=0; r=score(l[m],y[m,0]); r['adult as child']=(c[y[:,1]==0]>.5).float().mean().item()*100; r['young told']=(c[y[:,1]==1]>.5).float().mean().item()*100
    return (r,l,c,y,k) if raw else r
def show(t): return ' | '.join(f"{k} {v['right']:.1f} (w{v['women']:.0f} m{v['men']:.0f} auc{v['auc']:.1f}"+(f", grown-up taken for a child {v['adult as child']:.1f}, young told {v['young told']:.0f})" if 'young told' in v else ')') for k,v in t.items())
