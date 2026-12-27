"""Find the old hard edge in the real rendered image, not a fixed line in synthetic geometry.
Subtract same-run native controls first, so a dark terrain or sky color is not mistaken for glow.
Check both the old edge and the unchanged upper glow; opaque-wall coverage is a separate scene."""
import sys,json,statistics as st
from pathlib import Path
from PIL import Image,ImageChops
root=Path(sys.argv[1]);profile=sys.argv[2]
def opened(mode):
 p=root/f'horizon-{mode}-{profile}'
 def img(n): return Image.open(next(p.rglob(n+'.png'))).convert('RGB')
 return [ImageChops.difference(img('sky-horizon'),img('sky-off-b')),ImageChops.difference(img('wall-on'),img('wall-off'))]
before,ob=opened('baseline');after,oa=opened('candidate');assert before.size==after.size==(854,480)
w,h=before.size
edge=[]; corrected=[]; below=[]; stable=[]
for x in range(round(w*.15),round(w*.85)):
 def col(im):return [max(im.getpixel((x,y))) for y in range(h)]
 b=col(before);a=col(after)
 y=max(range(int(h*.60),int(h*.745)),key=lambda k:b[k-1]-b[k])
 if b[y-1]-b[y]<40:continue
 edge.append(b[y-1]-b[y]);corrected.append(max(abs(a[i-1]-a[i]) for i in range(y-3,y+5)))
 below.append(a[y+4]-b[y+4]);stable.append(max(abs(a[i]-b[i]) for i in range(y-33,y-4)))
def q(data,k):return sorted(data)[round((len(data)-1)*k)]
out=dict(profile=profile,columns=len(edge),old_cut_median=st.median(edge),corrected_median=st.median(corrected),corrected_p95=q(corrected,.95),upper_difference_p95=q(stable,.95),new_visible_below_old_cut_median=st.median(below))
print('CV_HORIZON_EDGE',out)
assert len(edge)>w*.59 and st.median(edge)>45 and q(corrected,.95)<=7
assert q(stable,.95)<=3 and st.median(below)>25
for wall in (ob,oa):
 rr=wall.crop((int(w*.46),int(h*.38),int(w*.54),int(h*.55)))
 assert sum(max(p)>=8 for p in rr.getdata())<rr.width*rr.height*.002
Path('edge-'+profile+'.json').write_text(json.dumps(out,indent=2))
