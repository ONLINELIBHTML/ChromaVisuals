"""Compare separately captured vanilla framebuffers. All distances below are physical pixels."""
from pathlib import Path
import sys
from PIL import Image
from statistics import median
def load(root,mode,on):
    p=root/f"friends26-{mode}-evidence"/f"hud-{on}.png"
    with Image.open(p) as im:
        im.load()
        assert im.size==(1240,800), (p,im.size)
        return im.convert("RGB")
def loss(a,b,x,y):
    # Difference to the SAME BUILD with shadows disabled. Independent of the panel's base opacity.
    return (sum(b.getpixel((x,y)))-sum(a.getpixel((x,y))))/3.
def prof(a,b,x,y,w,h,side):
    # Median across straight (non-corner) center samples, not across the changing scene.
    return [round(median(loss(a,b,2*x+w+k,2*(y+h)+d if side=="bottom" else 2*y-1-d) for k in (-6,-3,0,3,6)),2) for d in range(34)]
def check(root):
    src={md: (load(root,md,"on"),load(root,md,"off")) for md in ("baseline","candidate")}
    assert (root/"friends26-baseline-evidence/source-commit.txt").read_text().strip()=="52d5fa71fbeb9940da4900a4feb5ed7bef00b19b"
    for label,x,y,w,h in [("friends",110,145,150,51),("island",365,145,102,27)]:
        curves={}
        for md,(on,off) in src.items():
            curves[md]=[]
            for side in ("bottom","top"):
                curve=prof(on,off,x,y,w,h,side)
                curves[md].append(curve)
                print(md,label,side,curve)
                assert all(abs(v)<=1 for v in curve[28:]),(label,md,"far field changed")
            # Colored background and visible panel geometry must both genuinely be rendered.
            base=off.getpixel((2*x+w,2*(y+h)+5))
            assert sum(base)>420,(label,md,"unexpected backdrop",base)
            inside=(2*(x+w-15),2*(y+h-5))
            assert sum(off.getpixel(inside))<sum(base)-50,(label,md,"no actual panel",off.getpixel(inside),base)
            if md=="candidate":
                assert on.getpixel(inside)==off.getpixel(inside),(label,"body dimmed by shadow")
        a=curves["baseline"][0];b,t=curves["candidate"]
        qa={round(v) for v in a if v>1};qb={round(v) for v in b if v>1}
        assert len(qb)>=4 and len(qb)>len(qa),(label,"no extra visible gradient levels",qa,qb)
        assert sum(b)>sum(t)+1,(label,"directional lower/upper separation",sum(b),sum(t))
        assert all(y<=x+2 for x,y in zip(b,b[1:])),(label,"discontinuous falloff",b)
        assert any(abs(u-v)>1 for u,v in zip(a,b)),(label,"old and new exterior equivalent")
        # Baseline and candidate controls must have exactly the same captured reference inputs
        # along both full sample strips, or apparent differences could come from the backdrop.
        for px in (2*x+w-6,2*x+w,2*x+w+6):
            for py in list(range(2*y-34,2*y))+list(range(2*(y+h),2*(y+h)+34)):
                assert src["baseline"][1].getpixel((px,py))==src["candidate"][1].getpixel((px,py)),(label,"unequal control")
        print("PASS",label,"visible lower-edge levels:",len(qa),"->",len(qb))
    print("CHROMA26_MATCHED_PIXELS_PASS")
if __name__=="__main__": check(Path(sys.argv[1]))
