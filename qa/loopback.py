"""QA-only: production protocol on loopback. Observe request count and two fixture sentinels only."""
import importlib.util
import json
import os
import sys
import threading
from pathlib import Path

def start(game, scratch):
    spec = importlib.util.spec_from_file_location("qa_isolated_relay", game / "social-service/server.py")
    srv = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(srv)
    lock = threading.Lock()
    count = 0
    def update(key, value):
        tmp = scratch / (key + ".new")
        tmp.write_text(value)
        os.replace(tmp, scratch / key)
    class Observed(srv.Store):
        def action(self, verb, path, q, obj, auth, ip):
            nonlocal count
            with lock:
                count += 1
                update("count", str(count))
                request = json.dumps([path, q, obj], sort_keys=True).casefold()
                if any(s.casefold() in request for s in ("MapleEcho", "NightMoss")):
                    update("leaked", "yes")
            return super().action(verb, path, q, obj, auth, ip)
    os.umask(0o077)
    scratch.mkdir(mode=0o700, parents=True, exist_ok=True)
    update("count", "0")
    with srv.Server(("127.0.0.1", 0), Observed(scratch / "test.db")) as server:
        update("origin", f"http://127.0.0.1:{server.server_port}")
        server.serve_forever()

if __name__ == "__main__":
    start(Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve())
