"""Compare isolated framebuffer captures, with repeated OFF and restored controls.
The pixel threshold describes only these fixed fixtures, not full pack compatibility."""
import os
import sys
from pathlib import Path
from PIL import Image, ImageChops
import json
import statistics

root = Path("build/run/clientGameTest/cv-normal-frames")
def region(name, rect):
    im = Image.open(root / (name + ".png")).convert("RGB")
    w,h = im.size
    assert w >= 200 and h >= 100, im.size
    return im.crop(tuple(int(v * (w if i % 2 == 0 else h)) for i,v in enumerate(rect)))

def stats(a,b):
    delta = ImageChops.difference(a,b)
    px = list(delta.getdata())
    return {"changed": round(sum(max(p) >= 10 for p in px)/len(px),6),
            "mean_rgb_delta": round(sum(sum(p) for p in px)/len(px)/3,4), "pixels":len(px)}

results = {}
for scene, targets, rect in [
    ("sky", ["sky-horizon","sky-aurora","sky-stars"], (.12,.12,.88,.69)),
    ("ground", ["ground-snow"], (.15,.18,.85,.82)),
]:
    off = region(scene+"-off-a", rect)
    other = region(scene+"-off-b", rect)
    reset = region(scene+"-restored", rect)
    noise = stats(off,other)
    restore = stats(other,reset)
    for name in targets:
        target = region(name, rect)
        s = stats(other,target)
        # Demand a measurable effect above noise and reversion. No pixel-perfect cross-driver assumption.
        fraction = .000025 if name == "sky-stars" else .025
        min_delta = .001 if name == "sky-stars" else 1.0
        verdict = ("UNSTABLE_CONTROL" if max(noise["changed"],restore["changed"]) >= .015 else
                   ("VISIBLE" if s["changed"] >= max(fraction, 5*max(noise["changed"],restore["changed"])) and s["mean_rgb_delta"] >= min_delta
                    else "NO_CLEAR_EFFECT"))
        results[name] = dict(effect=s,repeat_off=noise,restored=restore,verdict=verdict)
        print("CV_FRAME_METRIC",name,json.dumps(results[name]))
# Occlusion proof: a real wall must be visible relative to empty sky; its central
# face must not light up with the aurora. The exposed side in the same frame must.
mask = (.46,.38,.54,.55)
edge = (.12,.18,.30,.65)
wall = region("wall-off",mask)
installed = stats(region("sky-restored",mask),wall)
blocked = stats(wall,region("wall-on",mask))
restored = stats(wall,region("wall-restored",mask))
exposed = stats(region("wall-off",edge),region("wall-on",edge))
ok = installed["changed"] > .75 and blocked["changed"] < .002 and restored["changed"] < .002 and exposed["changed"] > .025
results["occlusion"] = dict(wall_installed=installed,blocked=blocked,restored=restored,exposed=exposed,verdict="VISIBLE" if ok else "FAILED")
print("CV_FRAME_OCCLUSION",json.dumps(results["occlusion"]))
# An invisible effect is a QA finding, never mark it as a successful visual comparison.
# Confirm the fixture actually touched final framebuffer pixels; the public Iris
# API alone may fail closed. The control must not contain either paired witness.
active=os.environ["CV_COMPAT_PROFILE"]=="iris-active"
def witness(name):
    im=Image.open(root/(name+".png")).convert("RGB")
    w,h=im.size
    def fraction(rx, target):
        patch=im.crop((int(w*(rx-.005)),int(h*.91),int(w*(rx+.005)),int(h*.92)))
        pix=list(patch.getdata())
        return sum(max(abs(c-t) for c,t in zip(p,target))<=5 for p in pix)/len(pix)
    return [fraction(.025,(213,50,184)),fraction(.055,(29,206,85))]
wtn=witness("sky-off-a")
assert (min(wtn)>.95 if active else max(wtn)<.05), ("unexpected framebuffer shader witness",wtn)
results["pack-witness"]={"coverage":wtn,"verdict":"VISIBLE"}
for w,h in [(854,480),(1280,720)]:
    names=[x+"-"+str(w) for x in ("world","menu","close")]
    for n in names:
        with Image.open(root/(n+".png")) as im:
            assert im.size==(w,h),(n,im.size)
    roi=(.3,.27,.7,.73)
    before,menu,after=[region(n,roi) for n in names]
    opened=stats(before,menu)
    closed=stats(menu,after)
    reset=stats(before,after)
    assert min(opened["changed"],closed["changed"])>.25, ("menu did not paint across central region",w,opened,closed)
    assert reset["changed"]<.08, ("world not restored after menu",w,reset)
    results["menu-"+str(w)]=dict(opened=opened,closed=closed,reset=reset,verdict="VISIBLE")
    print("CV_FRAME_MENU",w,opened,closed,reset)
print("CV_FRAME_PACK_WITNESS",active,wtn)
# New opacity contract on the exact atmosphere candidate. At alpha zero
# these overlays must yield the *same* control picture. Half-opacity Aurora
# animation is not frozen, so directional brightness is only an envelope check.
roi=(.12,.12,.88,.69)
base=region("sky-off-a",roi)
for name in ("horizon","aurora"):
    full=stats(base,region("sky-"+name,roi))
    half=stats(base,region("sky-"+name+"-half",roi))
    zero=stats(base,region("sky-"+name+"-transparent",roi))
    fraction=half["mean_rgb_delta"]/max(.00001,full["mean_rgb_delta"])
    assert zero["changed"]<.001 and zero["mean_rgb_delta"]<.01,("zero opacity still visible",name,zero)
    evidence={"opaque":full,"half":half,"zero":zero,"single_mean_delta_ratio":fraction}
    if name == "horizon":
        # Static band, same geometry. Here a strict ratio is meaningful.
        ratio_ok=.47<fraction<.53
    else:
        # Six real animated full–half–full triplets. A ratio above 0.84
        # in a distant single sample may just be phase variation. Bracketed
        # comparison and aggregation cancel first-order temporal drift.
        pairs=[]
        for i in range(6):
            vals=[stats(base,region("sky-aurora-"+key+"-"+str(i),roi))["mean_rgb_delta"]
                  for key in ("full-before","half-pair","full-after")]
            ref=(vals[0]+vals[2])/2
            pairs.append(dict(before=vals[0],half=vals[1],after=vals[2],ratio=vals[1]/max(.00001,ref)))
        median=statistics.median(p["ratio"] for p in pairs)
        weighted=sum(p["half"] for p in pairs)/sum((p["before"]+p["after"])/2 for p in pairs)
        evidence.update(bracketed=pairs,median_ratio=median,weighted_ratio=weighted)
        ratio_ok=.35<median<.67 and .35<weighted<.67
    results[name+"-opacity"]={**evidence,"verdict":"VISIBLE" if ratio_ok else "INVALID_OPACITY"}
    print("CV_FRAME_OPACITY",name,json.dumps(results[name+"-opacity"]))
Path("client-smoke-logs/pixel-report.json").write_text(json.dumps(results,indent=2)+"\n")
sys.exit(int(any(x["verdict"]!="VISIBLE" for x in results.values())))
