from PIL import Image, ImageChops,ImageStat
from pathlib import Path
import sys,json
p=Path(sys.argv[1]); old=sys.argv[2]=='baseline'
def rgb(n):
 im=Image.open(p/(n+'.png')).convert('RGB');assert im.size==(960,540),im.size;return im
def diff(a,b,roi):
 d=ImageChops.difference(a.crop(roi),b.crop(roi))
 peaks=d.split(); peaks=ImageChops.lighter(ImageChops.lighter(peaks[0],peaks[1]),peaks[2])
 return dict(mean=sum(ImageStat.Stat(d).mean)/3, nonzero=1-peaks.histogram()[0]/(peaks.width*peaks.height), changed8=sum(peaks.histogram()[8:])/(peaks.width*peaks.height))
tests=[('day','day-native',(110,10,850,110)),('fog','fog-native',(110,270,850,470)),('horizon','night-native',(240,152,720,320)),('aurora','night-native',(190,25,770,239))]
result={}
for prefix,base,roi in tests:
 native=rgb(base); images=[rgb(prefix+'-'+str(a)) for a in [0,128,255]]
 z,m,f=[diff(native,i,roi) for i in images]
 row={'roi':roi,'zero':z,'half':m,'full':f}; result[prefix]=row
 print(prefix,row,flush=True)
 assert f['mean']>.6 and f['changed8']>.015,(prefix,'fully opaque not visible',f)
 if old:
  assert z['mean']>f['mean']*(.20 if prefix=='aurora' else .90),(prefix,'expected old zero-opacity defect',z,f)
 else:
  assert z['mean']<max(.12,f['mean']*.03),(prefix,'transparent layer not native',z,f)
  # Aurora shapes advance with the monotonic clock. Their exact half/intensity behavior is separately
  # verified at identical phase against all three real geometry tiers; here require it is visible.
  if prefix=='aurora': assert m['mean']>.15 and m['changed8']>.005
  else: assert .32 < m['mean']/f['mean'] < .69,(prefix,'half-opacity not intermediate',m,f)
(p/'pixels.json').write_text(json.dumps(result,indent=2))
