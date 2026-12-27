#!/usr/bin/env python3
"""Exact candidate Worker, official local Wrangler, seeded disposable legacy-shaped SQLite DO.
The seed wrapper exists only inside a temp directory, listens on loopback and is removed
before running the real v1 HTTP endpoints. No real account data, login, remote binding or deploy.
"""
import hashlib
import json
import os
from pathlib import Path
import secrets
import shutil
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request

import test_cloud
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "tests"))
from pending_limits import fixture, check


def seed_wrapper(secret):
    # Only this generated temporary entry point knows the seed action. The actual Worker
    # contains no such route. Seed hashes, not even synthetic bearer tokens, are inserted.
    return '''import realWorker, { SocialStore as Base } from "./src/index.js";
const secret = ''' + json.dumps(secret) + ''';
const fixturePath = "/__chroma_local_fixture_seed";
function isSeed(request) {
  return ["127.0.0.1","localhost"].includes(new URL(request.url).hostname) && new URL(request.url).pathname===fixturePath &&
    request.method==="POST" && request.headers.get("X-Chroma-Local-Fixture")===secret;
}
export class SocialStore extends Base {
  async fetch(request) {
    if(!isSeed(request))return super.fetch(request);
    const data=await request.json();
    this.storage.transactionSync(()=>{
      if(this.one("SELECT count(*) AS n FROM users").n!==0)throw new Error("fixture DB not empty");
      for(const u of data.users)this.exec("INSERT INTO users(id,name,token_hash) VALUES(?,?,?)",u.id,u.name,u.hash);
      for(const e of data.edges)this.exec("INSERT INTO edges(a,b,requester,accepted) VALUES(?,?,?,?)",...e);
      for(const m of data.messages)this.exec("INSERT INTO messages(a,b,sender,text,ts) VALUES(?,?,?,?,?)",...m);
    });
    return Response.json({ok:true,users:data.users.length,edges:data.edges.length,messages:data.messages.length});
  }
}
export default {
  async fetch(request,env){
    if(isSeed(request))return env.SOCIAL.get(env.SOCIAL.idFromName("chroma-social-v1")).fetch(request);
    return realWorker.fetch(request,env);
  }
};
'''


def request(root, path, data=None, headers=None, method="GET", timeout=10):
    assert root.startswith("http://127.0.0.1:")
    req=urllib.request.Request(root+path,
            None if data is None else json.dumps(data,separators=(",",":"),ensure_ascii=False).encode(),
            {"Content-Type":"application/json","Accept":"application/json",**(headers or {})},method=method)
    try:
        with urllib.request.urlopen(req,timeout=timeout) as resp:
            status,body=resp.status,resp.read()
    except urllib.error.HTTPError as exc:
        status,body=exc.code,exc.read()
    return dict(status=status,body=json.loads(body))


def main():
    f=fixture()
    users={u["id"]:u for u in f["users"]}
    seed=dict(users=[dict(id=u["id"],name=u["name"],hash=hashlib.sha256(u["token"].encode()).hexdigest()) for u in f["users"]],
              edges=f["edges"],messages=f["messages"])
    secret=secrets.token_hex(24)
    with tempfile.TemporaryDirectory(prefix="cv-worker-pending-http-") as tmp:
        tmp=Path(tmp);project=tmp/"service";project.mkdir()
        for name in ("wrangler.jsonc","package.json","package-lock.json"):
            shutil.copyfile(HERE/name,project/name)
        shutil.copytree(HERE/"src",project/"src")
        (project/"node_modules").symlink_to(HERE/"node_modules",target_is_directory=True)
        original=(project/"wrangler.jsonc").read_bytes()
        config=json.loads(original)
        config["main"]="seed-fixture.mjs"
        (project/"wrangler.jsonc").write_text(json.dumps(config),encoding="utf-8")
        (project/"seed-fixture.mjs").write_text(seed_wrapper(secret),encoding="utf-8")
        # Keep actual SQL storage across the temporary seed process and exact Worker restart.
        state=tmp/"disposable-state";state.mkdir()
        test_cloud.HERE=project
        old_env={k:os.environ.get(k) for k in ("HOME","XDG_CONFIG_HOME","WRANGLER_SEND_METRICS","CI","NO_PROXY")}
        (tmp/"home").mkdir();(tmp/"xdg").mkdir()
        os.environ.update(HOME=str(tmp/"home"),XDG_CONFIG_HOME=str(tmp/"xdg"),WRANGLER_SEND_METRICS="false",CI="true",NO_PROXY="127.0.0.1,localhost")
        try:
            with test_cloud.worker_launch(None,state/"fixture.sqlite") as local:
                seeded=request(local.root,"/__chroma_local_fixture_seed",seed,{"X-Chroma-Local-Fixture":secret},method="POST",timeout=30)
                assert seeded==dict(status=200,body=dict(ok=True,users=len(seed["users"]),edges=len(seed["edges"]),messages=len(seed["messages"]))),"local synthetic seed rejected"
            (project/"wrangler.jsonc").write_bytes(original)
            (project/"seed-fixture.mjs").unlink()
            with test_cloud.worker_launch(None,state/"fixture.sqlite") as local:
                assert request(local.root,"/__chroma_local_fixture_seed",{},{"X-Chroma-Local-Fixture":secret},method="POST")==dict(status=404,body={"error":"not_found"}),"seed route leaked into exact Worker"
                results=[]
                for op in f["ops"]:
                    suffix=op["path"]+("?" + urllib.parse.urlencode(op["q"]) if op.get("q") else "")
                    result=request(local.root,suffix,op.get("obj"),{"Authorization":"Bearer "+users[op["who"]]["token"]},method=op["verb"])
                    results.append(result)
                # First snapshot includes the complete legacy pending inbox, and later checks preserve
                # all unmodified peers and unrelated message history across the Worker restart.
                check(f,dict(legacyPreserved=True,results=results),"OFFICIAL_WRANGLER_LOCAL_HTTP")
                print("PENDING_LIMITS_LOCAL_DO_RESTART_PASS exact Worker, legacy pending retained, fixture entry point removed",flush=True)
        finally:
            for k,v in old_env.items():
                if v is None:os.environ.pop(k,None)
                else:os.environ[k]=v


if __name__=="__main__":
    main()
