"""Compare isolated framebuffer captures, with repeated OFF and restored controls.
The pixel threshold describes only these fixed fixtures, not full pack compatibility."""
import sys
from pathlib import Path
from PIL import Image, ImageChops
import json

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
    ("sky", ["sky-horizon","sky-aurora"], (.12,.12,.88,.69)),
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
        verdict = ("UNSTABLE_CONTROL" if max(noise["changed"],restore["changed"]) >= .015 else
                   ("VISIBLE" if s["changed"] >= max(.025, 5*max(noise["changed"],restore["changed"])) and s["mean_rgb_delta"] >= 1.0
                    else "NO_CLEAR_EFFECT"))
        results[name] = dict(effect=s,repeat_off=noise,restored=restore,verdict=verdict)
        print("CV_FRAME_METRIC",name,json.dumps(results[name]))
# An invisible effect is a QA finding, never mark it as a successful visual comparison.
Path("client-smoke-logs/pixel-report.json").write_text(json.dumps(results,indent=2)+"\n")
sys.exit(int(any(x["verdict"]!="VISIBLE" for x in results.values())))
