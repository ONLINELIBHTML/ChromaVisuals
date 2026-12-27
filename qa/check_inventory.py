import json
from pathlib import Path
from PIL import Image,ImageChops
D=Path('build/run/clientGameTest/cv-inventory-qa')
def read(n):
    im=Image.open(D/(n+'.png')).convert('RGB')
    x,y,w,h,gw,gh,pw,ph=map(int,(D/(n+'.txt')).read_text().split())
    assert im.size==(pw,ph)
    box=(round((x+3)*pw/gw),round((y+3)*ph/gh),round((x+w-3)*pw/gw),round((y+h-3)*ph/gh))
    return im.crop(box)
def cov(im,col):
    px=list(im.getdata())
    return round(sum(max(abs(p[i]-col[i])for i in range(3))<9 for p in px)/len(px),5)
def change(a,b):
    assert a.size==b.size
    px=list(ImageChops.difference(a,b).getdata())
    return round(sum(max(p)>12 for p in px)/len(px),6)
red=(224,50,87);mint=(27,206,177)
ims={n:read(n) for n in ('off','photo-left','photo-right','half-opacity','bad-fallback','photo-wide','disabled-wide')}
proof={n:{'rose':cov(im,red),'mint':cov(im,mint)} for n,im in ims.items()}
for a,b in [('off','bad-fallback'),('off','photo-right'),('photo-left','photo-right'),('photo-right','half-opacity'),('disabled-wide','photo-wide')]:
    proof[a+'/'+b]=change(ims[a],ims[b])
print('INVENTORY_PIXELS',json.dumps(proof),flush=True)
Path('proof/pixel-report.json').write_text(json.dumps(proof,indent=2))
assert proof['photo-left']['rose']>.5 and proof['photo-left']['mint']<.01, 'Focus X=0 did not select SOLID rose'
assert proof['photo-right']['mint']>.5 and proof['photo-right']['rose']<.01, 'Focus X=100 did not select SOLID mint'
assert proof['photo-wide']['mint']>.5 and proof['disabled-wide']['mint']<.01,'wide resize or texture retirement'
assert proof['off/bad-fallback']<.09,'invalid file did not restore ordinary inventory surface'
assert proof['photo-right/half-opacity']>.45,'opacity is visually ineffective'
print('INVENTORY_PHOTO_PIXELS_PASS', flush=True)
