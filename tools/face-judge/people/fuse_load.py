import torch,data as D; from net import Net
def load(s):
    t,n,p=s.split(':'); m=Net(n,int(p),pre=False).to(D.dev).eval(); m.load_state_dict(torch.load(t+'.pt',map_location=D.dev)); return m,int(p)
