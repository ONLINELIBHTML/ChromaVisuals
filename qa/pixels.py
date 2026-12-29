from pathlib import Path
import math,sys
from PIL import Image
root=Path('proof'); kind=sys.argv[1]; rows={}
for line in Path('actual.log').read_text(errors='replace').splitlines():
    if 'VIEWPORT_FRAME ' in line:
        l=line.split('VIEWPORT_FRAME ')[-1].split()
        name=l[0]; x,y,s=map(int,l[1:4]); a,b=map(float,l[4:6]); W,H,gw,gh=map(int,l[6:10]); rows[name]=(x,y,s,a,b,W,H,gw,gh)
assert len(rows)==9, rows
count=0
for name,(x,y,s,a,b,W,H,gw,gh) in rows.items():
    im=Image.open(root/(name+'.png')).convert('RGB')
    assert im.size==(W,H),(name,im.size,W,H)
    scale=W/gw; scale_y=H/gh
    misses=bad=total=outside=0; edges={'left':0,'right':0,'top':0,'bottom':0}
    for j in range(math.floor((y-8)*scale_y),math.ceil((y+s+8)*scale_y)):
        for i in range(math.floor((x-8)*scale),math.ceil((x+s+8)*scale)):
            u=(i+.5)/scale-x; v=(j+.5)/scale_y-y
            r,g,bl=im.getpixel((i,j)); witness=(30<=r<=162 and abs(g-205)<=1 and 38<=bl<=169)
            if u < -1 or u>s+1 or v < -1 or v>s+1:
                if witness: outside+=1
                continue
            # Exclude decorative border, player arrow and native crosshair; none of these test the map texture.
            if not (3<=u<s-3 and 3<=v<s-3) or (abs(u-s/2)<8 and abs(v-s/2)<8) or (abs(i-W/2)<8*scale and abs(j-H/2)<8*scale):continue
            total+=1
            if not witness:
                misses+=1
                if u < s*.22:edges['left']+=1
                if u > s*.78:edges['right']+=1
                if v < s*.22:edges['top']+=1
                if v > s*.78:edges['bottom']+=1
            else:
                ex=32+math.floor(15+a+98*u/s); ez=40+math.floor(15+b+98*v/s)
                bad+=abs(r-ex)>2 or abs(bl-ez)>2
    print('VIEWPORT_PIXELS',kind,name,'inside',total,'missing',misses,'wrongUV',bad,'spill',outside,edges,flush=True)
    # A few accidental matching world pixels in an exterior band do not indicate texture bleed.
    assert outside<max(5,math.ceil(0.002*total)),(name,'spill',outside)
    assert bad<max(5,math.ceil(0.002*total)),(name,'wrong UV or scale',bad,total)
    if kind=='baseline' and name!='central':
        assert misses > .035*total,(name,'did not reproduce an exposed strip',misses,total)
        if name=='east':assert edges['right']>edges['left']*2
        if name=='west':assert edges['left']>edges['right']*2
        if name=='north':assert edges['top']>edges['bottom']*2
        if name=='south':assert edges['bottom']>edges['top']*2
    else:assert misses<max(5,math.ceil(.002*total)),(name,'missing map pixels',misses,total)
    count+=total
print('VIEWPORT_PIXELS_PASS',kind,len(rows),'cases',count,'interior samples')