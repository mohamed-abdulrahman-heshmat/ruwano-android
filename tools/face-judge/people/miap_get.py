"""Open Images MIAP: which pictures to take, then fetches them (made smaller) into miap/img/<split>/. usage: miap_get.py <split> <max> <threads>"""
import csv,sys,os,io,collections,random,time,urllib.request
from concurrent.futures import ThreadPoolExecutor
from PIL import Image
split,mx,th=sys.argv[1],int(sys.argv[2]),int(sys.argv[3])
G={'Predominantly Feminine':1,'Predominantly Masculine':0}
per=collections.defaultdict(list)
for r in csv.DictReader(open(f'miap/{split}.csv')):
    if r['IsGroupOf']=='1' or r['IsDepictionOf']=='1' or r['GenderPresentation'] not in G: continue
    h=float(r['YMax'])-float(r['YMin'])
    if h>=0.25: per[r['ImageID']].append(G[r['GenderPresentation']])
ids=sorted(per); random.Random(0).shuffle(ids)
# pictures with a woman first: they are fewer
w=[i for i in ids if 1 in per[i]]; m=[i for i in ids if 1 not in per[i]]
k=min(len(w),int(mx*.6)); take=w[:k]+m[:mx-k]
print(split,len(ids),'with a woman',len(w),'taking',len(take),flush=True)
D=f'miap/img/{split}'; os.makedirs(D,exist_ok=True)
S={'train':'train','val':'validation','test':'test'}[split]
def get(i):
    p=f'{D}/{i}.jpg'
    if os.path.exists(p): return 1
    for t in range(3):
        try:
            b=urllib.request.urlopen(f'https://open-images-dataset.s3.amazonaws.com/{S}/{i}.jpg',timeout=30).read()
            im=Image.open(io.BytesIO(b)); im.draft('RGB',(800,800)); im=im.convert('RGB'); im.thumbnail((800,800),Image.LANCZOS); im.save(p+'.t','JPEG',quality=90); os.replace(p+'.t',p); return 1
        except Exception as e: time.sleep(1)
    return 0
t=time.time(); n=0
with ThreadPoolExecutor(th) as ex:
    for c,ok in enumerate(ex.map(get,take),1):
        n+=ok
        if c%1000==0: print(c,n,'%.0fs'%(time.time()-t),flush=True)
print('done',n,'%.0fs'%(time.time()-t))
