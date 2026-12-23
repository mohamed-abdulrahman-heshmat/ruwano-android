# margin_cut.py: the page test on a computer. Finds the faces as the phone does and cuts each with several margins.
# Needs, in this folder: pack_clean.raw (pack.py), r.npz (`y` = val_y.npy at pack_idx.npy), bg.raw (bgbank.py), and the detector.
import numpy as np,onnxruntime as ort,time
from PIL import Image
o=ort.SessionOptions(); o.intra_op_num_threads=4
det=ort.InferenceSession('face_detector_yunet_int8.onnx',o)
z=np.load('r.npz'); age,sex,race=z['y'].T; X=np.fromfile('pack_clean.raw',np.uint8).reshape(-1,128,128,3); BG=np.fromfile('bg.raw',np.uint8).reshape(-1,640,288,3)
rng=np.random.default_rng(5); sizes=(130,90,60,45,32)
def find(im):
    W,H=im.size; out=[]
    for y0 in(0,(H-426)//2,H-426):
        p=im.crop((0,y0,W,y0+426)).resize((540,639),Image.BILINEAR); a=np.zeros((640,544,3),np.float32); a[:639,:540]=np.asarray(p); r=det.run(None,{det.get_inputs()[0].name:a[:,:,::-1].transpose(2,0,1)[None].copy()})
        for i,st in enumerate((8,16,32)):
            c,ob,b=r[i].ravel(),r[i+3].ravel(),r[i+6].reshape(-1,4); s=np.sqrt(np.clip(c,0,1)*np.clip(ob,0,1)); n=544//st
            for j in np.where(s>=.5)[0]:
                cx,cy=(j%n+b[j,0])*st,(j//n+b[j,1])*st; w,h=np.exp(b[j,2:])*st; out.append((s[j],(cx-w/2)/1.5,(cy-h/2)/1.5+y0,(cx+w/2)/1.5,(cy+h/2)/1.5+y0))
    return sorted(out,reverse=True)
def cut(im,b,m):
    cx,cy=(b[1]+b[3])/2,(b[2]+b[4])/2; s=max(b[3]-b[1],b[4]-b[2])*(1+2*m)
    return np.asarray(im.transform((128,128),Image.AFFINE,(s/128,0,cx-s/2,0,s/128,cy-s/2),Image.BILINEAR if s<200 else Image.BICUBIC))
MS=(-.1,-.05,0,.05,.1,.15,.2,.3,.4); order=rng.permutation(1500); rows=[]; crops=[]; t0=time.time(); k=0
while k+5<=1500:
    im=Image.fromarray(BG[(k//5)%24]).resize((360,800),Image.BILINEAR); put=[]
    for s in sizes:
        for _ in range(300):
            x,y=int(rng.integers(0,360-s)),int(rng.integers(20,800-s))
            if all(x>=q[0]+q[2]+6 or q[0]>=x+s+6 or y>=q[1]+q[2]+6 or q[1]>=y+s+6 for q in put): break
        else: continue
        i=int(order[k+len(put)]); im.paste(Image.fromarray(X[i]).resize((s,s),Image.LANCZOS if s<128 else Image.BILINEAR),(x,y)); put.append((x,y,s,i))
    F=find(im)
    for x,y,s,i in put:
        b=next((b for b in F if x<(b[1]+b[3])/2<x+s and y<(b[2]+b[4])/2<y+s),None)
        if b is None: continue
        rows.append((i,s,(b[3]-b[1])/s,(b[4]-b[2])/s)); crops.append([cut(im,b,m) for m in MS])
    k+=5
R=np.array(rows); C=np.array(crops); print(len(R),'faces',round(time.time()-t0),'s; box w %.2f h %.2f of the picture'%(np.median(R[:,2]),np.median(R[:,3])))
np.savez('margcrops.npz',C=C,R=R,MS=np.array(MS))
