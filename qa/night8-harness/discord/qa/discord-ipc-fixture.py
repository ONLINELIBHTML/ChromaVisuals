#!/usr/bin/env python3
"""QA-only Discord-style UNIX socket. No network socket, real account, or real service."""
import json, os, pathlib, socket, struct, sys
runtime, proof = map(pathlib.Path,sys.argv[1:])
assert runtime.is_dir() and proof.is_dir()
sockpath=runtime/"discord-ipc-0"
assert not sockpath.exists(), "refuse existing IPC"
def mark(label):
    (proof/label).touch()
def read_n(conn,n):
    chunks=[]
    while n:
        data=conn.recv(n)
        if not data: raise EOFError
        chunks.append(data); n-=len(data)
    return b"".join(chunks)
def packet(conn):
    op,n=struct.unpack("<II",read_n(conn,8))
    if n>262144: raise AssertionError("invalid fixture packet")
    return op,json.loads(read_n(conn,n).decode("utf-8"))
def send(conn, payload):
    data=json.dumps(payload,separators=(",",":")).encode("utf-8")
    conn.sendall(struct.pack("<II",1,len(data))+data)
def serve(conn, phase):
    conn.settimeout(60)
    op, req=packet(conn)
    if op!=0 or req!={"v":1,"client_id":"1000000000000000"}:
        raise AssertionError("not the synthetic app ID")
    send(conn,{"cmd":"DISPATCH","evt":"READY","data":{"user":{"username":"SyntheticDiscordQA"}}})
    while True:
        op,req=packet(conn)
        if op!=1 or req.get("cmd")!="SET_ACTIVITY": raise AssertionError("unexpected fixture command")
        args=req.get("args",{})
        if "activity" in args:
            act=args["activity"]
            # Do not log or retain raw activity. Require exact generic, nonidentifying fields.
            label="In the main menu" if phase=="menu" else "Singleplayer"
            if act!={"details":label,"type":0}: raise AssertionError("unexpected non-generic activity fields")
            if (proof/phase_clear(phase)).exists(): raise AssertionError("activity after revocation")
            mark(phase_activity(phase))
        else:
            if not (proof/phase_activity(phase)).exists(): raise AssertionError("clear before authorized activity")
            mark(phase_clear(phase))
        send(conn,{"cmd":"SET_ACTIVITY","nonce":req.get("nonce"),"data":None})
def phase_activity(phase):
    return {"initial":"activity-ok","transition-world":"transition-world-ok","menu":"menu-ok"}[phase]
def phase_clear(phase):
    return {"initial":"cleared","transition-world":"transition-world-cleared","menu":"menu-cleared"}[phase]
def current_phase():
    if (proof/"menu-expected").exists(): return "menu"
    if (proof/"transition-enabled").exists(): return "transition-world"
    return "initial"
with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as server:
    server.bind(str(sockpath));server.listen(1)
    mark("ready")
    while True:
        conn,_=server.accept()
        phase=current_phase()
        try:
            if (proof/phase_clear(phase)).exists(): raise AssertionError("reconnected after revoke")
            if phase=="menu" and not (proof/"transition-world-cleared").exists(): raise AssertionError("overlapping world connection")
            mark("connected")
            with conn: serve(conn, phase)
        except EOFError:
            if not (proof/phase_clear(phase)).exists(): mark("failed")
        except Exception:
            mark("failed")
            conn.close()
