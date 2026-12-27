import sys
from pathlib import Path
from PIL import Image
import numpy as np
def load(root,n):
    a=np.asarray(Image.open(root/(n+'.png')).convert('RGB'),dtype=np.int16)
    h,w,_=a.shape
    return a[int(.12*h):int(.73*h),int(.12*w):int(.88*w)]
def diff(a,b):return np.abs(a-b).max(axis=2)
for root in map(Path,sys.argv[1:]):
    off=load(root,'off')
    for finish in ('jewels','silk'):
        a=load(root,finish+'-straight');b=load(root,finish+'-head-only')
        oldmask=diff(a,off)>18;newmask=diff(b,off)>18
        mask=oldmask|newmask
        assert mask.sum()>480,(root,finish,mask.sum())
        changed=(diff(a,b)>18)&mask
        ratio=changed.sum()/mask.sum()
        print(root,finish,'head-turn geometry pixels',mask.sum(),'changed',changed.sum(),'ratio',ratio)
        if root.name.endswith('baseline') and finish=='jewels':assert ratio>.40,(root,finish,'not reproduced',ratio)
        else:assert ratio<.12,(root,finish,'wings moved',ratio)
        if finish=='jewels':
            turn=load(root,'jewels-body-turned')
            union=mask|(diff(turn,off)>18)
            changed=(diff(a,turn)>18)&union
            ratio=changed.sum()/union.sum()
            print(root,finish,'torso-turn ratio',ratio)
            assert ratio>.40,(root,finish,'not following torso',ratio)
