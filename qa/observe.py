"""Verify actual synthetic test data; never write to Minecraft's files."""
import json, os, sys
from pathlib import Path
p=Path(os.environ["CV_PROOF"]).resolve(); game=Path((p/"game-dir.txt").read_text()).resolve()
assert game!=Path.cwd().resolve() and game.is_relative_to(Path.cwd().resolve())
read=lambda n:json.loads((p/(n+".json")).read_text())
sodium=lambda:json.loads((game/"config/sodium-options.json").read_text())
owned=("use_entity_culling","use_fog_occlusion","use_block_face_culling","animate_only_visible_textures","chunk_build_defer_mode")
extract=lambda o:{k:o["performance"][k] for k in owned}
if sys.argv[1]=="between":
    raw=(game/"options.txt").read_text().splitlines()
    vanilla={k:json.loads(v) for l in raw for k,sep,v in [l.partition(":")] if sep and k in ["simulationDistance","entityShadows","menuBackgroundBlurriness"]}
    x={"sodiumDisk":sodium(),"vanillaDisk":vanilla,"backup":json.loads((game/"config/chromavisuals/optimization_backup.json").read_text())}
    (p/"between.json").write_text(json.dumps(x,sort_keys=True))
    print("SODIUM_BETWEEN",extract(x["sodiumDisk"]),vanilla,"backup="+str(len(x["backup"])))
elif sys.argv[1]=="verdict":
    seed=read("baseline");change=read("after-apply");cold=read("cold");between=read("between")
    expected=dict(zip(owned,[False,False,False,False,"ZERO_FRAMES"]));cap=dict(zip(owned,[True,True,True,True,"ALWAYS"]))
    assert seed["sodiumMemory"]==extract(seed["sodiumDisk"])==expected
    assert change["sodiumMemory"]==cap and change["unrelatedMemory"]==2
    # If a future fix prevents capped values being written in the first place, that is valid.
    assert extract(change["sodiumDisk"]) in (expected,cap)
    v={"simulationDistance":9,"entityShadows":True,"menuBackgroundBlurriness":7}
    assert seed["vanillaMemory"]==v and change["vanillaMemory"]==dict(zip(v,[5,False,0]))
    checks={"betweenOwned":extract(between["sodiumDisk"])==expected,"betweenVanilla":between["vanillaDisk"]==v,
      "coldMemory":cold["sodiumMemory"]==expected,"coldDisk":extract(cold["sodiumDisk"])==expected,"coldVanilla":cold["vanillaMemory"]==v,
      "consumedBackup":between["backup"]=={},"coldGuard":cold["unrelatedMemory"]==2}
    def others(x):return {k:({a:b for a,b in vv.items() if a not in owned} if k=="performance" else vv) for k,vv in x.items()}
    def unowned(label,x):
        checks[label+"OtherPropertiesUnchanged"]=others(x)==others(change["sodiumDisk"])
        checks[label+"UserEdit"]=x["advanced"]["cpu_render_ahead_limit"]==2
    unowned("between",between["sodiumDisk"]);unowned("cold",cold["sodiumDisk"])
    if os.environ["SCENARIO"]=="disabled":
        now=read("after-disable");checks["immediateMemory"]=now["sodiumMemory"]==expected;checks["immediateDisk"]=extract(now["sodiumDisk"])==expected
        checks["immediateVanilla"]=now["vanillaMemory"]==v;unowned("immediate",now["sodiumDisk"])
    verdict={"exact":os.environ["EXACT"],"matrix":os.environ["CV_MATRIX"],"scenario":os.environ["SCENARIO"],"expected":expected,
             "diskOnApply":extract(change["sodiumDisk"]),"between":extract(between["sodiumDisk"]),"cold":cold["sodiumMemory"],"checks":checks}
    (p/"verdict.json").write_text(json.dumps(verdict,indent=2,sort_keys=True))
    print("SODIUM_DURABILITY_VERDICT",json.dumps(verdict,sort_keys=True))
    if not all(checks.values()):raise SystemExit("original options were not restored, or an unrelated setting changed")
else: raise ValueError(sys.argv[1])
