#!/usr/bin/env bash
set -euo pipefail
export CV_CAPTURE_DIR="$PWD/promo-capture"
mkdir -p "$CV_CAPTURE_DIR"
cd "$GITHUB_WORKSPACE"
./gradlew --no-daemon runClientGameTest --stacktrace > "$CV_CAPTURE_DIR/client.log" 2>&1 &
launcher=$!
trap 'kill "$launcher" 2>/dev/null || true' EXIT
# Wait for the production client to finish loading the synthetic arena.
for ((i=0; i<420; i++)); do
  test -f "$CV_CAPTURE_DIR/ready" && break
  kill -0 "$launcher" || { tail -100 "$CV_CAPTURE_DIR/client.log"; exit 1; }
  sleep 1
done
test -f "$CV_CAPTURE_DIR/ready" || { tail -100 "$CV_CAPTURE_DIR/client.log"; exit 1; }
xwininfo -root -tree > "$CV_CAPTURE_DIR/windows.txt"
# The explicit 1280x720 resize uses Fabric's supported game test input API.
window=$(python3 - "$CV_CAPTURE_DIR/windows.txt" <<'PY'
import sys,re
text=open(sys.argv[1]).read()
rows=[line for line in text.splitlines() if re.search(r'\b1280x720[+-]',line) and re.match(r'\s*0x[0-9a-f]+',line)]
if not rows:
    print(text,file=sys.stderr)
    raise SystemExit("No 1280x720 rendered game window found")
named=[r for r in rows if re.search(r'Minecraft|ChromaVisuals',r,re.I)]
print((named or rows)[-1].split()[0])
PY
)
echo "Recording window $window"
xwininfo -id "$window" >> "$CV_CAPTURE_DIR/windows.txt"
ffmpeg -nostdin -hide_banner -loglevel warning -f x11grab -draw_mouse 0 -framerate 24 -window_id "$window" -video_size 1280x720 -i "$DISPLAY" -t 12 -an -c:v libx264 -threads 2 -preset ultrafast -crf 18 -pix_fmt yuv420p -movflags +faststart "$CV_CAPTURE_DIR/ChromaVisuals-RC5-gameplay.mp4" > "$CV_CAPTURE_DIR/capture.log" 2>&1 &
recorder=$!
# Handshake: only after the screen recorder is active should the orbit/walking begin.
sleep 0.3
kill -0 "$recorder"
touch "$CV_CAPTURE_DIR/started"
wait "$recorder"
touch "$CV_CAPTURE_DIR/recorded"
wait "$launcher" || { tail -150 "$CV_CAPTURE_DIR/client.log"; exit 1; }
trap - EXIT
test -f "$CV_CAPTURE_DIR/complete"
grep -F 'CV_PROMO_MOTION_PASS' "$CV_CAPTURE_DIR/client.log"
grep -F 'CV_PROMO_COMPLETE' "$CV_CAPTURE_DIR/client.log"
accepted=$(find build run -type f -name eula.txt -exec grep -il '^eula=true' {} + 2>/dev/null || true)
test -z "$accepted" || { echo "Unexpected EULA acceptance"; exit 1; }
clip="$CV_CAPTURE_DIR/ChromaVisuals-RC5-gameplay.mp4"
ffprobe -v error -show_streams -show_format -of json "$clip" > "$CV_CAPTURE_DIR/ffprobe.json"
ffmpeg -v error -i "$clip" -map 0:v:0 -f framemd5 "$CV_CAPTURE_DIR/decoded.txt"
ffmpeg -v error -i "$clip" -vf "fps=1/3,scale=480:-1,tile=2x2" -frames:v 1 "$CV_CAPTURE_DIR/contact.jpg"
python3 - "$CV_CAPTURE_DIR" <<'PY'
import json,sys,pathlib
p=pathlib.Path(sys.argv[1])
m=json.loads((p/'ffprobe.json').read_text())
assert len(m['streams'])==1 and m['streams'][0]['codec_type']=='video',m
assert (m['streams'][0]['width'],m['streams'][0]['height'])==(1280,720),m
assert 11.5<=float(m['format']['duration'])<=12.5,m
rows=[x.split(',')[-1].strip() for x in (p/'decoded.txt').read_text().splitlines() if x and x[0]!='#']
assert len(rows)>=270,(len(rows),m)
unique=len(set(rows)); assert unique>=100,(unique,len(rows))
print("Decoded",len(rows),"frames,",unique,"distinct; silent",m['format']['duration'],"sec")
PY
sha256sum "$clip" > "$CV_CAPTURE_DIR/sha256.txt"
