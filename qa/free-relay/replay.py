#!/usr/bin/env python3
"""Independent replay of all previous acceptance checks against Python OR official Wrangler workerd.
The same database and port are recreated on restart, local fixture only.
Test project: . Must point to local candidate, and supply a local pinned Wrangler (never deploy).
"""
import argparse, os, socket, subprocess, time, tempfile, urllib.request, signal, sys, pathlib
from contextlib import contextmanager
import social_acceptance as original
from social_acceptance import Client

@contextmanager
def worker(project, state, *, ttl=3, wrangler=None):
    assert wrangler is not None
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    env=dict(os.environ)
    env["WRANGLER_SEND_METRICS"]="false"
    env["CI"]="true"
    env["NO_PROXY"]="127.0.0.1,localhost"
    args=[str(wrangler),"dev","--local","--ip","127.0.0.1","--port",str(port),
          "--persist-to",str(state),"--var",f"PRESENCE_TTL:{ttl}"]
    # Logs from isolated test instance only; no production data/config.
    proc=subprocess.Popen(args,cwd=project,env=env,start_new_session=True,
        stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    try:
        root=f'http://127.0.0.1:{port}'
        limit=time.monotonic()+60
        while time.monotonic()<limit:
            assert proc.poll() is None, ('wrangler exited',proc.returncode)
            try:
                with urllib.request.urlopen(root+'/healthz',timeout=2) as res:
                    assert res.status==200
                Client(root).get('state',(401,))
                break
            except OSError:time.sleep(.2)
        else:raise AssertionError('wrangler start timeout')
        yield Client(root)
    finally:
        try:os.killpg(proc.pid,signal.SIGTERM)
        except ProcessLookupError:pass
        try:proc.wait(8)
        except subprocess.TimeoutExpired:
            os.killpg(proc.pid,signal.SIGKILL);proc.wait()

@contextmanager
def python_relay(script,state,ttl=3):
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    proc=subprocess.Popen([sys.executable,"-B",str(script),"--host","127.0.0.1","--port",str(port),"--db",str(state),"--ttl",str(ttl)],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    try:
        root=f"http://127.0.0.1:{port}"
        dl=time.monotonic()+20
        while time.monotonic()<dl:
            assert proc.poll() is None,"Python relay failed"
            try:Client(root).get('state',(401,));break
            except OSError:time.sleep(.1)
        else:raise AssertionError('Python relay startup timeout')
        yield Client(root)
    finally:
        proc.terminate()
        try:proc.wait(5)
        except subprocess.TimeoutExpired:proc.kill();proc.wait()
def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("project",type=pathlib.Path)
    ap.add_argument("--wrangler",type=pathlib.Path)
    args=ap.parse_args()
    project=args.project.resolve()
    with tempfile.TemporaryDirectory(prefix="social_worker_replay_") as tmp:
        tmp=pathlib.Path(tmp)
        if args.wrangler:
            original.launch=lambda p,d:worker(p,d,wrangler=args.wrangler.resolve())
            original.run(project,tmp/"persist")
        else:original.run(project,tmp/"test.sqlite")
if __name__=='__main__':main()
