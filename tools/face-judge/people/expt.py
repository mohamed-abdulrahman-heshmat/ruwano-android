"""expt.py <tag> <timm name> <px> <out.onnx>: a trained model as the app reads it (0..1 in; woman, nine age groups out)"""
import sys,torch; torch.set_num_threads(3)
from net import Net,Out
t,n,p,o=sys.argv[1:5]; m=Net(n,int(p),pre=False).eval(); m.load_state_dict(torch.load(t+'.pt',map_location='cpu')); torch.onnx.export(Out(m).eval(),torch.zeros(1,3,int(p),int(p)),o,input_names=['x'],output_names=['y'],opset_version=17,dynamo=False); print('ok')
