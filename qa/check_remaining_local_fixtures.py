"""Validate observed result markers, emitting honest scope-limited per-module TSV."""
from pathlib import Path
import csv
import re
import sys

ROOT=Path("client-local-fixture-logs")
ROOT.mkdir(exist_ok=True)
with Path("qa/remaining-local-fixtures.tsv").open(encoding="utf-8") as handle:
    rows=list(csv.DictReader(handle, delimiter="\t"))
assert len(rows)==69 and len({r["class"] for r in rows})==69
expected={r["class"]:r["grade"] for r in rows if r["grade"]!="NOT_RUN"}
assert len(expected)==41
log=(ROOT/"console.log").read_text(encoding="utf-8",errors="replace")
events={}
begins={}
for marker, ident, grade in re.findall(r"CV_LOCAL_FIXTURE_(BEGIN|PASS|FAIL) ([^\s|]+)\|(MODEL|WORLD)",log):
    if marker=="BEGIN":
        begins.setdefault(ident,[]).append(grade)
    else:
        events.setdefault(ident,[]).append((marker,grade))
unexpected=(set(events)|set(begins))-set(expected)
errors=[]
if unexpected:
    errors.append("unexpected cases: "+str(sorted(unexpected)))
out=[]
for row in rows:
    ident,grade=row["class"],row["grade"]
    if grade=="NOT_RUN":
        status="NOT_RUN"
    elif begins.get(ident)==[grade] and events.get(ident)==[("PASS",grade)]:
        status=grade+"_PASS"
    else:
        status=grade+"_FAIL" if events.get(ident)==[("FAIL",grade)] else "INCOMPLETE_OR_DUPLICATE"
        errors.append(ident+": "+status)
    out.append({"status":status,**row})
with (ROOT/"module-results.tsv").open("w",encoding="utf-8",newline="") as handle:
    writer=csv.DictWriter(handle,fieldnames=["status","class","grade","name","scope_or_reason"],delimiter="\t")
    writer.writeheader()
    writer.writerows(out)
totals=re.findall(r"CV_LOCAL_FIXTURE_TOTAL cases=(\d+) failures=(\d+)",log)
if totals!=[("41","0")]:
    errors.append("missing or failed final fixture totals: "+str(totals))
summary={status:sum(row["status"]==status for row in out) for status in sorted({r["status"] for r in out})}
print("Local fixture results:", summary, "(includes separate Free Look disconnect fixture)")
print("PASS only verifies the scope in module-results.tsv; no complete gameplay claim.")
if errors:
    print("\n".join(errors),file=sys.stderr)
    sys.exit(1)
