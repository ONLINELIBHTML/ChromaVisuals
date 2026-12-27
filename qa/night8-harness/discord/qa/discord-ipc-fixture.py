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
    sent=False
    cleared=False
    try:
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
                # Exact allowed fields only; never print or retain raw activity.
                label="In the main menu" if phase=="menu" else "Singleplayer"
                if act!={"details":label,"type":0}:
                    detail=act.get("details") if isinstance(act,dict) else None
                    kind=detail if detail in ("In the main menu","Singleplayer","Multiplayer") else "other-or-missing"
                    print("IPC_PAYLOAD_MISMATCH",phase,"kind="+str(kind),"field-count="+str(len(act) if isinstance(act,dict) else -1),flush=True)
                    raise AssertionError("unexpected non-generic activity fields")
                if cleared or (proof/phase_clear(phase)).exists(): raise AssertionError("activity after revocation")
                sent=True
                mark(phase_activity(phase))
                print("IPC_PROOF",phase,"minimal-activity",flush=True)
            else:
                cleared=True
                if sent:
                    mark(phase_clear(phase))
                    print("IPC_PROOF",phase,"clear-received",flush=True)
                else:
                    # A handshake revoked before any activity may clear nothing. This is safe,
                    # but does not satisfy any of the required phase activity/clear markers.
                    mark(phase+"-empty-clear")
                    print("IPC_PROOF",phase,"cancelled-before-activity",flush=True)
            send(conn,{"cmd":"SET_ACTIVITY","nonce":req.get("nonce"),"data":None})
    except (EOFError, ConnectionResetError, BrokenPipeError) as error:
        if sent and not cleared: raise AssertionError("transport closed before required clear") from error
        print("IPC_PROOF",phase,"transport-closed",type(error).__name__,flush=True)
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
            mark(phase+"-connected")
            print("IPC_PROOF",phase,"connected",flush=True)
            with conn: serve(conn, phase)
        except AssertionError as error:
            print("IPC_FAILURE",phase,str(error),flush=True)
            mark("failed")
            conn.close()
        except Exception as error:
            # Print only type; error text can contain message content or local paths.
            print("IPC_FAILURE",phase,type(error).__name__,flush=True)
            mark("failed")
            conn.close()
