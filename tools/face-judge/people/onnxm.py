"""onnxm.py <model.onnx> <margins,...> [sets,...]: an exported model on the held-out sets, on the processor"""
import sys,json,torch,numpy as np,onnxruntime as ort,sets
class M:
    def __init__(s,p):
        o=ort.SessionOptions(); o.intra_op_num_threads=6; s.s=ort.InferenceSession(p,o); i=s.s.get_inputs()[0]; s.n=i.name; s.P=i.shape[-1]; s.d=i.shape[0]==1
    def __call__(s,v):
        x=v.float().cpu().numpy(); r=np.concatenate([s.s.run(None,{s.n:x[i:i+1]})[0] for i in range(len(x))]) if s.d else s.s.run(None,{s.n:x})[0]
        p=torch.from_numpy(r[:,0]).clamp(1e-6,1-1e-6); return torch.log(p/(1-p)),torch.from_numpy(r[:,1:])
if __name__=='__main__':
    m=M(sys.argv[1]); w=sys.argv[3].split(',') if len(sys.argv)>3 else None
    for g in map(float,sys.argv[2].split(',')): print(f'margin {g:.2f}',sets.show(sets.table(m,m.P,w,margin=g)),flush=True)
