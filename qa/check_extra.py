"""Independent acceptance-oracle for supplemental Sodium native snapshots; no mod I/O."""
import json
from pathlib import Path
import sys

KEYS = ("use_entity_culling", "use_fog_occlusion", "use_block_face_culling",
        "animate_only_visible_textures", "chunk_build_defer_mode")
BK = ("useEntityCulling", "useFogOcclusion", "useBlockFaceCulling",
      "animateOnlyVisibleTextures", "chunkBuildDeferMode")
ORIGINAL = dict(zip(KEYS, (False, False, False, False, "ZERO_FRAMES")))
CAP = dict(zip(KEYS, (True, True, True, True, "ALWAYS")))
EDITED = {**ORIGINAL, "use_block_face_culling": True}
def owned(snapshot): return {k: snapshot["disk"]["performance"][k] for k in KEYS}
def rest(snapshot):
    return {k: {a:b for a,b in v.items() if a not in KEYS} if k=="performance" else v
            for k,v in snapshot["disk"].items()}
def no_replacement(a,b):
    for attr in ("sha256","mtime"): assert a[attr] == b[attr], attr
    if a.get("fileKey") is not None:
        assert a["fileKey"] == b["fileKey"], "inode/fileKey"
    assert a["disk"]==b["disk"]
def state(x, value, guard, disk=True):
    assert x["memory"]==value, x["memory"]
    assert x["guard"]==guard, x["guard"]
    if disk:
        assert owned(x)==value, owned(x)
        assert x["disk"]["advanced"]["cpu_render_ahead_limit"]==guard
def backup_has_original(x):
    backup=x["backup"]
    for k,n in zip(KEYS,BK):
        v=ORIGINAL[k];cap=CAP[k]
        assert backup["sodium:performance."+n]==(str(v).lower() if isinstance(v,bool) else v), n
        assert backup["sodium-owned:sodium:performance."+n]==(str(cap).lower() if isinstance(cap,bool) else cap), "ownership marker: "+n
def cold(x, value, guard): state(x["cold"],value,guard)
def after_apply(x, guard):
    state(x,CAP,guard,disk=False)
    assert owned(x) in (ORIGINAL,CAP)
    assert x["disk"]["advanced"]["cpu_render_ahead_limit"]==guard

def check(scenario, x):
    state(x["baseline"], ORIGINAL, 3)
    final=x["final"];assert final["backup"]=={}, "backup not cleared after verified recovery"
    if scenario == "no-save":
        state(x["active"],CAP,3,disk=False)
        assert owned(x["active"])==ORIGINAL
        no_replacement(x["baseline"],x["active"])
        state(final,ORIGINAL,3);no_replacement(x["baseline"], final)
        cold(x,ORIGINAL,3)
    elif scenario == "initially-off":
        state(x["active"],ORIGINAL,3)
        state(x["edited"],EDITED,2)
        state(final,EDITED,2);no_replacement(x["edited"], final)
        cold(x,EDITED,2)
    elif scenario == "release-reclaim":
        after_apply(x["applied"],2)
        state(x["released"],ORIGINAL,2);assert rest(x["released"])==rest(x["applied"])
        state(x["edited"],EDITED,4)
        state(x["recapped"],CAP,4,disk=False);assert owned(x["recapped"]) == EDITED
        state(x["applied_again"],CAP,5,disk=False)
        assert owned(x["applied_again"]) in (EDITED,CAP)
        assert x["applied_again"]["disk"]["advanced"]["cpu_render_ahead_limit"]==5
        state(final,EDITED,5);assert rest(final)==rest(x["applied_again"])
        cold(x,EDITED,5)
    elif scenario == "blocked-then-retry":
        after_apply(x["applied"],2)
        state(x["blocked"],ORIGINAL,2,disk=False)
        assert x["blocked"]["blockedUnchanged"] is True
        backup_has_original(x["blocked"])
        state(x["retried"],CAP,2,disk=False);backup_has_original(x["retried"])
        state(final,ORIGINAL,2);assert rest(final)==rest(x["applied"])
        cold(x,ORIGINAL,2)
    else: raise ValueError(scenario)

if __name__=="__main__":
    check(sys.argv[1], json.loads(Path(sys.argv[2]).read_text(encoding="utf8")))
    print("SODIUM_EXTRA_ORACLE_PASS",sys.argv[1])
