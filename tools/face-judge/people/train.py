"""train.py <timm name> <px> <epochs> <tag> [data,data,...] [lr] [bs] [teacher tag:name:px]"""
import sys,time,copy,json,math,threading,queue,torch,torch.nn.functional as F,data as D,sets; from net import Net,Out
a=sys.argv; NAME,P,EP,TAG=a[1],int(a[2]),float(a[3]),a[4]; DS=a[5].split(',') if len(a)>5 else ['ff_train','miap_train']; LR=float(a[6]) if len(a)>6 else 8e-4; BS=int(a[7]) if len(a)>7 else 128; TE=a[8].split(':') if len(a)>8 else None
torch.manual_seed(0); torch.backends.cudnn.benchmark=True; torch.cuda.set_per_process_memory_fraction(.72)
BD=[d for d in DS if d.startswith('body')]; DS=[d for d in DS if d not in BD]; fb=D.Faces(BD) if BD else None; f=D.Faces(DS); keep=((f.y[:,0]>=0)|(f.y[:,1]>=0)).nonzero().squeeze(1); print(TAG,len(keep),'faces',flush=True)
net=Net(NAME,P,drop=.1 if 'convnext' in NAME or 'vit' in NAME else 0.).to(D.dev)
import os
if os.environ.get('INIT'): net.load_state_dict(torch.load(os.environ['INIT']+'.pt'))
net=net; ema=copy.deepcopy(net).eval().requires_grad_(False)
T=None
if TE: T=Net(TE[1],int(TE[2]),pre=False).to(D.dev).eval().requires_grad_(False); T.load_state_dict(torch.load(f'{TE[0]}.pt')); TP=int(TE[2])
NB=int(BS*.4) if BD else 0; NF=BS-NB; steps=int(EP*len(keep)//NF); big='convnext' in NAME or 'vit' in NAME
dec=[p for n,p in net.named_parameters() if p.ndim>1]; nod=[p for n,p in net.named_parameters() if p.ndim<=1]
gs=[{'params':dec,'weight_decay':.05 if big else .02},{'params':nod,'weight_decay':0}]; HEAD=float(os.environ.get('HEAD','0'))
if HEAD:
    # a net that already knows pictures well: its first layers move least, the two new answers most
    from timm.optim import param_groups_layer_decay as pg
    gs=pg(net.b,weight_decay=.05,layer_decay=float(os.environ.get('DECAY','.8'))); gs=[{'params':g['params'],'weight_decay':g['weight_decay'],'lr':LR*g['lr_scale']} for g in gs]+[{'params':list(net.g.parameters())+list(net.a.parameters()),'weight_decay':.02,'lr':HEAD}]
opt=torch.optim.AdamW(gs,lr=LR); sch=torch.optim.lr_scheduler.OneCycleLR(opt,max_lr=[g.get('lr',LR) for g in gs],total_steps=steps,pct_start=float(os.environ.get('WARM','.1'))); sc=torch.amp.GradScaler(enabled=False)
START=0
if os.path.exists(TAG+'.ck') and os.environ.get('RESUME'):
    k=torch.load(TAG+'.ck',map_location='cpu'); net.load_state_dict(k['net']); ema.load_state_dict(k['ema']); opt.load_state_dict(k['opt']); sch.load_state_dict(k['sch']); START=k['i']; assert k['steps']==steps; torch.manual_seed(START); del k; print('goes on from',f'{START/steps*100:.0f}%',flush=True)
def keep_place(i): torch.save(dict(net=net.state_dict(),ema=ema.state_dict(),opt=opt.state_dict(),sch=sch.state_dict(),i=i,steps=steps),TAG+'.tmp'); os.replace(TAG+'.tmp',TAG+'.ck')
q=queue.Queue(4)
def feed():
    n=START
    while n<steps:
        for b in keep[torch.randperm(len(keep))].split(NF):
            if len(b)<NF or n>=steps: break
            q.put(f.get(b)+(fb.get(torch.randint(0,len(fb),(NB,))) if NB else ())); n+=1
threading.Thread(target=feed,daemon=True).start()
def loss_of(g,ag,y,tg,ta):
    w=y[:,0]; m=w>=0; t=w.clamp(min=0).float()*.94+.03; L=(F.binary_cross_entropy_with_logits(g,t,reduction='none')*m).sum()/m.sum().clamp(min=1)
    if tg is not None:
        d=F.binary_cross_entropy_with_logits(g,torch.sigmoid(tg),reduction='mean'); L=.35*L+.65*d
    ff=y[:,2]>=0; A=F.cross_entropy(ag[ff],y[ff,2],label_smoothing=.05)*ff.float().mean() if ff.any() else 0
    c=F.softmax(ag.float(),1)[:,:2].sum(1).clamp(1e-4,1-1e-4); ad=(~ff)&(y[:,1]==0); yo=(~ff)&(y[:,1]==1)
    A=A-(torch.log(1-c)*ad).mean()-(torch.log(c)*yo).mean()
    return L+.4*A
t0=time.time(); run=0; import subprocess; rest=0.
def cool():
    # keeps the machine from cooking: rests a little whenever the card is hot
    global rest
    try:
        b=psutil.sensors_battery()
        while b and not b.power_plugged and b.percent<LOW: beat[0]=time.time(); print('waits for the charger',b.percent,flush=True); time.sleep(60); b=psutil.sensors_battery()
        t=int(subprocess.run(['nvidia-smi','--query-gpu=temperature.gpu','--format=csv,noheader'],capture_output=True,text=True,timeout=15,creationflags=0x08000000).stdout.strip())
    except Exception: return
    if t>=HOT: z=min(8,1+(t-HOT)*1.0); time.sleep(z); rest+=z
import psutil; LOW=int(os.environ.get('LOW','35')); HOT=int(os.environ.get('HOT','80')); beat=[time.time()+120]
def watch():
    # a graphics card that hung never answers: stop, and go on from the last saved place
    while True:
        time.sleep(10)
        if time.time()-beat[0]>150: print('the card does not answer: stops',flush=True); os._exit(3)
threading.Thread(target=watch,daemon=True).start()
for i in range(START,steps):
    beat[0]=time.time()
    if i%20==19: cool()
    if i%200==199: torch.cuda.empty_cache()
    x,y,*bb=q.get(); m=torch.empty(NF).uniform_(-.05,.45); px=torch.exp(torch.empty(NF).uniform_(math.log(16),math.log(150))); y=y.to(D.dev); x=x.to(D.dev); w=torch.rand(NF,device=D.dev)<.1; x[w]=D.cloth(x[w])
    Q=max(P,TP) if T else P; v=D.view(x,y[:,4:8],Q,m,px)
    if bb: v=torch.cat([v,D.viewb(bb[0],bb[1],Q)]); y=torch.cat([y,bb[1].to(D.dev)])
    s=v if Q==P else F.interpolate(v,size=(P,P),mode='bilinear',antialias=True)
    with torch.autocast(D.dev,enabled=False):
        tg=ta=None
        if T:
            with torch.no_grad(): tg,ta=T(v if Q==TP else F.interpolate(v,size=(TP,TP),mode='bilinear')); tg=tg.float()
        g,ag=net(s)
    L=loss_of(g.float(),ag.float(),y,tg,ta); opt.zero_grad(set_to_none=True); sc.scale(L).backward(); sc.unscale_(opt); torch.nn.utils.clip_grad_norm_(net.parameters(),2.); sc.step(opt); sc.update(); sch.step()
    with torch.no_grad():
        d=min(.999,(1+i)/(10+i)); torch._foreach_mul_(list(ema.parameters()),d); torch._foreach_add_(list(ema.parameters()),list(net.parameters()),alpha=1-d)
        for be,bn in zip(ema.buffers(),net.buffers()): be.copy_(bn)
    run=run*.99+L.item()*.01 if i>START else L.item()
    if i==START+200: print('%.0f pictures a second, %.0f min left'%(200*BS/(time.time()-t0),(steps-i)*(time.time()-t0)/200/60),flush=True)
    if os.environ.get('STOP') and i==START+int(os.environ['STOP']): print('loss',run,torch.cuda.max_memory_allocated()/1e9); os._exit(0)
    if (i+1)%max(1,steps//40)==0: print(f'{(i+1)/steps*100:.0f}% {(i+1-START)*BS/(time.time()-t0):.0f}/s {time.time()-t0:.0f}s memory {torch.cuda.memory_reserved()/1e9:.1f} rested {rest:.0f}s loss {run:.3f}',flush=True); keep_place(i+1)
    if (i+1)%max(1,steps//4)==0: beat[0]=time.time()+600; opt.zero_grad(set_to_none=True); v=s=x=g=ag=L=None; torch.cuda.empty_cache(); print(f'{(i+1)/steps*100:.0f}% loss {run:.3f} {time.time()-t0:.0f}s',sets.show(sets.table(ema,P,['ff 32px','real','people'])),flush=True); torch.save(ema.state_dict(),TAG+'.pt')
beat[0]=time.time()+1e6; torch.save(ema.state_dict(),TAG+'.pt'); v=s=x=g=ag=L=opt=None; torch.cuda.empty_cache(); r=sets.table(ema,P); json.dump(r,open(TAG+'.json','w')); print(sets.show(r))
torch.onnx.export(Out(ema.cpu().float()).eval(),torch.zeros(1,3,P,P),TAG+'.onnx',input_names=['x'],output_names=['y'],opset_version=17,dynamo=False); print('exported')
