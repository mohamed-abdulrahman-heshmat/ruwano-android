"""yunet_dyn.py <in.onnx> <out.onnx>: lets the detector file take a picture of any height and width. No onnx package needed."""
import sys


def rv(b,i):
    r=s=0
    while 1:
        c=b[i]; i+=1; r|=(c&127)<<s; s+=7
        if c<128: return r,i
def wv(n):
    o=b''
    while n>127: o+=bytes([n&127|128]); n>>=7
    return o+bytes([n])
def parse(b):
    i=0; out=[]
    while i<len(b):
        k,i=rv(b,i); f,t=k>>3,k&7
        if t==0: v,i=rv(b,i)
        elif t==2: n,i=rv(b,i); v=b[i:i+n]; i+=n
        elif t==5: v=b[i:i+4]; i+=4
        else: v=b[i:i+8]; i+=8
        out.append((f,t,v))
    return out
def ser(l):
    o=b''
    for f,t,v in l: o+=wv(f<<3|t)+(wv(v) if t==0 else wv(len(v))+v if t==2 else v)
    return o

m=[]
for f,t,v in parse(open(sys.argv[1],'rb').read()):
    if f==7:
        g=[]
        for a,b,x in parse(v):
            if a==13: continue
            if a in (11,12):
                d=[]
                for q,r,z in parse(x):
                    if q==2:
                        ty=parse(z); tt=parse(ty[0][2])
                        if a==11: tt=[(p,s,u if p!=2 else ser([(1,2,ser([(1,0,1)])),(1,2,ser([(1,0,3)])),(1,2,ser([(2,2,b'H')])),(1,2,ser([(2,2,b'W')]))])) for p,s,u in tt]
                        else: tt=[y for y in tt if y[0]!=2]
                        z=ser([(ty[0][0],2,ser(tt))])
                    d.append((q,r,z))
                x=ser(d)
            g.append((a,b,x))
        v=ser(g)
    m.append((f,t,v))
open(sys.argv[2],'wb').write(ser(m))
