#!/usr/bin/env bash
set -euo pipefail
export CV_CAPTURE_DIR="$PWD/promo"
mkdir -p "$CV_CAPTURE_DIR"
cd "$GITHUB_WORKSPACE"
# Disposable local-only test relay, no account or public requests.
python3 social-service/server.py --host 127.0.0.1 --port 18747 --db "$RUNNER_TEMP/demo-social.sqlite" --ttl 600 > "$RUNNER_TEMP/demo-relay.log" 2>&1 &
pid=$!;trap 'kill "$pid" 2>/dev/null || true' EXIT
curl --retry 4 --retry-connrefused --max-time 4 -fsS http://127.0.0.1:18747/healthz >/dev/null
set +e
./gradlew --no-daemon runClientGameTest --stacktrace > "$CV_CAPTURE_DIR/client.log" 2>&1
result=$?
set -e
grep -E 'CV_DEMO_COMPLETE|CV_ALL_NIGHT_DEMOS_COMPLETE|AssertionError|ERROR|Failed' "$CV_CAPTURE_DIR/client.log" |tail -30 || true
accepted=$(find build run -type f -name eula.txt -exec grep -il '^eula=true' {} + 2>/dev/null || true)
test -z "$accepted"
export result
# Encode every completed scene even if a later independent stage was not reached.
python3 - "$CV_CAPTURE_DIR" <<'PY'
import pathlib,sys,hashlib,json,struct,subprocess,statistics
out=pathlib.Path(sys.argv[1]); complete=[]
for scene in ['friends-hud','friends-chat','block-gradient','rainbow']:
 p=out/scene
 if not (p/'complete').exists():continue
 files=sorted((p/'frames').glob('*.png'))
 assert len(files)==240 and [x.name for x in files]==[f"{i:05d}.png" for i in range(240)]
 dim=struct.unpack(">II",files[0].read_bytes()[16:24]);assert dim==(864,1536),dim
 hashes=[hashlib.sha256(f.read_bytes()).hexdigest() for f in files]
 assert len(set(hashes))==240
 (p/'source-sha256.txt').write_text('\n'.join(h+"  "+f.name for h,f in zip(hashes,files))+'\n')
 # Check full native pixels at a fixed 216x384 sampling size, with no titles added.
 raw=subprocess.check_output(['ffmpeg','-v','error','-framerate','30','-i',str(p/'frames/%05d.png'),'-vf','scale=216:384','-f','rawvideo','-pix_fmt','rgb24','-'])
 size=216*384*3;assert len(raw)==size*240
 frames=[raw[i*size:(i+1)*size] for i in range(240)]
 vals=[sum(abs(a-b) for a,b in zip(frames[i-1],frames[i]))/size for i in range(1,240)]
 stats={'scene':scene,'method':'one real Minecraft render per source frame; isolated synthetic localhost only','native_dimensions':dim,'source_distinct_png':len(set(hashes)),'source_distinct_rgb':len(set(frames)),'min_adjacent':min(vals),'median_adjacent':statistics.median(vals),'max_adjacent':max(vals),'output_seconds':8.0,'frames':len(files)}
 (p/'source-frames.json').write_text(json.dumps(stats,indent=2)); print(stats)
 clip=p/f'ChromaVisuals-native-{scene}.mp4'
 subprocess.run(['ffmpeg','-v','error','-framerate','30','-i',str(p/'frames/%05d.png'),'-an','-c:v','libx264','-threads','3','-preset','fast','-crf','13','-pix_fmt','yuv420p','-movflags','+faststart',str(clip)],check=True)
 subprocess.run(['ffmpeg','-v','error','-i',str(clip),'-vf','fps=1,scale=216:384,tile=4x2','-frames:v','1',str(p/'contact.jpg')],check=True)
 complete.append(scene)
print('Captured',complete)
PY
test "$result" = 0
grep -F 'CV_ALL_NIGHT_DEMOS_COMPLETE' "$CV_CAPTURE_DIR/client.log"
