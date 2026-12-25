from pathlib import Path
import re, sys
text=Path("client-smoke-logs/console.log").read_text(encoding="utf-8",errors="replace")
required={
  "TITLE_EMPTY_TELEMETRY",
  "LOCAL_LIST_NAME_SERVER_SELF_PING_PACKETS",
  "REAL_TIME_SYNC_TPS",
  "REAL_SLOW_HEARTBEAT_LAG",
  "REAL_HEARTBEAT_RECOVERY",
  "NEGATIVE_XZ_CHUNK_REGION_PORTAL_SPAWN",
  "CLOCK_NOON",
  "CLOCK_MIDNIGHT",
  "REAL_NETHER_DIMENSION_AND_SPAWN_GUARD",
  "REAL_RETURN_OVERWORLD",
  "ACTUAL_HELD_DURABILITY_AND_OVERFLOW_HUD",
  "REAL_PANEL_DETACH_ATTACH",
  "ACTUAL_LOCAL_DEATH",
  "DISCONNECT_TELEMETRY_CLEAR",
  "DISCONNECT_HUD_OWNER_RELEASE",
  "LATE_DISCONNECT_PRESERVES_NEW_HUD",
  "NEW_WORLD_NO_STALE_DEATH",
  "FUNCTIONAL_DONE",
}
passed=set(re.findall(r"CV_ASSIST_([A-Z_]+)_PASS",text))
for case in sorted(required):
    print(("PASS" if case in passed else "FAIL/NOT RUN"),case)
if passed != required:
    sys.exit("missing cases: "+repr(required-passed))
if re.search(r"HUD data provider failed:|HUD panel draw failed:|FATAL ERROR in native method",text):
    sys.exit("actual Assist renderer diagnostic found")
print("PASS all "+str(len(required))+" Assist functional stages")
