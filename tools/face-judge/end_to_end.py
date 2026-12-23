# end_to_end.py <answers.csv> <bar of Highest>: scores what EndToEnd.java wrote. Needs r.npz in this folder: its `y` is val_y.npy at pack_idx.npy (pack.py).
import numpy as np,csv,sys
z=np.load('r.npz'); age,sex,race=z['y'].T
rows=[r for r in csv.reader(open(sys.argv[1]))]
lg=lambda p:np.log(np.clip(p,1e-6,1-1e-6)/(1-np.clip(p,1e-6,1-1e-6)))
strict=float(sys.argv[2]) if len(sys.argv)>2 else .42
for look in('1',):
    R=[r for r in rows if look=='either' and r[0]=='1' or r[0]==look]
    f=np.array([int(r[1]) for r in R]); s=np.array([int(r[2]) for r in R]); found=np.array([r[3]!='' for r in R]); w=np.array([float(r[3]) if r[3] else np.nan for r in R]); c=np.array([float(r[4]) if r[4] else np.nan for r in R])
    if look=='either': break
    a=age[f]; g=sex[f]; ad=a>=2
    print(('quick look' if look=='0' else 'full look'),len(R),'faces, found %.1f%%'%(100*found.mean()),'by box size',{int(k):round(100*float(found[s==k].mean()),1) for k in np.unique(s)})
    ok=found&ad; print('   told right: %.1f%% of found'%(100*(((lg(w)>=0)==g)[ok]).mean()),{int(k):round(100*float((((lg(w)>=0)==g)[ok&(s==k)]).mean()),1) for k in np.unique(s)})
    nc=c<.5
    for nm,t in(('Low',.6),('High',.5),('Highest',strict)):
        T=np.log(t/(1-t)); q=lg(w); W=found&nc&(q>=T); M=found&nc&(q<=-T)
        print('   %-8s Women: %.1f covered, men too %.1f | Men: %.1f covered, women too %.1f'%(nm,*(100*x for x in(W[ad&(g==1)].mean(),W[ad&(g==0)].mean(),M[ad&(g==0)].mean(),M[ad&(g==1)].mean()))))
