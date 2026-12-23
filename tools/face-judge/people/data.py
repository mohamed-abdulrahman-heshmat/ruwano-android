"""data.py: loads the cut faces and people and shows them as a screen does: small, soft, cut off, on a page"""
import numpy as np,cv2,torch,torch.nn.functional as F,math
from concurrent.futures import ThreadPoolExecutor
dev='cuda' if torch.cuda.is_available() else 'cpu'
FACE=1/2.2  # the longer side of the detector's box in a cut
cv2.setNumThreads(1); pool=ThreadPoolExecutor(8)
class Faces:
    """The cuts of one or more files, as JPEGs in memory."""
    def __init__(s,names):
        s.b=[];y=[]
        for n in names:
            d=np.load(n+'.npz'); raw=np.memmap(n+'.bin',np.uint8,'r'); s.b+=[(raw,int(a),int(l)) for a,l in d['at']]; q=d['y'].copy()
            if n.startswith('miap') or n.startswith('oi'): q[q[:,1]==1,1]=-1 if n.startswith('miap') else 1
            q=q[:,:8]; y.append(np.concatenate([q,np.full((len(q),1),0 if n.startswith('ff') else 2 if n.startswith('body') else 1),d['y'][:,8:9] if n.startswith('body') else np.full((len(q),1),100)],1))
        s.y=torch.from_numpy(np.concatenate(y)).long()
    def __len__(s): return len(s.b)
    def pic(s,i): r,a,l=s.b[i]; return cv2.imdecode(np.asarray(r[a:a+l]),1)
    def get(s,idx):
        x=np.stack(list(pool.map(lambda i:s.pic(i)[:,:,::-1],[int(i) for i in idx])))
        return torch.from_numpy(x.copy()),s.y[idx]
BG=torch.from_numpy(np.fromfile('bg.raw',np.uint8).reshape(-1,640,288,3).copy())
U=lambda B,a,b:torch.empty(B,device=dev).uniform_(a,b)
_bank={}
def bank(P):
    """Pieces of real screens, ready on the card."""
    if P not in _bank:
        g=torch.Generator().manual_seed(5); o=[]
        for _ in range(1500):
            k=int(torch.randint(len(BG),(1,),generator=g)); z=int(torch.randint(40,280,(1,),generator=g)); a=int(torch.randint(0,640-z,(1,),generator=g)); b=int(torch.randint(0,288-z,(1,),generator=g))
            o.append((F.interpolate(BG[k,a:a+z,b:b+z].permute(2,0,1)[None].float(),size=(P,P),mode='bilinear')).byte())
        _bank[P]=torch.cat(o).to(dev)
    return _bank[P]
def backs(B,P,rand):
    """What is around a picture on a page: mostly one light or dark colour, else a piece of a real screen."""
    if not rand: return torch.full((B,3,P,P),.97,device=dev)
    c=torch.where(torch.rand(B,1,device=dev)<.7,U(B,.9,1.).view(B,1),U(B,0,.25).view(B,1)).expand(B,3).clone(); t=torch.rand(B,device=dev)<.25; c[t]=torch.rand(int(t.sum()),3,device=dev)
    g=c.view(B,3,1,1).expand(B,3,P,P).clone(); w=torch.rand(B,device=dev)<.3; n=int(w.sum())
    if n: k=bank(P); g[w]=k[torch.randint(0,len(k),(n,),device=dev)].float()/255
    return g
STEPS=torch.tensor([14,17,20,24,28,33,39,46,55,66,80,96,120,150,400])
def soften(x,px,P,quick=False):
    """Each picture down to px[i] pixels and up again to P."""
    out=torch.empty(x.shape[0],3,P,P,device=dev); px=px.round().long().clamp(10,400)
    px=torch.where(px>=P,torch.full_like(px,P),px)
    if quick: px=STEPS.to(px.device)[(px.view(-1,1).float().log()-STEPS.to(px.device).float().log()).abs().argmin(1)].clamp(max=P)
    for s in px.unique():
        m=px==s; d=F.interpolate(x[m],size=(int(s),int(s)),mode='bilinear',antialias=True,align_corners=False)
        out[m]=d if s==P else F.interpolate(d,size=(P,P),mode='bilinear',align_corners=False)
    return out
def light(v):
    B=len(v)
    k=torch.rand(B,device=dev)<.15; v[k]=v[k].mean(1,keepdim=True)
    c=U(B,.6,1.4).view(B,1,1,1); b=U(B,.65,1.35).view(B,1,1,1); mu=v.mean((1,2,3),keepdim=True); v=((v-mu)*c+mu)*b
    t=torch.rand(B,device=dev)<.3; v[t]=v[t]*(1+torch.empty(int(t.sum()),3,1,1,device=dev).uniform_(-.25,.25)); v=v.clamp(1e-4,1)**U(B,.75,1.35).view(B,1,1,1)
    return v
def view(x,rect,P,m,facepx,rand=True,cutp=.4,roundp=.15,dx=0.,dy=0.):
    """x: uint8 cuts (B,192,192,3); the box widened by m (tensor) each side, the face facepx (tensor) pixels long on the screen, made P x P."""
    B=len(x); x=x.to(dev,non_blocking=True).permute(0,3,1,2).float()/255; m=m.to(dev); H=P if rand else int(P*1.5)
    side=FACE*(1+2*m)
    if rand: side=side*U(B,.92,1.08); tx=FACE*2*U(B,-.06,.06); ty=FACE*2*U(B,-.06,.06); an=U(B,-.25,.25)*(torch.rand(B,device=dev)<.6); fl=(torch.rand(B,device=dev)<.5).float()*2-1
    else: tx=torch.full((B,),FACE*2*dx,device=dev); ty=torch.full((B,),FACE*2*dy,device=dev); an=torch.zeros(B,device=dev); fl=torch.ones(B,device=dev)
    th=torch.zeros(B,2,3,device=dev); th[:,0,0]=side*torch.cos(an)*fl; th[:,0,1]=-side*torch.sin(an); th[:,0,2]=tx; th[:,1,0]=side*torch.sin(an)*fl; th[:,1,1]=side*torch.cos(an); th[:,1,2]=ty
    g=F.affine_grid(th,(B,3,H,H),align_corners=False); v=F.grid_sample(x,g,padding_mode='border',align_corners=False)
    r=rect.to(dev).float()/192*2-1 # x0 y0 x1 y1 of the real picture, -1..1 of the cut
    if rand:
        # a card or an avatar shows a part of the picture: its edges anywhere from a little inside the face to far out
        c=torch.rand(B,device=dev)<cutp; f=FACE
        q=torch.stack([-f*U(B,.72,2.4),-f*U(B,.72,2.4),f*U(B,.72,2.4),f*U(B,.72,2.4)],1); lo=torch.maximum(r[:,:2],q[:,:2]); hi=torch.minimum(r[:,2:],q[:,2:]); r=torch.where(c.view(B,1),torch.cat([lo,hi],1),r)
    gx,gy=g[...,0],g[...,1]; e=lambda t:t.view(B,1,1)
    ok=(gx>=e(r[:,0]))&(gx<=e(r[:,2]))&(gy>=e(r[:,1]))&(gy<=e(r[:,3]))
    if rand:
        c=torch.rand(B,device=dev)<roundp; R=FACE*U(B,.95,2.); cx=FACE*U(B,-.2,.2); cy=FACE*U(B,-.2,.3); ok=ok&(~e(c)|((gx-e(cx))**2+(gy-e(cy))**2<=e(R)**2))
    ok=ok[:,None].float(); v=v*ok+backs(B,H,rand)*(1-ok)
    if rand:
        v=light(v)
    v=soften(v,facepx.to(dev)*(1+2*m)*(U(B,.9,1.1) if rand else 1),P,rand)
    if rand: v=v+torch.randn_like(v)*(U(B,0,.04)*(torch.rand(B,device=dev)<.4)).view(B,1,1,1)
    return v.clamp(0,1)
def cloth(x):
    """A head cloth drawn over the hair: all outside an oval around the face is one soft fabric. For women and men alike."""
    B=len(x); S=x.shape[1]; yy,xx=torch.meshgrid(torch.linspace(-1,1,S,device=dev),torch.linspace(-1,1,S,device=dev),indexing='ij'); f=FACE; a=(f*U(B,.62,.8)).view(B,1,1); b=(f*U(B,.72,.9)).view(B,1,1); cy=(f*U(B,.0,.12)).view(B,1,1)
    inn=torch.sigmoid((1-torch.sqrt((xx/a)**2+((yy-cy)/b)**2))*14); out=torch.sigmoid((1-torch.sqrt((xx/(a*U(B,1.35,1.7).view(B,1,1)))**2+((yy-cy).clamp(max=0)/(b*U(B,1.25,1.5).view(B,1,1)))**2))*18)
    c=torch.rand(B,3,1,1,device=dev)**1.3*255; s=F.interpolate(torch.randn(B,1,9,9,device=dev),size=(S,S),mode='bicubic')*U(B,8,30).view(B,1,1,1); w=(out*(1-inn))[...,None]; return (x*(1-w)+(c+s).clamp(0,255).permute(0,2,3,1)*w).byte()
def train_batch(F_,idx,P,lo=-.05,hi=.45):
    x,y=F_.get(idx); B=len(idx); m=torch.empty(B).uniform_(lo,hi); px=torch.exp(torch.empty(B).uniform_(math.log(16),math.log(150))); return view(x,y[:,4:8],P,m,px),y.to(dev)

BW=1/1.3 # the marked box in a cut of a person
def viewb(x,y,P,rand=True,hpx=None):
    """People (B,224,224,3), y as Faces gives it: the box squeezed into P x P, as the app sends it; hpx: its height on the screen."""
    B=len(x); x=x.to(dev,non_blocking=True).permute(0,3,1,2).float()/255; y=y.to(dev); asp=y[:,9].float()/100
    if rand:
        l,t,r,b=[-BW+U(B,-.16,.16)*BW*k for k in(1,.6)]+[BW+U(B,-.16,.16)*BW*k for k in(1,1)]
        c=torch.rand(B,device=dev)<.35; b=torch.where(c,-BW+2*BW*U(B,.35,1.),b); c=torch.rand(B,device=dev)<.12; l=torch.where(c,-BW+2*BW*U(B,0,.4),l); c=torch.rand(B,device=dev)<.12; r=torch.where(c,BW-2*BW*U(B,0,.4),r)
        fl=(torch.rand(B,device=dev)<.5).float()*2-1; hpx=torch.exp(U(B,math.log(50),math.log(500)))
    else: l=t=torch.full((B,),-BW*1.05,device=dev); r=b=-l; fl=torch.ones(B,device=dev); hpx=hpx.to(dev)
    th=torch.zeros(B,2,3,device=dev); th[:,0,0]=(r-l)/2*fl; th[:,0,2]=(l+r)/2; th[:,1,1]=(b-t)/2; th[:,1,2]=(t+b)/2
    g=F.affine_grid(th,(B,3,P,P),align_corners=False); v=F.grid_sample(x,g,padding_mode='border',align_corners=False); q=y[:,4:8].float()/224*2-1; e=lambda z:z.view(B,1,1)
    ok=((g[...,0]>=e(q[:,0]))&(g[...,0]<=e(q[:,2]))&(g[...,1]>=e(q[:,1]))&(g[...,1]<=e(q[:,3])))[:,None].float(); v=v*ok+backs(B,P,rand)*(1-ok)
    if rand: v=light(v)
    s=hpx*(b-t)/(2*BW); w=s*asp.clamp(.2,2)*(r-l)/(b-t); return soften(v,torch.sqrt(s*w),P,rand).clamp(0,1)
