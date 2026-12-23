"""Pictures of one clear person from Wikimedia Commons, labelled by their category. cutv.py -> veil_train/veil_val .bin .npz; every 4th picture is held out"""
import glob,os,json,numpy as np,cv2,hashlib
from cut import init,find,cut; from multiprocessing import Pool
def one(a):
    p,g=a; im=cv2.imread(p)
    if im is None or max(im.shape)<200: return p,None
    f=sorted(find(im),key=lambda b:-b[2]*b[3])
    if not f or f[0][-1]<.75 or max(f[0][2:4])<36 or (len(f)>1 and f[1][2]*f[1][3]>.4*f[0][2]*f[0][3]): return p,None
    j,r=cut(im,f[0]); return p,(j,[g,0,-1,int(max(f[0][2:4]))]+r)
if __name__=='__main__':
    jobs=[(p,1) for d in('w_train','w_niqab') for p in sorted(glob.glob(f'veil/{d}/*.jpg'))]+[(p,0) for p in sorted(glob.glob('veil/m_train/*.jpg'))]
    O={s:(open(f'veil_{s}.bin','wb'),[],[],[]) for s in('train','val')}
    with Pool(5,init) as pool:
        for p,r in pool.imap(one,jobs,chunksize=8):
            if r is None: continue
            s='val' if int(os.path.basename(p)[:4],16)%4==0 else 'train'; o,at,Y,N=O[s]; at.append((o.tell(),len(r[0]))); o.write(r[0]); Y.append(r[1]); N.append(p)
    for s,(o,at,Y,N) in O.items(): o.close(); Y=np.array(Y,np.int32); np.savez(f'veil_{s}.npz',at=np.array(at,np.int64),y=Y,name=N); print(s,len(Y),'women',(Y[:,0]==1).sum(),'men',(Y[:,0]==0).sum())
