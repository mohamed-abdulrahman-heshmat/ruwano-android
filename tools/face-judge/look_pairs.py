# recognise(): a found box, a little off in place and size, tried at 7 places; and places up to 20 px up and down for nearby()
# needs margcrops.npz (margin_cut.py) and r.npz (margin_run.py) beside it
import numpy as np
from PIL import Image
z=np.load('margcrops.npz'); C=z['C'][:,8]; R=z['R']; y=np.load('r.npz')['y']; rng=np.random.default_rng(1)
for c in range(4):
    v=R[:,c]
    if np.allclose(v,np.round(v)) and 1000<v.max()<1500: sex=y[v.astype(int),1]
def ints(size):
    s=int(round(size*1.8)); return s,[np.pad(np.asarray(Image.fromarray(im).resize((s,s),Image.BILINEAR).convert('L'),np.float64).cumsum(0).cumsum(1),((1,0),(1,0))) for im in C]
def look(I,s,size,dx,dy,k=1.0):
    h=size*k; w=size*.76*k; t=(s-h)/2+dy; l=(s-w)/2+dx
    ye=np.round(t+np.arange(9)*h/8).astype(int).clip(0,s); xe=np.round(l+np.arange(9)*w/8).astype(int).clip(0,s)
    b=(I[ye[1:]][:,xe[1:]]-I[ye[:-1]][:,xe[1:]]-I[ye[1:]][:,xe[:-1]]+I[ye[:-1]][:,xe[:-1]])/np.maximum(1,np.outer(np.diff(ye),np.diff(xe)))
    b=b.ravel(); b=b-b.mean(); return b/max(b.std(),1e-3)/8
AR=[(0,0),(0,2),(0,-2),(0,4),(0,-4),(2,0),(-2,0)]
for size in (30,48,70):
    s,Is=ints(size); n=len(C); L0=np.array([look(I,s,size,0,0) for I in Is],np.float32)
    A=np.array([[look(I,s,size,dx,dy) for dx,dy in AR] for I in Is],np.float32)
    a=rng.integers(0,n,60000); b=rng.integers(0,n,60000); ok=sex[a]!=sex[b]; a,b=a[ok],b[ok]
    f=np.einsum('ik,ijk->ij',L0[a],A[b]).max(1)
    print('face',size,'px, a man taken for a woman or the other way, % of pairs: at .93 tried around',round(100*float((f>=.93).mean()),3))
    # the same face, its box off by up to j px each way
    for j in(1,2,3):
        off=rng.integers(-j,j+1,(n,2)); K=np.array([[look(I,s,size,ox+dx,oy+dy) for dx,dy in AR] for I,(ox,oy) in zip(Is,off)],np.float32)
        g=np.einsum('ik,ijk->ij',L0,K); print('   box off up to',j,'px: known again %',round(100*float((g.max(1)>=.93).mean()),1),' without trying around',round(100*float((g[:,0]>=.93).mean()),1))
    V=np.array([[look(I,s,size,0,d) for d in range(-20,21,2)] for I in Is],np.float32)
    g=np.einsum('ik,ijk->ij',L0[a],V[b]); print('   nearby up to 8 / 20 px, other face at .93 %',round(100*float((g[:,6:15].max(1)>=.93).mean()),3),round(100*float((g.max(1)>=.93).mean()),3))
