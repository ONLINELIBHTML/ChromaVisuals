#!/usr/bin/env python3
"""Actual production JVM clients against local Wrangler, old or current Python.
HTTP fixture proxy transparently records endpoint hits only, never tokens/content.
Java stubs only stand in for Fabric/Minecraft accessors and menu Streamer toggle.
"""
from __future__ import annotations
from contextlib import contextmanager,suppress
from pathlib import Path
from tempfile import TemporaryDirectory
from threading import Thread,Lock
from collections import Counter
from http.server import ThreadingHTTPServer,BaseHTTPRequestHandler
import argparse,json,os,subprocess,time,urllib.parse,urllib.request,urllib.error
from social_acceptance import launch
from replay import worker

class RelayProxy(ThreadingHTTPServer):
    daemon_threads=True
    def __init__(self,target,mode):
        self.target=target;self.mode=mode;self.count=Counter();self.guard=Lock()
        super().__init__(("127.0.0.1",0),ProxyHandler)
class ProxyHandler(BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def do_POST(self):self.proxy()
    def do_GET(self):self.proxy()
    def proxy(self):
        s=self.server
        p=urllib.parse.urlsplit(self.path).path
        with s.guard:s.count[self.command,p]+=1
        body=self.rfile.read(int(self.headers.get('Content-Length','0'))) if self.command=='POST' else None
        # Failure modes exclusively on synthetic sync route, no production target.
        status=None
        if p=='/v1/sync':
            status={"legacy":(404,"not_found"),"404other":(404,"invalid_peer"),"401":(401,"unauthorized"),
                "429":(429,"rate_limited"),"500":(503,"service_offline"),"badjson":(200,None)}.get(s.mode)
        if status is not None:
            code,error=status
            raw=json.dumps({"error":error} if error else {"self":{},"friends":[]}).encode()
        else:
            headers={"Content-Type":"application/json"}
            if self.headers.get("Authorization"):headers["Authorization"]=self.headers.get("Authorization")
            q=urllib.request.Request(s.target+self.path,body,headers,method=self.command)
            try:
                with urllib.request.urlopen(q,timeout=8) as r:code=r.status;raw=r.read()
            except urllib.error.HTTPError as e:code=e.code;raw=e.read()
        self.send_response(code);self.send_header('Content-Type','application/json');self.send_header('Content-Length',str(len(raw)));self.end_headers()
        self.wfile.write(raw)
@contextmanager
def proxy(root,mode):
    p=RelayProxy(root,mode)
    t=Thread(target=p.serve_forever,daemon=True);t.start()
    try:yield p,f"http://127.0.0.1:{p.server_port}"
    finally:p.shutdown();p.server_close();t.join(4)
def app(cp,game,name,*args):
    return subprocess.Popen(["java","-Dcv.gameDir="+str(game),"-cp",str(cp),"net.developer.chromavisuals.friends."+name,*map(str,args)],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
def result(proc,timeout=180):
    try:log=proc.communicate(timeout=timeout)[0]
    finally:
        if proc.poll() is None:proc.kill();proc.wait()
    print(log,end="")
    assert proc.returncode==0,("Java failed",proc.returncode)
    return log

def dual(cp,run,root,mode):
    parent=run/mode;parent.mkdir();sync=parent/"sync";sync.mkdir()
    with proxy(root,mode) as (p,origin):
        procs={}
        try:
            for who in ("A","B"):
                gd=parent/("game"+who);gd.mkdir()
                procs[who]=app(cp,gd,"SocialJvmProbe",who,sync,origin)
            deadline=time.monotonic()+420
            for who,proc in procs.items():
                log=result(proc,max(1,deadline-time.monotonic()))
                assert "SOCIAL_DUAL_JVM_PASS_"+who in log
            n=p.count
            assert n["POST","/v1/register"]==2 and n["POST","/v1/sync"]>=2
            if mode=="legacy":
                assert n["POST","/v1/sync"]==2,("capability probe repeated",n)
                assert n["POST","/v1/presence"]>2 and n["GET","/v1/state"]>2 and n["GET","/v1/messages"]>=2
            else:
                # Two deliberate offline logout POSTs are allowed; polls must not use legacy.
                assert n["POST","/v1/presence"]<=2,("redundant per-tick presence",n)
                assert n["GET","/v1/messages"]<=2,("redundant message polls",n)
            print("CV_SYNC_DUAL_PASS",mode,dict(n),flush=True)
        finally:
            for proc in procs.values():
                if proc.poll() is None:proc.kill();proc.wait()

def negotiation(cp,run,root):
    with proxy(root,"legacy") as (p,origin):
        gd=run/"f-legacy";gd.mkdir()
        log=result(app(cp,gd,"SocialFailoverProbe",origin,"fresh"),45)
        assert p.count["POST","/v1/sync"]==1 and p.count["POST","/v1/presence"]>=1 and p.count["GET","/v1/state"]>=1
    for mode,err in (("404other","invalid_peer"),("401","unauthorized"),("429","rate_limited"),("500","service_offline"),("badjson","invalid_response")):
        with proxy(root,mode) as (p,origin):
            gd=run/("f-"+mode);gd.mkdir()
            log=result(app(cp,gd,"SocialFailoverProbe",origin,err),45)
            assert p.count["POST","/v1/sync"]>=1 and p.count["POST","/v1/presence"]==0 and p.count["GET","/v1/state"]==0 and p.count["GET","/v1/messages"]==0,("incorrect fallback",mode,p.count)
            print("CV_SYNC_NO_FALLBACK",mode,flush=True)
def main():
    a=argparse.ArgumentParser();a.add_argument("source",type=Path);a.add_argument("relay",type=Path);a.add_argument("--gson",type=Path,required=True);a.add_argument("--wrangler",type=Path)
    a.add_argument("--mode",choices=["sync","legacy","negotiation","all"],default="all")
    args=a.parse_args()
    with TemporaryDirectory(prefix="chroma-actual-clients-") as td:
        run=Path(td);classes=run/"classes";classes.mkdir()
        prod=args.source.resolve()/"src/main/java/net/developer/chromavisuals/friends"
        jar=args.gson.resolve();qa=Path(__file__).resolve().parent/"jvm"
        subprocess.run(["java","-m","jdk.compiler/com.sun.tools.javac.Main","-cp",str(jar),"-d",str(classes),
            *map(str,sorted(qa.glob("*.java"))),*map(str,[prod/(s+".java") for s in ("SocialClient","SocialHttp","SocialCredentials","SyncSchedule")])],check=True)
        cp=os.pathsep.join((str(classes),str(jar)))
        if args.wrangler:
            with worker(args.relay.resolve(),run/"persist",ttl=75,wrangler=args.wrangler.resolve()) as bare:
                if args.mode in ("all","sync"):dual(cp,run,bare.root,"sync")
                if args.mode in ("all","legacy"):dual(cp,run,bare.root,"legacy")
                if args.mode in ("all","negotiation"):negotiation(cp,run,bare.root)
        else:
            # Existing launch function hardcodes short TTL=3; use 75 to satisfy production cadence.
            from replay import python_relay
            with python_relay(args.relay.resolve(),run/"test.sqlite",ttl=75) as bare:
                if args.mode in ("all","sync"):dual(cp,run,bare.root,"sync")
                if args.mode in ("all","legacy"):dual(cp,run,bare.root,"legacy")
                if args.mode in ("all","negotiation"):negotiation(cp,run,bare.root)
if __name__=="__main__":main()
