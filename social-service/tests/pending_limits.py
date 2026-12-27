#!/usr/bin/env python3
"""Shared parity fixture for inbox quotas. Synthetic old-state rows only: no HTTP or real accounts.

Direct action() calls exercise the real Worker/Python SQL authorization and budgets.
Existing local HTTP/official Wrangler suites exercise the transport and Durable Object runtime.
"""
import contextlib
import hashlib
import json
from pathlib import Path
import sqlite3
import subprocess
import sys
import tempfile
import time

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from server import Store, Error


def fixture():
    users, edges, messages, ops = [], [], [], []
    def new(label="User"):
        i = len(users) + 1
        user = {"id": f"{i:012x}", "name": f"{label}{i}"[:16], "token": "T" + f"{i:042x}"}
        users.append(user)
        return user["id"]
    def link(requester, peer, accepted=False):
        a, b = sorted((requester, peer))
        edges.append([a, b, requester, int(accepted)])
    def cohort(owner, count, accepted=False, inbound=False):
        peers = [new("Fixture") for _ in range(count)]
        for peer in peers:
            link(peer if inbound else owner, owner if inbound else peer, accepted)
        return peers
    def mutate(actor, action, peer, status=200, error=None):
        ops.append(dict(who=actor, verb="POST", path="/v1/"+action, obj={"id":peer},
                        expect={"status":status,"body":{"error":error} if error else {"ok":True}}))
    def state(actor, friends, incoming, outgoing, blocked=None, ids=None):
        count={"friends":friends,"incoming":incoming,"outgoing":outgoing}
        if blocked is not None:count["blocked"]=blocked
        ops.append(dict(who=actor,verb="GET",path="/v1/state",expect={"status":200,"counts":count,"ids":ids or {}}))
    # An old .9-valid inbox with all 256 slots occupied by UNACCEPTED incoming invitations.
    legacy, trusted, other = new("Legacy"), new("Trusted"), new("Other")
    old_incoming = cohort(legacy,256,inbound=True)
    state(legacy,0,256,0,0,{"incoming":old_incoming})
    mutate(legacy,"request",trusted)
    state(legacy,0,256,1,0,{"incoming":old_incoming,"outgoing":[trusted]})
    mutate(other,"request",legacy,409,"limit_reached")  # grandfathered inbox keeps every row; no new overflow
    mutate(legacy,"accept",old_incoming[0])
    state(legacy,1,255,1,0,{"friends":[old_incoming[0]],"incoming":old_incoming[1:],"outgoing":[trusted]})
    mutate(legacy,"block",old_incoming[1])
    mutate(old_incoming[1],"request",legacy,404,"not_found")
    mutate(legacy,"remove",old_incoming[2])
    state(legacy,1,253,1,1,{"friends":[old_incoming[0]],"incoming":old_incoming[3:],"blocked":[old_incoming[1]]})
    # Independent recipient cap at 64 and idempotency, reopen after removal/block.
    inbox, first, second, third, own_target = (new("Inbox"),new("First"),new("Second"),new("Third"),new("Own"))
    existing = cohort(inbox,63,inbound=True)
    state(inbox,0,63,0)
    mutate(first,"request",inbox);mutate(first,"request",inbox)
    state(inbox,0,64,0,0,{"incoming":existing+[first]})
    mutate(second,"request",inbox,409,"limit_reached")
    mutate(inbox,"remove",existing[0]);mutate(second,"request",inbox)
    state(inbox,0,64,0,0,{"incoming":existing[1:]+[first,second]})
    mutate(inbox,"block",existing[1]);mutate(third,"request",inbox)
    mutate(existing[1],"request",inbox,404,"not_found")
    mutate(inbox,"request",own_target)
    state(inbox,0,64,1,1,{"incoming":existing[2:]+[first,second,third],"outgoing":[own_target],"blocked":[existing[1]]})
    # Sender at exact 256 owned limit has ALREADY reserved the pending outgoing slot.
    owner, acceptor, spare, blocked_by_cap = new("Owner"),new("Acceptor"),new("Spare"),new("Overflow")
    owned = cohort(owner,255,accepted=True)
    state(owner,255,0,0)
    mutate(owner,"request",acceptor);state(owner,255,0,1)
    mutate(owner,"request",spare,409,"limit_reached")
    mutate(acceptor,"accept",owner);state(owner,256,0,0)
    mutate(owner,"remove",owned[0]);mutate(owner,"request",spare);mutate(owner,"request",blocked_by_cap,409,"limit_reached")
    state(owner,255,0,1)
    # A recipient's full owned budget may still receive pending; cannot accept until there is room.
    full, sender = new("Full"),new("Sender")
    full_peers = cohort(full,256,accepted=True)
    mutate(sender,"request",full);state(full,256,1,0)
    mutate(full,"accept",sender,409,"limit_reached");state(full,256,1,0)
    mutate(full,"remove",full_peers[0]);mutate(full,"accept",sender);state(full,256,0,0)
    # Defensive invariants for an inconsistent/externally restored over-budget sender.
    # The old public API could not create this shape; seed it directly, keep pending visible.
    over, recipient = new("Over"),new("Recipient")
    over_peers=cohort(over,256,accepted=True)
    link(over,recipient)
    mutate(recipient,"accept",over,409,"limit_reached");state(recipient,0,1,0)
    mutate(over,"remove",over_peers[0]);mutate(recipient,"accept",over);state(over,256,0,0)
    # Preserve unrelated trusted relation and retained conversation across reinitialization/budget changes.
    a,b=new("History"),new("History")
    link(a,b,accepted=True);p,q=sorted((a,b));ts=int(time.time())
    messages.append([p,q,a,"Synthetic retained conversation",ts])
    state(a,1,0,0,0,{"friends":[b]});state(b,1,0,0,0,{"friends":[a]})
    ops.append(dict(who=a,verb="GET",path="/v1/messages",q={"peer":b,"after":"0"},
                    expect={"status":200,"body":{"messages":[{"id":1,"from":a,"to":b,"text":"Synthetic retained conversation","ts":ts}]}}))
    assert len(users)<2000
    return dict(users=users,edges=edges,messages=messages,ops=ops)


def python_run(f, dbpath):
    def snapshot(path):
        with contextlib.closing(sqlite3.connect(path)) as db:
            return tuple(db.execute("SELECT * FROM "+table+" ORDER BY 1,2").fetchall()
                         for table in ("users","edges","blocks","messages"))
    store=Store(dbpath)
    users={u["id"]:u for u in f["users"]}
    with contextlib.closing(store.connect()) as db, db:
        db.executemany("INSERT INTO users(id,name,token_hash) VALUES(?,?,?)",
                       [(u["id"],u["name"],hashlib.sha256(u["token"].encode()).digest()) for u in f["users"]])
        db.executemany("INSERT INTO edges(a,b,requester,accepted) VALUES(?,?,?,?)",f["edges"])
        db.executemany("INSERT INTO messages(a,b,sender,text,ts) VALUES(?,?,?,?,?)",f["messages"])
    original=snapshot(dbpath)
    store=Store(dbpath)
    assert snapshot(dbpath)==original,"legacy storage changed when reopening schema"
    results=[]
    for op in f["ops"]:
        try:
            status,body=store.action(op["verb"],op["path"],{k:[v] for k,v in op.get("q",{}).items()},
                                     op.get("obj",{}),"Bearer "+users[op["who"]]["token"],"127.0.0.1")
        except Error as e:status,body=e.status,{"error":e.code}
        results.append(dict(status=status,body=body))
    return dict(legacyPreserved=True,results=results)


def check(f, output, label):
    assert output["legacyPreserved"] is True
    assert len(output["results"])==len(f["ops"])
    for n,(op,actual) in enumerate(zip(f["ops"],output["results"])):
        expected=op["expect"]; context=(label,n,op["path"],op["who"])
        assert actual["status"]==expected["status"],(context,actual["status"],expected["status"])
        if "body" in expected:assert actual["body"]==expected["body"],(context,"body mismatch")
        for key,count in expected.get("counts",{}).items():
            assert len(actual["body"][key])==count,(context,key,len(actual["body"][key]),count)
        for key,ids in expected.get("ids",{}).items():
            assert {r["id"] for r in actual["body"][key]}==set(ids),(context,key,"identity mismatch")
    print(label,"PENDING_LIMITS_PASS",len(f["ops"]),"synthetic actions; old rows preserved, separate inbox and owned budgets, accept limits, block/remove/reopen, unrelated history",flush=True)


def check_response_bound():
    # Worst-shaped legacy inbox + 256 admitted accepted links and 256 blocks, plus a maximum
    # chat page, must still fit the Java transport's existing 384 KiB cap.
    host="a"*63+"."+"b"*63+"."+"c"*63+"."+"d"*61
    def peer(i):return {"id":f"{i:012x}","name":"N"*16}
    largest={
        "self":peer(0),
        "friends":[dict(peer(i),online=True,server=host) for i in range(1,257)],
        "incoming":[peer(i) for i in range(257,513)],
        "outgoing":[],
        "blocked":[peer(i) for i in range(513,769)],
        "messages":[{"id":9007199254740991-i,"from":"a"*12,"to":"b"*12,"text":"🌈"*500,"ts":9007199254740991} for i in range(100)],
        "messagesError":None,
    }
    size=len(json.dumps(largest,ensure_ascii=False,separators=(",",":")).encode("utf-8"))
    assert size<=384*1024,"new legacy-safe response could exceed client cap"
    print("PENDING_LIMITS_RESPONSE_BOUND_PASS",size,"bytes under the 384 KiB client cap",flush=True)


if __name__=="__main__":
    check_response_bound()
    f=fixture()
    with tempfile.TemporaryDirectory(prefix="cv-pending-fixture-") as td:
        python=python_run(f,Path(td)/"fixture.sqlite")
    check(f,python,"PYTHON")
    result=subprocess.run(["node",str(HERE.parent/"cloudflare"/"test_pending_limits.mjs")],
                          input=json.dumps(f),text=True,capture_output=True,timeout=45)
    if result.returncode:
        print(result.stderr,file=sys.stderr);raise SystemExit(result.returncode)
    worker=json.loads(result.stdout)
    check(f,worker,"WORKER_SQLITE_UNIT")
    assert python==worker,"Worker/Python response parity mismatch"
    print("PENDING_LIMITS_PARITY_PASS; no HTTP/network, legacy schema unchanged",flush=True)
