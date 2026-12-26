#!/usr/bin/env python3
"""Official Wrangler local integration; no Cloudflare login, remote binds or production deploy."""
import contextlib
import importlib.util
import os
from pathlib import Path
import signal
import socket
import subprocess
import sys
import tempfile
import time
import urllib.error

HERE=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location("acceptance", HERE.parent/"tests"/"acceptance.py")
acceptance=importlib.util.module_from_spec(spec)
spec.loader.exec_module(acceptance)

@contextlib.contextmanager
def worker_launch(_script,db):
    """Keep Wrangler SQLite storage across server restart while isolating fake identities."""
    with socket.socket() as probe:
        probe.bind(("127.0.0.1",0))
        port=probe.getsockname()[1]
    tmp=Path(db).parent
    log=tmp/"wrangler.log"
    args=[str(HERE/"node_modules"/".bin"/"wrangler"),"dev","--local",
          "--ip","127.0.0.1","--port",str(port),"--var","PRESENCE_TTL:3",
          "--persist-to",str(tmp/"sqlite")]
    env={**os.environ,"WRANGLER_SEND_METRICS":"false","WRANGLER_HIDE_BANNER":"true"}
    with log.open("wb") as out:
        proc=subprocess.Popen(args,cwd=HERE,env=env,stdout=out,stderr=out,start_new_session=True)
        try:
            root=f"http://127.0.0.1:{port}"
            until=time.monotonic()+90
            while True:
                if proc.poll() is not None: raise RuntimeError("local Wrangler exited")
                try:
                    # A health probe enters the migrated DO, not just an outer Worker route.
                    import json, urllib.request
                    with urllib.request.urlopen(root+"/healthz",timeout=3) as resp:
                        if json.load(resp)=={"ok":True,"version":1}:break
                except (urllib.error.URLError,TimeoutError):
                    if time.monotonic()>=until:raise RuntimeError("local Worker readiness timeout")
                    time.sleep(.3)
            yield acceptance.Client(root)
        except BaseException:
            # Local synthetic CI only; server does not log request bodies or credentials.
            print(log.read_text(errors="replace")[-12000:],file=sys.stderr)
            raise
        finally:
            # Wrangler can spawn workerd; clean only our test process group.
            try: os.killpg(proc.pid,signal.SIGTERM)
            except ProcessLookupError: pass
            try:proc.wait(10)
            except subprocess.TimeoutExpired:
                try: os.killpg(proc.pid,signal.SIGKILL)
                except ProcessLookupError:pass
                proc.wait(5)

def sync_acceptance(bare):
    for bad in ("A\n","B\r","C\u2028","D\u2029","_é","", "x"*17):
        assert bare.post("register",{"name":bad},(400,))["error"]=="invalid_name"
    a,b,c=[bare.register(n) for n in ("SyncAlice","SyncBob","SyncCara")]
    def sync(me,**fields):
        return me.post("sync",{"online":True,"shareServer":False,"server":None,**fields})
    # Missing credentials and invalid heartbeat are not partial successes.
    bare.post("sync",{"online":True},(401,))
    a.post("sync",{"online":"yes"},(400,))
    baseline=sync(a)
    assert baseline["messages"]==[] and baseline["messagesError"] is None
    assert baseline["friends"]==[] and baseline["self"]["id"]==a.id
    a.peer("request",b);b.peer("accept",a)
    sent=b.chat(a,"Привет! 👩‍💻")["message"]
    sync(b,shareServer=True,server="play.beta.example:25567")
    s=sync(a,shareServer=True,server="play.alpha.example:25565",peer=b.id,after=0)
    assert s["friends"][0]["server"]=="play.beta.example:25567"
    assert s["messages"]==[sent] and s["messagesError"] is None
    assert sync(a,peer=b.id,after=sent["id"])["messages"]==[]
    # Unauthorized chat is isolated to the chat result; valid presence is still processed.
    s=sync(a,peer=c.id,shareServer=True,server="play.alpha.example:25565")
    assert s["messages"]==[] and s["messagesError"]=="not_friends"
    s=sync(a,peer="bad",after=0)
    assert s["messages"]==[] and s["messagesError"]=="invalid_peer"
    for cursor in (-1,1.25,True,"1",None,2**53):
        s=sync(a,peer=b.id,after=cursor)
        assert s["messages"]==[] and s["messagesError"]=="invalid_cursor"
    # Same-state coalescing cannot delay hide or sign-off.
    sync(a,shareServer=True,server="play.alpha.example:25565")
    assert sync(b)["friends"][0]["server"]=="play.alpha.example:25565"
    sync(a,shareServer=False,server="192.168.5.4")
    assert sync(b)["friends"][0]["server"] is None
    sync(a,online=False)
    assert sync(b)["friends"][0]["online"] is False
    a.peer("remove",b)
    s=sync(a,peer=b.id)
    assert s["friends"]==[] and s["messages"]==[] and s["messagesError"]=="not_friends"
    print("CV_SYNC_ACCEPTANCE_PASS authentication, heartbeat/state, cursor, hide/offline, isolated denied chat, removal")

if __name__=="__main__":
    if len(sys.argv)>1 and sys.argv[1]=="--python":
        with tempfile.TemporaryDirectory(prefix="cv-social-sync-") as tmp:
            with acceptance.launch(HERE.parent/"server.py",Path(tmp)/"db.sqlite3") as bare:
                sync_acceptance(bare)
    else:
        acceptance.launch=worker_launch
        with tempfile.TemporaryDirectory(prefix="cv-social-worker-") as tmp:
            acceptance.run(None,Path(tmp)/"acceptance.sqlite3")
        with tempfile.TemporaryDirectory(prefix="cv-social-worker-sync-") as tmp:
            with worker_launch(None,Path(tmp)/"db.sqlite3") as bare:
                sync_acceptance(bare)
