"""bars.py: what each bar covers of the chosen people and of the others, from the answers logits.py and compare.py saved"""
import numpy as np; z=np.load('logits.npz'); lo=lambda t:np.log(t/(1-t))
def row(l,y,t,ch=None):
    k=np.ones(len(l),bool) if ch is None else ch<.5; W=(l>=lo(t))&k; M=(l<=-lo(t))&k; return '%.1f/%.1f'%((W[y==1].mean()+M[y==0].mean())*50,(W[y==0].mean()+M[y==1].mean())*50)+' (women %.0f/%.0f men %.0f/%.0f)'%(W[y==1].mean()*100,W[y==0].mean()*100,M[y==0].mean()*100,M[y==1].mean()*100)
b=np.load('new_body.npz'); print('people, the same 1500: CLIP at .7 .6 .45:',*[row(b['c'],b['y'],t) for t in(.7,.6,.45)]); print('   new at .7 .6 .5 .45 .35 .3 .25:',*[row(b['l'],b['y'],t) for t in(.7,.6,.5,.45,.35,.3,.25)])
for n in('body_val','body_test'): l,c,y,ch=z[n]; print(n,*['%s: %s'%(t,row(l,y,t,c)) for t in(.7,.6,.5,.45,.35,.3,.25,.2)],sep='\n    ')
for t in('ff sharp','ff 32px','real','TEST real'):
    a,b,y=z[t]; print(t,len(y))
    for bar,w in((1.5,.5),(2,.5),(2,.7),(2.5,.5),(2.5,.7),(3,.5),(3,.7)):
        u=abs(a)<bar; l=np.where(u,(1-w)*a+w*b,a); print('   ask under',bar,'weight',w,'asked %.0f%%'%(u.mean()*100),'right %.1f'%(((l>=0)==(y==1)).mean()*100),'| .6',row(l,y,.6),'| .5',row(l,y,.5),'| .25',row(l,y,.25))
