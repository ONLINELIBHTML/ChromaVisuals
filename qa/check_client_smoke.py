"""Turn real module lifecycle markers into a conservative per-instance report.
A silently-contained mod warning is a FAIL, not a successful visual test."""
import re
import sys
from pathlib import Path

log = Path("client-smoke-logs/console.log").read_text(encoding="utf-8", errors="replace")
rows = {}
current = None
errors = []
iris_notices = []
allow_count = 167
for line in log.splitlines():
    if "CV_MODULE_BEGIN " in line:
        current = line.split("CV_MODULE_BEGIN ", 1)[1]
        rows[current] = ("INCOMPLETE", "no completion marker")
    elif "CV_MODULE_ERROR " in line:
        ident, reason = line.split("CV_MODULE_ERROR ", 1)[1].rsplit("|", 1)
        rows[ident] = ("FAIL", reason)
        errors.append(line)
    elif "CV_MODULE_LIFECYCLE_OK " in line:
        ident = line.split("CV_MODULE_LIFECYCLE_OK ", 1)[1]
        if rows.get(ident, ("", ""))[0] != "FAIL":
            rows[ident] = ("LIFECYCLE_PASS", "enable, 3 real ticks, disable, restore; not full functionality")
    elif "CV_MODULE_END " in line:
        current = None
    elif "CV_MODULE_SKIP " in line:
        ident, reason = line.split("CV_MODULE_SKIP ", 1)[1].rsplit("|", 1)
        rows[ident] = ("SKIP", reason)
    # Iris can report nonfatal pipeline compatibility diagnostics separately from a Chroma lifecycle failure.
    elif re.search(r"\b(?:WARN|ERROR)\].*\(Iris(?:/[^)]*)?\)", line, re.I):
        iris_notices.append((current or "(outside lifecycle)") + " | " + line)
    # Guarded render/tick errors must not be hidden by the intentionally resilient runtime.
    elif (re.search(r"\b(?:WARN|ERROR)\].*\(ChromaVisuals(?:/[^)]*)?\)", line, re.I)
          or re.search(r"\[ChromaVisuals\].*(failed|failure|exception|retry|disabled|turned off)", line, re.I)):
        errors.append(line)
        if current is not None:
            rows[current] = ("FAIL", "mod diagnostic: " + line)
        else:
            # An unattributed diagnostic is still a test failure; do not guess its module.
            pass

out = Path("client-smoke-logs/module-results.tsv")
with out.open("w", encoding="utf-8") as report:
    report.write("status\tclass\tname\treason\n")
    for key, (status, reason) in rows.items():
        clazz, name = key.split("|", 1)
        report.write(f"{status}\t{clazz}\t{name}\t{reason.replace(chr(9), ' ')}\n")
counts = {k: sum(status == k for status, _ in rows.values())
          for k in ("LIFECYCLE_PASS", "SKIP", "FAIL", "INCOMPLETE")}
print("MODULE RESULTS", counts)
if iris_notices:
    Path("client-smoke-logs/iris-render-notices.txt").write_text("\n".join(iris_notices) + "\n", encoding="utf-8")
    print("IRIS DIAGNOSTICS (not proof of visual correctness):")
    print("\n".join(iris_notices))
if errors:
    print("MOD DIAGNOSTICS:")
    print("\n".join(errors))
if (counts["LIFECYCLE_PASS"] != allow_count or counts["FAIL"] or counts["INCOMPLETE"] or errors
        or not re.search(r"CV_MODULE_TOTAL tested=" + str(allow_count) + r" registry=\d+ direct_errors=0", log)):
    sys.exit(1)
