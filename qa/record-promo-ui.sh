#!/usr/bin/env bash
set -euo pipefail
export CV_CAPTURE_DIR="$PWD/promo-capture"
mkdir -p "$CV_CAPTURE_DIR"
./gradlew --no-daemon runClientGameTest --stacktrace > "$CV_CAPTURE_DIR/client.log" 2>&1 || { tail -100 "$CV_CAPTURE_DIR/client.log"; exit 1; }
grep 'CV_UI_COMPLETE' "$CV_CAPTURE_DIR/client.log"
grep 'CV_UI_EVENT\|CV_UI_CLIP' "$CV_CAPTURE_DIR/client.log" > "$CV_CAPTURE_DIR/events.txt"
for kind in compare scene; do
  python3 - "$CV_CAPTURE_DIR" "$kind" <<'PY'
from pathlib import Path
import sys,json,hashlib
out=Path(sys.argv[1]); kind=sys.argv[2];fs=sorted((out/kind).glob('*.png'))
t=[int(f.name.split('-')[0])/1e6 for f in fs];hs={hashlib.sha256(f.read_bytes()).digest() for f in fs}
assert len(t)>=65 and t[-1]-t[0]>12 and len(hs)>=4,(len(t),len(hs),t)
rows=['ffconcat version 1.0']
for i,f in enumerate(fs):
    rows+=["file '"+kind+"/"+f.name+"'",'duration %.6f'%max(.001,t[i+1]-t[i] if i+1<len(t) else .05)]
rows+=["file '"+kind+"/"+fs[-1].name+"'"]
(out/(kind+'.ffconcat')).write_text('\n'.join(rows)+'\n')
(out/(kind+'.json')).write_text(json.dumps(dict(source="official Minecraft main render target",frames=len(t),distinct=len(hs),span=t[-1]-t[0])))
PY
  ffmpeg -loglevel error -f concat -safe 0 -i "$CV_CAPTURE_DIR/$kind.ffconcat" -t 13.4 -vf fps=24,scale=1280:720:flags=lanczos,setsar=1 -an -c:v libx264 -threads 2 -preset fast -crf 15 -pix_fmt yuv420p -movflags +faststart "$CV_CAPTURE_DIR/$kind.mp4"
  ffmpeg -loglevel error -i "$CV_CAPTURE_DIR/$kind.mp4" -vf 'fps=1/2,scale=480:-1,tile=2x3' -frames:v 1 "$CV_CAPTURE_DIR/$kind.jpg"
done
sha256sum "$CV_CAPTURE_DIR"/*.mp4 > "$CV_CAPTURE_DIR/sha256.txt"
