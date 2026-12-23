"""Faces as the app's detector finds them, cut with much around them, into one file of JPEGs.
cut.py miap <split> | cut.py ff <train|validation>  ->  <name>.bin (JPEGs), <name>.npz: at (N,2) offset+length,
y (N,8): woman (-1 unknown), child (1/0/-1), FairFace age or -1, face px in an 800 px picture, x0 y0 x1 y1 of the real picture in the cut"""
import sys,os,csv,collections,glob,io,numpy as np,cv2
from multiprocessing import Pool
S=192; WIDE=0.6
G={'Predominantly Feminine':1,'Predominantly Masculine':0,'Unknown':-1}; A={'Young':1,'Middle':0,'Older':0,'Unknown':-1}
def init():
    global net; cv2.setNumThreads(1); net=cv2.FaceDetectorYN.create('yunet32.onnx','',(320,320),0.6,0.3,50)
def cut(im,b):
    h,w=im.shape[:2]; x,y,bw,bh=b[:4]; cx,cy=x+bw/2,y+bh/2; s=max(bw,bh)*(1+2*WIDE); r=1.0; src=im
    if s>1.6*S: r=S/s*1.4; src=cv2.resize(im,None,fx=r,fy=r,interpolation=cv2.INTER_AREA)
    k=S/s; M=np.float32([[k/r,0,S/2-cx*k],[0,k/r,S/2-cy*k]])
    c=cv2.warpAffine(src,M,(S,S),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
    rect=[int(round(np.clip(v,0,S))) for v in(S/2-cx*k,S/2-cy*k,S/2+(w-cx)*k,S/2+(h-cy)*k)]
    return cv2.imencode('.jpg',c,[cv2.IMWRITE_JPEG_QUALITY,92])[1].tobytes(),rect
def find(im): h,w=im.shape[:2]; net.setInputSize((w,h)); f=net.detect(im)[1]; return [] if f is None else f
def miap(a):
    p,ps=a; im=cv2.imread(p)
    if im is None: return []
    h,w=im.shape[:2]; out=[]
    for b in find(im):
        x,y,bw,bh=b[:4]; cx,cy=x+bw/2,y+bh/2
        if max(bw,bh)<20: continue
        own=[q for q in ps if q[0]*w<=cx<=q[1]*w and q[2]*h-.1*bh<=cy<=q[2]*h+(q[3]-q[2])*h*.6]
        if not own: continue
        own.sort(key=lambda q:abs(y-q[2]*h)+abs(cx-(q[0]+q[1])/2*w)*.5); o=own[0]
        if len(own)>1 and own[1][4]!=o[4]: continue
        if o[4]<0 and o[5]!=1: continue
        j,r=cut(im,b); out.append((j,[o[4],o[5],-1,int(max(bw,bh))]+r))
    return out
def ff(a):
    bts,age,sex=a; im=cv2.imdecode(np.frombuffer(bts,np.uint8),1); h,w=im.shape[:2]; f=find(im)
    f=[b for b in f if abs(b[0]+b[2]/2-w/2)<.15*w and abs(b[1]+b[3]/2-h/2)<.15*h]
    if not f: return []
    b=max(f,key=lambda b:b[2]*b[3]); j,r=cut(im,b); return [(j,[sex,int(age<=1),age,200]+r)]
if __name__=='__main__':
    kind,split=sys.argv[1:3]
    if kind=='miap':
        per=collections.defaultdict(list)
        for r in csv.DictReader(open(f'miap/{split}.csv')):
            if r['IsDepictionOf']=='1': continue
            per[r['ImageID']].append((float(r['XMin']),float(r['XMax']),float(r['YMin']),float(r['YMax']),G[r['GenderPresentation']] if r['IsGroupOf']=='0' else -1,A[r['AgePresentation']]))
        part=sys.argv[3] if len(sys.argv)>3 else ''; fs=[f'miap/img/{split}/{i}.jpg' for i in open(f'part_{part}.txt').read().split()] if part else sorted(glob.glob(f'miap/img/{split}/*.jpg')); jobs=((f,per[os.path.basename(f)[:-4]]) for f in fs); fn=miap
    else:
        import pandas as pd
        def rows():
            for f in sorted(glob.glob(f'ffw/{split}-*.parquet')):
                d=pd.read_parquet(f)
                for im,a,g in zip(d.image,d.age,d.gender): yield im['bytes'],int(a),int(g)
        jobs=rows(); fn=ff
    name=f'{kind}_{split}'+('_'+sys.argv[3] if len(sys.argv)>3 else ''); at=[];Y=[];pos=0
    with open(name+'.bin','wb') as o, Pool(int(os.environ.get('N','5')),init) as p:
        for r in p.imap(fn,jobs,chunksize=32):
            for j,y in r: o.write(j); at.append((pos,len(j))); pos+=len(j); Y.append(y)
    Y=np.array(Y,np.int32); np.savez(name+'.npz',at=np.array(at,np.int64),y=Y)
    print(name,len(Y),'%.0f MB'%(pos/1e6),'women',(Y[:,0]==1).sum(),'men',(Y[:,0]==0).sum(),'children',(Y[:,1]==1).sum())
