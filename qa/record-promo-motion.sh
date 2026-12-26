#!/usr/bin/env bash
set -euo pipefail
export CV_CAPTURE_DIR="$PWD/promo-capture"
mkdir -p "$CV_CAPTURE_DIR"
cd "$GITHUB_WORKSPACE"
./gradlew --no-daemon runClientGameTest --stacktrace > "$CV_CAPTURE_DIR/client.log" 2>&1 || { tail -150 "$CV_CAPTURE_DIR/client.log"; exit 1; }
# Fabric's test window can be intentionally hidden. Read the normal main render target
# via Minecraft's built-in Screenshot API instead of trying to show/record a hidden X window.
test -f "$CV_CAPTURE_DIR/complete"
grep -E 'CV_PROMO_MOTION_PASS|CV_PROMO_FRAME_COUNT|CV_PROMO_COMPLETE' "$CV_CAPTURE_DIR/client.log"
accepted=$(find build run -type f -name eula.txt -exec grep -il '^eula=true' {} + 2>/dev/null || true)
test -z "$accepted" || { echo "Unexpected EULA acceptance"; exit 1; }
python3 - "$CV_CAPTURE_DIR" <<'PY'
import pathlib,sys,hashlib,json,struct
out=pathlib.Path(sys.argv[1])
files=sorted((out/'frames').glob('*.png'))
assert len(files)>=100,len(files)
native=struct.unpack(">II",files[0].read_bytes()[16:24]); assert native==(864,1080),native
clock=[int(f.name.split('-')[0])/1e6 for f in files]
assert 11.8<clock[-1]-clock[0]<12.6,(clock[0],clock[-1])
hashes=[hashlib.sha256(p.read_bytes()).hexdigest() for p in files]
assert len(set(hashes))>=100
rows=['ffconcat version 1.0']
for i,f in enumerate(files):
    rows.append("file 'frames/"+f.name+"'")
    rows.append('duration %.6f' % max(0.001,clock[i+1]-clock[i] if i+1<len(files) else 1/24))
rows.append("file 'frames/"+files[-1].name+"'")
(out/'frames.ffconcat').write_text('\n'.join(rows)+'\n')
(out/'source-frames.json').write_text(json.dumps({"native":native,"source":"Minecraft normal main render target (official Screenshot API)","frames":len(files),"distinct":len(set(hashes)),"span":clock[-1]-clock[0],"frameTimes":clock},indent=2))
print("Captured",len(files),"normal render frames,",len(set(hashes)),"distinct,",clock[-1]-clock[0],"seconds")
PY
clip="$CV_CAPTURE_DIR/ChromaVisuals-RC5-${CV_SCENE}.mp4"
ffmpeg -v error -f concat -safe 0 -i "$CV_CAPTURE_DIR/frames.ffconcat" -t 12 -vf "fps=24,scale=864:1080:flags=lanczos,setsar=1" -an -c:v libx264 -threads 2 -preset fast -crf 17 -pix_fmt yuv420p -movflags +faststart "$clip"
ffprobe -v error -show_streams -show_format -of json "$clip" > "$CV_CAPTURE_DIR/ffprobe.json"
ffmpeg -v error -i "$clip" -map 0:v:0 -f framemd5 "$CV_CAPTURE_DIR/decoded.txt"
ffmpeg -v error -i "$clip" -vf "fps=1/2,scale=240:-1,tile=3x2" -frames:v 1 "$CV_CAPTURE_DIR/contact.jpg"
python3 - "$CV_CAPTURE_DIR" <<'PY'
import json,sys,pathlib
p=pathlib.Path(sys.argv[1]); m=json.loads((p/'ffprobe.json').read_text())
assert len(m['streams'])==1 and m['streams'][0]['codec_type']=='video',m
assert (m['streams'][0]['width'],m['streams'][0]['height'])==(864,1080),m
assert 11.5<=float(m['format']['duration'])<=12.5,m
rows=[x.split(',')[-1].strip() for x in (p/'decoded.txt').read_text().splitlines() if x and x[0]!='#']
assert len(rows)>=270,(len(rows),m)
unique=len(set(rows)); assert unique>=100,(unique,len(rows))
print("Decoded",len(rows),"frames,",unique,"distinct; silent",m['format']['duration'],"sec")
PY
sha256sum "$clip" > "$CV_CAPTURE_DIR/sha256.txt"
