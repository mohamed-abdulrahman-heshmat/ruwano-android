"""phone_cmp.py <q.bin> <model.onnx 32 bit>: the 8-bit answers from the phone against the 32-bit ones, on the same bytes"""
import sys,numpy as np,torch,sets,onnxruntime as ort
z=np.load('p224.npz'); n=len(z['y']); q=np.fromfile(sys.argv[1],'>f4').reshape(-1,10); x=np.fromfile('p224.raw',np.uint8).reshape(n,224,224,3)
o=ort.SessionOptions(); o.intra_op_num_threads=5; s=ort.InferenceSession(sys.argv[2],o); f=np.concatenate([s.run(None,{'x':(x[i:i+1].transpose(0,3,1,2)/255).astype(np.float32)})[0] for i in range(n)]); np.save('f32.npy',f)
L=lambda p:torch.from_numpy(np.log(np.clip(p,1e-6,1-1e-6)/(1-np.clip(p,1e-6,1-1e-6)))).float(); y=torch.from_numpy(z['y'])
for i,t in enumerate(('people','real faces','veil')):
    m=torch.from_numpy(z['s']==i); print(t,int(m.sum()),'32 bit',{k:round(v,1) for k,v in sets.score(L(f[:,0])[m],y[m]).items()},'| 8 bit on the phone',{k:round(v,1) for k,v in sets.score(L(q[:,0])[m],y[m]).items()})
d=(L(f[:,0])-L(q[:,0])).abs(); print('answers that changed side',int(((f[:,0]>=.5)!=(q[:,0]>=.5)).sum()),'of',n,'| log-odds apart: middle %.2f, 95 of 100 under %.2f'%(d.median(),d.quantile(.95)),'| child told',int((f[:,1:3].sum(1)>.5).sum()),int((q[:,1:3].sum(1)>.5).sum()))
