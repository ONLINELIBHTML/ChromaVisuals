#!/usr/bin/env bash
set -euo pipefail
export CV_CAPTURE_DIR="$PWD/promo-capture"
mkdir -p "$CV_CAPTURE_DIR"
cd "$GITHUB_WORKSPACE"
./gradlew --no-daemon runClientGameTest --stacktrace > "$CV_CAPTURE_DIR/client.log" 2>&1 || { grep -E "CV_SMOOTH|AssertionError|ERROR|Exception|Failed|movement_speed" "$CV_CAPTURE_DIR/client.log" | tail -50; tail -40 "$CV_CAPTURE_DIR/client.log"; exit 1; }
test -f "$CV_CAPTURE_DIR/complete"
grep -E 'CV_SMOOTH_CAPTURE|CV_SMOOTH_COMPLETE' "$CV_CAPTURE_DIR/client.log"
accepted=$(find build run -type f -name eula.txt -exec grep -il '^eula=true' {} + 2>/dev/null || true)
test -z "$accepted"
python3 - "$CV_CAPTURE_DIR" <<'PY'
import pathlib,sys,hashlib,json,struct,subprocess,statistics,os
out=pathlib.Path(sys.argv[1])
count=int(os.environ['CV_FRAME_COUNT'])
files=sorted((out/'frames').glob('*.png'))
assert len(files)==count,len(files)
assert [f.name for f in files]==[f"{i:05d}.png" for i in range(count)]
dim=struct.unpack(">II",files[0].read_bytes()[16:24])
assert dim==(1024,1280),dim
hashes=[hashlib.sha256(f.read_bytes()).hexdigest() for f in files]
assert len(set(hashes))==count,(len(set(hashes)),len(files))
(out/'source-sha256.txt').write_text('\n'.join(h+"  "+f.name for h,f in zip(hashes,files))+'\n')
# Scaled real-pixel temporal differences reveal repeats and outliers.
args=['ffmpeg','-v','error','-framerate','30','-i',str(out/'frames/%05d.png'),'-vf','crop=iw:ih*0.48:0:ih*0.31,scale=144:120','-f','rawvideo','-pix_fmt','rgb24','-']
raw=subprocess.check_output(args); size=144*120*3
assert len(raw)==size*count
frames=[raw[i*size:(i+1)*size] for i in range(count)]
adj=[sum(abs(a-b) for a,b in zip(frames[i-1],frames[i]))/size for i in range(1,count)]
stats={"source":"Minecraft.renderFrame RETURN hook, official main target Screenshot; index-ordered actual rendered frames, producer pauses if readback queue fills","native_dimensions":dim,"captured_original":len(files),"source_distinct_png":len(set(hashes)),"downscaled_distinct_rgb":len(set(frames)),"adjacent_mean_abs_8bit":statistics.mean(adj),"adjacent_median":statistics.median(adj),"adjacent_p95":sorted(adj)[int(len(adj)*.95)],"adjacent_max":max(adj),"adjacent_max_index":adj.index(max(adj))+1,"adjacent_diffs":adj,"capture_clock":"real capture time separate; offline each frame once at 30 fps","output_seconds":count/30}
assert len(set(frames))==count,stats
assert min(adj)>0.02 and max(adj)<35,stats
(out/'source-frames.json').write_text(json.dumps(stats,indent=2)); print({k:v for k,v in stats.items() if k!='adjacent_diffs'})
PY
clip="$CV_CAPTURE_DIR/ChromaVisuals-RC5-smooth-${CV_SCENE}.mp4"
ffmpeg -v error -framerate 30 -i "$CV_CAPTURE_DIR/frames/%05d.png" -an -c:v libx264 -threads 2 -preset fast -crf 15 -pix_fmt yuv420p -movflags +faststart "$clip"
ffprobe -v error -show_streams -show_format -of json "$clip" > "$CV_CAPTURE_DIR/ffprobe.json"
ffmpeg -v error -i "$clip" -map 0:v:0 -f framemd5 "$CV_CAPTURE_DIR/decoded.txt"
ffmpeg -v error -i "$clip" -vf "fps=1,scale=240:-1,tile=5x2" -frames:v 1 "$CV_CAPTURE_DIR/contact.jpg"
python3 - "$CV_CAPTURE_DIR" <<'PY'
import json,sys,pathlib,os
count=int(os.environ['CV_FRAME_COUNT']); p=pathlib.Path(sys.argv[1]); m=json.loads((p/'ffprobe.json').read_text()); s=m['streams'][0]
assert len(m['streams'])==1 and s['codec_type']=='video'
assert (s['width'],s['height'])==(1024,1280) and s['r_frame_rate']=='30/1' and int(s['nb_frames'])==count,m
assert abs(float(m['format']['duration'])-count/30)<0.002
rows=[x.split(',')[-1].strip() for x in (p/'decoded.txt').read_text().splitlines() if x and x[0]!='#']
assert len(rows)==len(set(rows))==count
print("Decoded",len(rows),"frames, all distinct at 30 fps; offline render, not a gameplay performance claim")
PY
sha256sum "$clip" > "$CV_CAPTURE_DIR/sha256.txt"
