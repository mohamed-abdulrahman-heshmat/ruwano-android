"""Whole people of the MIAP pictures: the marked box, widened by 0.15 each side and squeezed into 224 x 224.
cutb.py <split> -> body_<split>.bin/.npz: y (N,9) woman, child, -1, box height px (of 800), x0 y0 x1 y1 of the real picture in the cut, box w/h x 100; img: picture number; box in px"""
import sys,os,csv,collections,glob,numpy as np,cv2
from multiprocessing import Pool
S=224; W=.15; G={'Predominantly Feminine':1,'Predominantly Masculine':0,'Unknown':-1}; A={'Young':1,'Middle':0,'Older':0,'Unknown':-1}
def init(): cv2.setNumThreads(1)
def one(a):
    k,p,ps=a; im=cv2.imread(p)
    if im is None: return []
    h,w=im.shape[:2]; out=[]
    for x0,x1,y0,y1,g,c in ps:
        x0*=w;x1*=w;y0*=h;y1*=h; bw,bh=x1-x0,y1-y0
        if bh<.12*max(h,w) or bw<24 or bh<40 or (g<0 and c!=1): continue
        L,T,R,B=x0-W*bw,y0-W*bh,x1+W*bw,y1+W*bh; kx,ky=S/(R-L),S/(B-T); l,t,r,b=[int(v) for v in(max(L,0),max(T,0),min(R,w),min(B,h))]
        src=im[t:b,l:r]; fx,fy=min(1,kx),min(1,ky); small=cv2.resize(src,(max(1,round((r-l)*fx)),max(1,round((b-t)*fy))),interpolation=cv2.INTER_AREA)
        sx,sy=(r-l)/small.shape[1],(b-t)/small.shape[0]; M=np.float32([[kx*sx,0,(l-L)*kx],[0,ky*sy,(t-T)*ky]])
        c_=cv2.warpAffine(small,M,(S,S),flags=cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
        rect=[int(round(np.clip(v,0,S))) for v in(-L*kx,-T*ky,(w-L)*kx,(h-T)*ky)]
        out.append((cv2.imencode('.jpg',c_,[cv2.IMWRITE_JPEG_QUALITY,90])[1].tobytes(),[g,c,-1,int(bh)]+rect+[int(100*bw/bh)],k,[x0,y0,x1,y1]))
    return out
if __name__=='__main__':
    split=sys.argv[1]; per=collections.defaultdict(list)
    for r in csv.DictReader(open(f'miap/{split}.csv')):
        if r['IsDepictionOf']=='1' or r['IsGroupOf']=='1': continue
        per[r['ImageID']].append((float(r['XMin']),float(r['XMax']),float(r['YMin']),float(r['YMax']),G[r['GenderPresentation']],A[r['AgePresentation']]))
    part=sys.argv[2] if len(sys.argv)>2 else ''; fs=[f'miap/img/{split}/{i}.jpg' for i in open(f'part_{part}.txt').read().split()] if part else sorted(glob.glob(f'miap/img/{split}/*.jpg')); at=[];Y=[];I=[];BX=[];pos=0; name=f'body_{split}'+('_'+part if part else '')
    with open(name+'.bin','wb') as o,Pool(int(os.environ.get('N','4')),init) as p:
        for r in p.imap(one,((k,f,per[os.path.basename(f)[:-4]]) for k,f in enumerate(fs)),chunksize=32):
            for j,y,k,b in r: o.write(j); at.append((pos,len(j))); pos+=len(j); Y.append(y); I.append(k); BX.append(b)
    Y=np.array(Y,np.int32); np.savez(name+'.npz',at=np.array(at,np.int64),y=Y,img=np.array(I),box=np.array(BX,np.float32)); print(name,len(Y),'%.0f MB'%(pos/1e6),'women',(Y[:,0]==1).sum(),'men',(Y[:,0]==0).sum(),'children',(Y[:,1]==1).sum())
