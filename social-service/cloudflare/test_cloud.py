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

def nickname_acceptance(launch, script, db, python=False):
    with launch(script,db) as bare:
        a,b,c=[bare.register(n) for n in ("Requestor","ExactNick","ThirdPlayer")]
        assert bare.post("request",{"name":"ExactNick"},(401,))=={"error":"unauthorized"}
        assert bare.post("account/name",{"name":"Attacker"},(401,))=={"error":"unauthorized"}
        assert a.post("request",{"name":"eXaCtNiCk"})=={"ok":True}
        assert b.state()["incoming"]==[{"id":a.id,"name":"Requestor"}]
        assert a.state()["outgoing"]==[{"id":b.id,"name":"ExactNick"}]
        assert a.state()["friends"]==[]
        b.peer("accept",a)
        first=a.chat(b,"Still friends")["message"]
        assert b.post("account/name",{"name":"RenamedNick"})=={"ok":True}
        assert b.state()["self"]=={"id":b.id,"name":"RenamedNick"}
        assert a.state()["friends"][0]["id"]==b.id
        assert a.state()["friends"][0]["name"]=="RenamedNick"
        assert b.read(a)["messages"]==[first]
        assert c.post("request",{"name":"ExactNick"},(404,))=={"error":"not_found"}
        duplicate=bare.register("RENAMEDNICK")
        assert c.post("request",{"name":"renamednick"},(409,))=={"error":"ambiguous_name"}
        assert not c.state()["outgoing"] and not duplicate.state()["incoming"]
        assert c.post("request",{"name":"RenamedNick","id":b.id},(400,))=={"error":"invalid_peer"}
        # Legacy code still selects a particular account, never a silently chosen nickname.
        c.peer("request",b)
        assert c.state()["outgoing"]==[{"id":b.id,"name":"RenamedNick"}]
        b.peer("block",c)
        duplicate.post("account/name",{"name":"DifferentNick"})
        assert c.post("request",{"name":"RenamedNick"},(404,))=={"error":"not_found"}
        assert a.post("request",{"name":"requestor"},(400,))=={"error":"invalid_peer"}
        duplicate.post("account/name",{"name":"REQUESTOR"})
        assert a.post("request",{"name":"Requestor"},(409,))=={"error":"ambiguous_name"}
        assert a.post("request",{"name":"bad name"},(400,))=={"error":"invalid_name"}
        assert a.post("account/name",{"name":"x\u2028"},(400,))=={"error":"invalid_name"}
        probe=bare.register("ProbeOnly")
        for i in range(12):
            assert probe.post("request",{"name":"Absent_"+str(i)},(404,))=={"error":"not_found"}
        assert probe.post("request",{"name":"RenamedNick"},(429,))=={"error":"rate_limited"}
        assert not probe.state()["outgoing"]
        identities=(a.me,b.me,c.me,duplicate.me)
        print("CV_NICK_ACCEPTANCE_PASS exact case-insensitive request, consent, rename, duplicate/self/blocked and lookup rate")
    if python:
        # Emulate an earlier SQLite schema lacking the new non-unique name index.
        import sqlite3
        with contextlib.closing(sqlite3.connect(db)) as con,con:
            con.execute("DROP INDEX users_by_name_ci")
    with launch(script,db) as bare:
        a,b,c,duplicate=(acceptance.Client(bare.root,i) for i in identities)
        assert b.state()["self"]=={"id":b.id,"name":"RenamedNick"}
        assert a.state()["friends"][0]["name"]=="RenamedNick"
        assert b.read(a)["messages"]==[first]
        assert c.post("request",{"name":"RenamedNick"},(404,))=={"error":"not_found"}
        assert c.post("request",{"name":"Requestor"},(409,))=={"error":"ambiguous_name"}
        if python:
            with contextlib.closing(sqlite3.connect(db)) as con:
                assert con.execute("SELECT 1 FROM sqlite_master WHERE type='index' AND name='users_by_name_ci'").fetchone()
        print("CV_NICK_ACCEPTANCE_PASS identity/friends/chat/blocks/collisions survive restart and safe index migration")

if __name__=="__main__":
    if len(sys.argv)>1 and sys.argv[1]=="--python":
        with tempfile.TemporaryDirectory(prefix="cv-social-sync-") as tmp:
            with acceptance.launch(HERE.parent/"server.py",Path(tmp)/"db.sqlite3") as bare:
                sync_acceptance(bare)
        with tempfile.TemporaryDirectory(prefix="cv-social-nick-") as tmp:
            nickname_acceptance(acceptance.launch,HERE.parent/"server.py",Path(tmp)/"db.sqlite3",python=True)
    else:
        acceptance.launch=worker_launch
        with tempfile.TemporaryDirectory(prefix="cv-social-worker-") as tmp:
            acceptance.run(None,Path(tmp)/"acceptance.sqlite3")
        with tempfile.TemporaryDirectory(prefix="cv-social-worker-sync-") as tmp:
            with worker_launch(None,Path(tmp)/"db.sqlite3") as bare:
                sync_acceptance(bare)
        with tempfile.TemporaryDirectory(prefix="cv-social-worker-nick-") as tmp:
            nickname_acceptance(worker_launch,None,Path(tmp)/"db.sqlite3")
