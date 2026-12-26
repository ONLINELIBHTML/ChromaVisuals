#!/usr/bin/env bash
set -euo pipefail
export CV_CAPTURE_DIR="$PWD/promo-capture"
mkdir -p "$CV_CAPTURE_DIR"
./gradlew --no-daemon runClientGameTest --stacktrace > "$CV_CAPTURE_DIR/client.log" 2>&1 || { tail -160 "$CV_CAPTURE_DIR/client.log"; exit 1; }
grep 'CV_SMOOTH_PASS\|CV_SMOOTH_EVENT\|CV_SMOOTH_COMPLETE' "$CV_CAPTURE_DIR/client.log" > "$CV_CAPTURE_DIR/events.txt"
# Crop only outer border and tiny diagnostics footer before hashing. Only accept one-to-one
# distinct captured UI frames; no interpolation, timestamps or animation overlays used for verification.
python3 - "$CV_CAPTURE_DIR" <<'PY'
import pathlib,sys,hashlib,json,os
from PIL import Image,ImageChops,ImageStat
p=pathlib.Path(sys.argv[1]); files=sorted((p/'frames').glob('*.png'))
assert len(files)==340,len(files)
out=p/'unique';out.mkdir();seen=set();index=[];diffs=[];prev=None
for f in files:
 with Image.open(f) as image:
  image=image.convert('RGB')
  assert image.size==(1280,720),image.size
  view=image.crop((20,20,1260,650))
  digest=hashlib.sha256(view.tobytes()).hexdigest()
  if digest in seen:continue
  seen.add(digest)
  if prev is not None:diffs.append(sum(ImageStat.Stat(ImageChops.difference(view,prev)).mean)/3)
  prev=view
  index.append(int(f.stem))
  os.link(f,out/('%05d.png'%len(index)))
assert len(index)>=300,(len(index),index)
assert sum(x>0.01 for x in diffs)>=len(diffs)*.90,(len(diffs),sum(x>0.01 for x in diffs))
e=dict(source='Minecraft main render target, per-frame capture',sourceFrames=len(files),distinctUICropFrames=len(index),duration=len(index)/30,renderMode='offline, one captured frame per output frame at 30fps',sourceIndex=index,meaningfulMotionCount=sum(x>.01 for x in diffs))
(p/'source.json').write_text(json.dumps(e,indent=2))
print(e['sourceFrames'],e['distinctUICropFrames'],e['duration'],e['meaningfulMotionCount'])
PY
ffmpeg -loglevel error -framerate 30 -start_number 1 -i "$CV_CAPTURE_DIR/unique/%05d.png" -an -c:v libx264 -threads 3 -preset fast -crf 14 -pix_fmt yuv420p -movflags +faststart "$CV_CAPTURE_DIR/studio.mp4"
ffmpeg -loglevel error -i "$CV_CAPTURE_DIR/studio.mp4" -map 0:v:0 -f framemd5 "$CV_CAPTURE_DIR/decoded.txt"
ffmpeg -loglevel error -i "$CV_CAPTURE_DIR/studio.mp4" -vf 'fps=1/2,scale=480:-1,tile=2x3' -frames:v 1 "$CV_CAPTURE_DIR/contact.jpg"
python3 - "$CV_CAPTURE_DIR" <<'PY'
import pathlib,sys,json
p=pathlib.Path(sys.argv[1]);d=json.loads((p/'source.json').read_text())
rows=[x.split(',')[-1].strip() for x in (p/'decoded.txt').read_text().splitlines() if x and x[0]!='#']
assert len(rows)==d['distinctUICropFrames'] and len(set(rows))==len(rows),(len(rows),len(set(rows)),d)
PY
sha256sum "$CV_CAPTURE_DIR/studio.mp4" > "$CV_CAPTURE_DIR/sha256.txt"
