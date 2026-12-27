"""Compare the isolated stage, not the OS window, user data or performance estimates."""
import sys
from pathlib import Path
from PIL import Image
import numpy as np
a,b=map(Path,sys.argv[1:])
def load(root,k):
    return np.asarray(Image.open(root/(k+'.png')).convert('RGB'),dtype=np.int16)
def rgbdiff(x,y):
    return np.abs(x-y).max(axis=2)
def bounds(mask):
    yy,xx=np.nonzero(mask)
    return (xx.min(),yy.min(),xx.max(),yy.max())
for root in (a,b):
    off=load(root,'off');h,w,_=off.shape
    assert w>=500 and h>=300,(w,h)
    assert len(np.unique(off.reshape(-1,3)[::8],axis=0))>=16,'blank'
    # In third person the cone sits above the center of the screen. Remove exterior and legs.
    region=np.zeros((h,w),bool);region[int(.03*h):int(.54*h),int(.20*w):int(.80*w)]=1
    for mode in range(7):
        shot=load(root,'style-'+str(mode))
        mask=(rgbdiff(shot,off)>10)&region
        assert mask.sum()>400,(root,mode,mask.sum())
        print(root,mode,'visible mask',mask.sum(),bounds(mask))
    first=rgbdiff(load(root,'first-off'),load(root,'first-hidden'))
    assert np.count_nonzero(first>10)<0.005*h*w,(root,'hidden',np.count_nonzero(first>10))
for mode in (0,1,5,6):
    k='style-'+str(mode)
    ax,bx=load(a,k),load(b,k)
    old=(rgbdiff(ax,load(a,'off'))>10)&region
    new=(rgbdiff(bx,load(b,'off'))>10)&region
    # Restrict the shape to pixels from the actual hat render and exclude the seam with the avatar.
    # Colour compare uses identical configured tints, same camera, same enclosed lighting.
    box=bounds(old|new)
    in_both=old&new;union=old|new
    iou=in_both.sum()/union.sum()
    d=rgbdiff(ax,bx)[in_both]
    print('fidelity',mode,'bbox',box,'mask IoU',iou,'median maxRGB',np.median(d),'p95',np.percentile(d,95))
    assert iou>.94,(mode,iou)
    assert np.median(d)<=4 and np.percentile(d,95)<=20,(mode,'raster divergence')
