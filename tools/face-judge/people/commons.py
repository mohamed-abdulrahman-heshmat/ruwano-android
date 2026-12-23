"""Pictures of Wikimedia Commons categories (with sub-categories), one request at a time. commons.py <name> <depth> <max> <category>... -> veil/<name>/*.jpg, veil/<name>.json (title, licence, address)"""
import sys,json,os,urllib.request,urllib.parse,time,hashlib
from concurrent.futures import ThreadPoolExecutor
H={'User-Agent':'image-dataset-lister/1.0 (generic client)'}; U='https://commons.wikimedia.org/w/api.php?'
def get(u,n=5):
    for t in range(n):
        try: return urllib.request.urlopen(urllib.request.Request(u,headers=H),timeout=40).read()
        except urllib.error.HTTPError as e:
            if e.code==404: return None
            time.sleep(int(e.headers.get('retry-after') or 60)+5)
        except Exception: time.sleep(5)
def api(**k): k.update(action='query',format='json',maxlag=5); r=get(U+urllib.parse.urlencode(k)); time.sleep(1.2); return json.loads(r) if r else {}
name,depth,mx=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]); q=[(c,0) for c in sys.argv[4:]]; seen=set(); files={}
SKIP=('stamp','paint','drawing','cartoon','coin','statue','sculpt','poster','illustr','svg','engrav','logo','mannequin','doll','anime','video','art','comic','icon','symbol','map','child','girl','boy','teen','adolesc','nude','naked','topless','erotic','sex','lingerie','bikini','fetish','film','dead','corpse')
J=f'veil/{name}.json'; ready=os.path.exists(J)
while not ready and q and len(files)<mx*1.5:
    c,d=q.pop(0)
    if c in seen: continue
    seen.add(c); cont={}; n=0
    for _ in range(4):
        r=api(list='categorymembers',cmtitle='Category:'+c,cmtype='file|subcat',cmlimit=500,**cont)
        for m in r.get('query',{}).get('categorymembers',[]):
            t=m['title']; w=t.lower()
            if any(s in w for s in SKIP): continue
            if t.startswith('Category:'):
                if d<depth: q.append((t[9:],d+1))
            elif w.endswith(('.jpg','.jpeg')) and t not in files and n<400: files[t]=c; n+=1
        if 'continue' not in r or n>=400: break
        cont=r['continue']
    if n>30: print(d,c,n,flush=True)
T=list(files)[:int(mx*1.2)]; info=[]
for i in range(0,len(T),50):
    r=api(titles='|'.join(T[i:i+50]),prop='imageinfo',iiprop='url|extmetadata|size',iiurlwidth=960,iiextmetadatafilter='LicenseShortName|Artist')
    for p in r.get('query',{}).get('pages',{}).values():
        v=(p.get('imageinfo') or [{}])[0]
        if v.get('thumburl'): info.append(dict(title=p['title'],url=v['thumburl'],page=v['descriptionurl'],licence=v.get('extmetadata',{}).get('LicenseShortName',{}).get('value'),cat=files.get(p['title'])))
os.makedirs(f'veil/{name}',exist_ok=True); info=json.load(open(J)) if ready else info; json.dump(info,open(J,'w')); print(name,len(info),'to fetch',flush=True)
def one(v):
    if '/960px-' not in v['url']: return False # the site asks for its listed sizes only
    p=f"veil/{name}/{hashlib.md5(v['title'].encode()).hexdigest()[:16]}.jpg"
    if not os.path.exists(p):
        b=get(v['url'],3); time.sleep(1.5)
        if b: open(p,'wb').write(b)
    return os.path.exists(p)
with ThreadPoolExecutor(1) as ex: print(name,sum(ex.map(one,info[:mx])),'fetched')
