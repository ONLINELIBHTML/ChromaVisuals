"""Verify nickname glyph ink, excluding the status icon, heading and frame."""
from pathlib import Path
from PIL import Image
import re,sys
root=Path(sys.argv[1]);log=(root/'console.log').read_text()
snapshots={}
for tag,coords,canvas,colors in re.findall(r'CV_FRIENDS_HUD (\S+) region=([\d,]+) canvas=([\d,]+) rgb=([a-fA-F0-9,]+)', log):
    x,y,w,h=map(int,coords.split(',')); cw,ch=map(int,canvas.split(','))
    rgb=[tuple(bytes.fromhex(v)) for v in colors.split(',')]
    img=Image.open(root/(tag+'.png')).convert('RGB'); sx=img.width/cw;sy=img.height/ch
    def glyph_band(i):
        left,top=x+16,y+21+13*i
        return img.crop((round(left*sx),round(top*sy),round((x+w-4)*sx),round((top+13)*sy)))
    # Fixed status dots and page badges are outside each text-only sample.
    for i, expected in enumerate(rgb[:1] if tag=='online-default' else rgb):
        band=glyph_band(i)
        matches=sum(1 for pix in band.getdata() if all(abs(p-q)<=6 for p,q in zip(pix,expected)))
        if matches<3: raise AssertionError((tag,i,expected,matches))
        print(f"{tag} nickname {i+1} RGB{expected}: {matches} glyph pixels")
    snapshots[tag]=(x,y,w,h)
assert set(snapshots)=={'online-default','both-default','both-custom','moved'}
assert snapshots['online-default'][3]<snapshots['both-default'][3]
assert snapshots['both-custom'][:2]!=snapshots['moved'][:2]
print('CV_FRIENDS_RENDER_PASS')