"""Writes bg.raw: 24 drawn pages of 288 x 640 (RGB) without people, for DetectCmp.java. Needs Pillow."""
# pages without people: a card page, a text page, a dark page, and the phone's own screens with their photos painted over
import random,glob
from PIL import Image,ImageDraw,ImageFont
random.seed(3); out=open('bg.raw','wb'); W,H=288,640
F=lambda s: ImageFont.truetype('arial.ttf',s)
for k in range(24):
    dark=k%4==3; page=(24,24,28) if dark else random.choice([(255,255,255),(245,245,245),(250,246,238)])
    im=Image.new('RGB',(W,H),page); d=ImageDraw.Draw(im)
    for y in range(8,H,random.randint(14,22)):
        x=8
        while x<W-20:
            w=''.join(random.choice('abcdefghiklmnoprstuvw0123&@OQ') for _ in range(random.randint(2,9))); d.text((x,y),w,fill=(200,200,200) if dark else (50,50,60),font=F(random.choice([9,11,14]))); x+=random.randint(20,60)
    for _ in range(6):
        x,y,r=random.randint(0,W),random.randint(0,H),random.randint(6,26); c=tuple(random.randint(0,255) for _ in range(3))
        (d.ellipse if random.random()<.6 else d.rectangle)((x-r,y-r,x+r,y+r),fill=c)
        d.ellipse((x-r//2,y-r//3,x-r//4,y),fill=(255,255,255)); d.ellipse((x+r//4,y-r//3,x+r//2,y),fill=(255,255,255))
    out.write(im.tobytes())
