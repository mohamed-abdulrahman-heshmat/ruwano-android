# margin_run.py margcrops.npz out.npz: judges those cuts on five cores and prints how many are right at each margin.
import numpy as np,onnxruntime as ort,sys
from multiprocessing import Pool
def init():
    global S; o=ort.SessionOptions(); o.intra_op_num_threads=1; S=ort.InferenceSession('face_judge.onnx',o)
def one(c): return S.run(None,{S.get_inputs()[0].name:(c.transpose(2,0,1)[None]/255).astype(np.float32)})[0][0]
if __name__=='__main__':
    d=np.load(sys.argv[1]); C,R,MS=d['C'],d['R'],d['MS']; n,m=C.shape[:2]
    with Pool(5,init) as p: P=np.array(p.map(one,C.reshape(-1,128,128,3),chunksize=100)).reshape(n,m,-1)
    np.savez(sys.argv[2],P=P,R=R,MS=MS)
    z=np.load('r.npz'); age,sex,race=z['y'].T; i=R[:,0].astype(int); ad=age[i]>=2; g=sex[i]; s=R[:,1]
    for j,q in enumerate(MS):
        w=P[:,j,0]; c=P[:,j,1]+P[:,j,2]; print('margin %5.2f right %.3f'%(q,((w>=.5)==g)[ad].mean()),{int(k):round(float(((w>=.5)==g)[ad&(s==k)].mean()),3) for k in np.unique(s)},'called child: under 10 %.2f, 10-19 %.2f, 20+ %.3f'%((c>=.5)[age[i]<2].mean(),(c>=.5)[age[i]==2].mean(),(c>=.5)[age[i]>2].mean()))
