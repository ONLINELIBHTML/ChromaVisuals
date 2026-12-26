#!/usr/bin/env bash
set -euo pipefail
export CV_CAPTURE_DIR="$PWD/promo-capture"
mkdir -p "$CV_CAPTURE_DIR"
status=0
./gradlew --no-daemon runClientGameTest --stacktrace > "$CV_CAPTURE_DIR/client.log" 2>&1 || { status=$?; tail -160 "$CV_CAPTURE_DIR/client.log"; }
grep 'CV_NAV_PASS\|CV_NAV_EVENT\|CV_NAV_COMPLETE' "$CV_CAPTURE_DIR/client.log" > "$CV_CAPTURE_DIR/events.txt"
for kind in search profile; do
if ! grep -q "CV_NAV_PASS $kind frames=290" "$CV_CAPTURE_DIR/client.log"; then continue; fi
python3 - "$CV_CAPTURE_DIR" "$kind" <<'PY'
import pathlib,sys,hashlib,json,os
from PIL import Image,ImageChops,ImageStat
p=pathlib.Path(sys.argv[1]);kind=sys.argv[2];files=sorted((p/kind).glob('*.png'))
assert len(files)==290,len(files)
out=p/(kind+'-unique');out.mkdir();seen=set();index=[];diffs=[];prev=None
for f in files:
 with Image.open(f) as image:
  image=image.convert('RGB')
  assert image.size==(1280,720)
  view=image.crop((20,20,1260,650))
  digest=hashlib.sha256(view.tobytes()).hexdigest()
  if digest in seen:continue
  seen.add(digest)
  if prev is not None:diffs.append(sum(ImageStat.Stat(ImageChops.difference(view,prev)).mean)/3)
  prev=view;index.append(int(f.stem))
  os.link(f,out/('%05d.png'%len(index)))
assert len(index)>=240,(kind,len(index))
assert sum(x>0.01 for x in diffs)>=len(diffs)*.80,(kind,len(diffs),sum(x>0.01 for x in diffs))
e=dict(source='Minecraft main render target per-frame capture',sourceFrames=len(files),distinctUICropFrames=len(index),duration=len(index)/30,renderMode='offline, 30 distinct actual captures per second',sourceIndex=index,meaningfulMotionCount=sum(x>.01 for x in diffs))
(p/(kind+'.json')).write_text(json.dumps(e,indent=2))
print(kind,e['sourceFrames'],e['distinctUICropFrames'],e['duration'],e['meaningfulMotionCount'])
PY
ffmpeg -loglevel error -framerate 30 -start_number 1 -i "$CV_CAPTURE_DIR/$kind-unique/%05d.png" -an -c:v libx264 -threads 3 -preset fast -crf 14 -pix_fmt yuv420p -movflags +faststart "$CV_CAPTURE_DIR/$kind.mp4"
ffmpeg -loglevel error -i "$CV_CAPTURE_DIR/$kind.mp4" -map 0:v:0 -f framemd5 "$CV_CAPTURE_DIR/$kind-decoded.txt"
ffmpeg -loglevel error -i "$CV_CAPTURE_DIR/$kind.mp4" -vf 'fps=1/2,scale=480:-1,tile=2x3' -frames:v 1 "$CV_CAPTURE_DIR/$kind.jpg"
python3 - "$CV_CAPTURE_DIR" "$kind" <<'PY'
import pathlib,sys,json
p=pathlib.Path(sys.argv[1]);kind=sys.argv[2];d=json.loads((p/(kind+'.json')).read_text())
rows=[x.split(',')[-1].strip() for x in (p/(kind+'-decoded.txt')).read_text().splitlines() if x and x[0]!='#']
assert len(rows)==d['distinctUICropFrames'] and len(set(rows))==len(rows),(kind,len(rows),len(set(rows)),d)
PY
done
sha256sum "$CV_CAPTURE_DIR"/*.mp4 > "$CV_CAPTURE_DIR/sha256.txt"

exit "$status"
