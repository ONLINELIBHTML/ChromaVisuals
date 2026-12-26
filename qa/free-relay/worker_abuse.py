#!/usr/bin/env python3
"""Check pilot's explicit abuse limits over localhost; no external infrastructure.
No brute force or high volume: ≤30 test sends, 21 test registrations, 3 invalid requests.
"""
from tempfile import TemporaryDirectory
from pathlib import Path
import sys,urllib.request,urllib.error,json
from replay import worker
from social_acceptance import Client

def raw(c,route,body,status):
    headers={"Content-Type":"application/json","Authorization":"Bearer "+c.me["token"]}
    r=urllib.request.Request(c.root+"/v1/"+route,body,headers,method="POST")
    try:
        with urllib.request.urlopen(r,timeout=3) as x:code=x.status;hs=x.headers;out=x.read()
    except urllib.error.HTTPError as e:code=e.code;hs=e.headers;out=e.read()
    assert code==status,(route,code,status)
    assert hs.get("Cache-Control")=="no-store"
    if code==429:assert int(hs.get("Retry-After","0"))>=1
    return json.loads(out)

def main(project,cli):
    with TemporaryDirectory(prefix="chroma-worker-safe-limits-") as d:
        with worker(Path(project).resolve(),Path(d)/"persist",ttl=75,wrangler=Path(cli).resolve()) as bare:
            a,b=bare.register('RatePeerA'),bare.register('RatePeerB')
            a.peer('request',b);b.peer('accept',a)
            for n in range(30):a.chat(b,'test quota '+str(n))
            assert raw(a,'messages',json.dumps({"id":b.id,"text":"quota cap"}).encode(),429)['error']=='rate_limited'
            assert len(b.read(a)['messages'])==30
            b.chat(a,'Independent participant still allowed')
            assert len(a.read(b)['messages'])==31
            print('CV_WORKER_BOUNDARY_PASS per-sender DM quota; no denied message stored; peer still allowed')
            assert raw(a,'sync',b'{"x":"'+b'z'*8192+b'"}',413)['error']=='invalid_size'
            assert raw(a,'sync',b'{"online":',400)['error']=='invalid_json'
            assert raw(a,'sync',b'{"online":true,"shareServer":"yes"}',400)['error']=='invalid_presence'
            print('CV_WORKER_BOUNDARY_PASS oversized, malformed and wrong-type requests fail closed')
            for i in range(18):bare.register('RateNew'+str(i))
            assert bare.post('register',{'name':'OverLimit'},(429,))['error']=='rate_limited'
            print('CV_WORKER_BOUNDARY_PASS bounded registrations from one test origin')
if __name__=='__main__':main(*sys.argv[1:])
