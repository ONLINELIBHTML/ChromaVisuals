"""Validate actual HUD case markers from the real dev client; preserve partial evidence on failure."""
import re,sys
from pathlib import Path
p=Path("client-smoke-logs/console.log")
log=p.read_text(encoding="utf-8",errors="replace")
cases={}
current=None
diags=[]
for line in log.splitlines():
    if "CV_HUD_CASE_BEGIN " in line:
        current=line.split("CV_HUD_CASE_BEGIN ",1)[1].strip()
        cases[current]=("INCOMPLETE","no completion marker")
    elif "CV_HUD_CASE_PASS " in line:
        c=line.split("CV_HUD_CASE_PASS ",1)[1].strip()
        if cases.get(c,("",""))[0]!="FAIL": cases[c]=("PASS","actual observation")
    elif "CV_HUD_CASE_FAIL " in line:
        c,reason=line.split("CV_HUD_CASE_FAIL ",1)[1].split(" | ",1)
        cases[c]=("FAIL",reason)
    elif "CV_HUD_CASE_END " in line:
        current=None
    elif (re.search(r"\b(?:WARN|ERROR)\].*\(ChromaVisuals(?:/[^)]*)?\)",line,re.I)
          or re.search(r"\[ChromaVisuals\].*(failed|failure|exception|retry|disabled|turned off)",line,re.I)):
        diags.append(line)
        if current is not None: cases[current]=("FAIL","mod diagnostic: "+line)
expected={"HEALTH_ARMOR_HUNGER_SAT_XP","ARMOR_DURABILITY","POTION_REFRESH_CLEAR","DYNAMIC_ISLAND_NOTICE","HUD_NOTICE_LANES","TARGET_HUD_PICK_DAMAGE_HOLD","SCALED_POTION_TARGET_BOUNDS","BAR_EDGE_BOUNDS"}
with Path("client-smoke-logs/hud-results.tsv").open("w",encoding="utf-8") as f:
    f.write("status\tcase\treason\n")
    for case in sorted(expected):
        status,reason=cases.get(case,("NOT RUN","no start marker"))
        f.write(f"{status}\t{case}\t{reason.replace(chr(9),' ')}\n")
        print(status,case,reason)
for d in diags:print("MOD DIAGNOSTIC:",d)
if set(cases)!=expected or any(v[0]!="PASS" for v in cases.values()) or diags or "CV_HUD_DISCONNECT_PASS" not in log or "CV_HUD_TOTAL cases=8 failures=0" not in log:
    sys.exit(1)
