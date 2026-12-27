"""Check the actual window interior differs from the world, and both PNGs move with candidate bounds."""
import os,re
from pathlib import Path
from PIL import Image
p=Path(os.environ["CV_PROOF"])
boxes={n:tuple(map(int,b)) for n,*b in re.findall(r"CV_WINDOW_RECT (\S+) (\d+) (\d+) (\d+) (\d+)",Path("window.log").read_text())}
assert len(boxes)==5,boxes
stats={}
for n,(x,y,r,b) in boxes.items():
    with Image.open(p/(n+'.png')) as im:
        im=im.convert('RGB')
        assert 0<=x<r<=im.width and 0<=y<b<=im.height,(n,im.size,(x,y,r,b))
        # Diffuse Chroma metal background vs bright white/lilac widget glyphs.
        crop=im.crop((x+12,y+5,r-12,b-5))
        data=list(crop.getdata())
        dark=sum(max(px)<110 for px in data)/len(data)
        light=sum(min(px)>130 for px in data)
        assert dark>.4 and light>30,(n,dark,light)
        stats[n]=[round(dark,2),light]
same=boxes["01-local-en-center"]==boxes["02-local-en-drag"]
assert same==(os.environ["CV_VARIANT"]=="before"),(same,boxes)
print("CV_FRIENDS_WINDOWS_PIXELS_PASS",stats)
