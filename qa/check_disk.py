"""Observe the exact same synthetic instance between JVMs. Never repair its files."""
from pathlib import Path
import json, os, sys

p=Path(os.environ["CV_PROOF"]).resolve()
phase=sys.argv[1]
fields=("simulationDistance","entityShadows","menuBackgroundBlurriness")
read=lambda name: json.loads((p/name).read_text(encoding="utf8"))
def subset(obj):
    return {k:obj[k] for k in fields}
orig=subset(read("original.json"))
cap=subset(read("capped.json"))
assert all(orig[k]!=cap[k] for k in fields), "test must distinguish all three options"
if phase=="between":
    d=Path((p/"game-dir.txt").read_text(encoding="utf8")).resolve()
    assert d.is_relative_to(Path.cwd().resolve()) and d!=Path.cwd().resolve(), "expected isolated Fabric test runtime"
    saved={}
    for line in (d/"options.txt").read_text(encoding="utf8").splitlines():
        k,sep,v=line.partition(":")
        if sep and k in fields:
            assert k not in saved
            saved[k]=v
    saved=subset(saved)
    backup=json.loads((d/"config/chromavisuals/optimization_backup.json").read_text(encoding="utf8"))
    assert backup=={}, f"shutdown must restore then invalidate backup, still {len(backup)} keys"
    assert (d/"config/chromavisuals/configs/Lifecycle-22.json").is_file()
    assert not (d/".chromavisuals-private/social.json").exists()
    (p/"between.json").write_text(json.dumps(saved,sort_keys=True),encoding="utf8")
    print("CHROMA_LIFE_DATA between-jvms",json.dumps(saved,sort_keys=True), "backup cleared")
elif phase=="verdict":
    checkpoints=["between","cold","cold-disk"]
    if os.environ["SCENARIO"]=="disabled": checkpoints.insert(0,"disabled-immediate")
    readings={k:subset(read(k+".json")) for k in checkpoints}
    verdict={"scenario":os.environ["SCENARIO"],"mode":os.environ["MODE"],"exact_commit":os.environ["EXACT"],"expected":orig,"whenSavedWithPreset":cap,"observed":readings,
             "matching":{label:values==orig for label,values in readings.items()}}
    print("CHROMA_LIFE_VERDICT",json.dumps(verdict,sort_keys=True))
    (p/"verdict.json").write_text(json.dumps(verdict,indent=2,sort_keys=True),encoding="utf8")
    if not all(verdict["matching"].values()):
        raise SystemExit("durability regression: original preferences were not restored at every checkpoint")
else:
    raise SystemExit("phase")
