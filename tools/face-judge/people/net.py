import tvstub,torch,torch.nn as nn,torch.nn.functional as F,timm
class Net(nn.Module):
    """A timm network with two answers: woman (one number, log-odds) and FairFace's nine age groups. Takes 0..1 pictures."""
    def __init__(s,name,px,pre=True,drop=0.):
        super().__init__(); kw={'img_size':px} if 'vit_' in name and 'fast' not in name and 'rep' not in name else {}
        s.b=timm.create_model(name,pretrained=pre,num_classes=0,**(dict(drop_path_rate=drop) if drop else {}),**kw); c=s.b.pretrained_cfg
        s.register_buffer('mu',torch.tensor(c['mean']).view(1,3,1,1)); s.register_buffer('sd',torch.tensor(c['std']).view(1,3,1,1))
        s.b.eval()
        with torch.no_grad(): n=s.b(torch.zeros(2,3,px,px)).shape[1]
        s.b.train(); s.g=nn.Linear(n,1); s.a=nn.Linear(n,9)
    def forward(s,x): f=s.b((x-s.mu)/s.sd); return s.g(f)[:,0],s.a(f)
class Out(nn.Module):
    """What the app reads: woman, nine age groups."""
    def __init__(s,n): super().__init__(); s.n=n
    def forward(s,x): g,a=s.n(x); return torch.cat([torch.sigmoid(g)[:,None],F.softmax(a,1)],1)
