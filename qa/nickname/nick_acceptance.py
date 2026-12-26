#!/usr/bin/env python3
"""Independent nickname protocol regression. Synthetic accounts and disposable local SQL only.
Both old and new candidate can run against the SAME durable state to test live migration.
Usage: nick_acceptance.py old_relay candidate_relay [--wrangler path]
"""
from __future__ import annotations
from contextlib import contextmanager
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
import argparse,json,socket,subprocess,urllib.request,urllib.error,sys,time
from social_acceptance import Client
from replay import worker,python_relay
BASE_KEYS={"self","friends","incoming","outgoing","blocked"}
def mark(s):print("NICK_QA_PASS",s,flush=True)
def fields_only(x):
    # Failed lookups may never contain target IDs, names, friend counts, addresses or candidate details.
    assert set(x)=={"error"},("lookup leaked metadata keys",list(x))
    return x["error"]
def named(c,value,ok=(200,)):return c.post("request",{"name":value},ok)
def rename(c,value,ok=(200,)):return c.post("account/name",{"name":value},ok)
def idrow(c,p,key="friends"):return next((v for v in c.state()[key] if v["id"]==p.id),None)
def register(b,name):return b.register(name)
def relation(c,p,key,expected=None):
    row=idrow(c,p,key)
    assert row is not None and (expected is None or row["name"]==expected),f"missing {key} relationship"
    return row
def none(c,p,key):assert idrow(c,p,key) is None,"unexpected relation"
def preserved(a,b,who,messages):
    mine=a.state()["self"];other=b.state()["self"]
    assert mine["id"]==a.id and other["id"]==b.id and other["name"]==who
    relation(a,b,"friends",who)
    relation(b,a,"friends",mine["name"])
    assert a.read(b)["messages"]==messages and b.read(a)["messages"]==messages
def lookup_state_only(c,unknown):
    st=c.state();assert set(st)==BASE_KEYS
    for k in ("friends","incoming","outgoing","blocked"):assert not any(v["id"]==unknown.id for v in st[k])
def run(old,new,persist,starter):
    # Real old schema and data, created via only public HTTP APIs; no synthetic SQL table trick.
    with starter(old,persist) as bare:
        a,b=[register(bare,n) for n in ("QACedar","QAMaple")]
        a.peer("request",b);b.peer("accept",a)
        b.presence(True,True,"qa-maple.example.org:25566")
        a.chat(b,"Legacy contact before schema upgrade 🌱")
        b.chat(a,"Legacy reply")
        before=a.read(b)["messages"]
        ids=(a.me,b.me)
        preserved(a,b,"QAMaple",before)
        mark("legacy v1 created persistent identity, contact graph, message history")
    with starter(new,persist) as bare:
        a,b=[Client(bare.root,x) for x in ids]
        preserved(a,b,"QAMaple",before)
        # Validate old token remains usable and existing relationship/DM unchanged before rename.
        assert fields_only(bare.post("request",{"name":"QAMaple"},(401,)))=="unauthorized"
        assert fields_only(bare.post("account/name",{"name":"NewName"},(401,)))=="unauthorized"
        mark("same old storage re-opened by new schema: original tokens/graph and history intact")
        c,d,e=[register(bare,n) for n in ("QACaller","QADupe","QAOther")]
        assert len({x.id for x in (a,b,c,d,e)})==5
        for route in ("lookup?name=QAMaple","search?name=QAMaple","users","request?name=QAMaple"):
            for q in (bare,c):
                allowed=(400,401,404) if q is bare else (400,404)
                assert fields_only(q.get(route,allowed)) in ("not_found","invalid_query","invalid_target","unauthorized")
        for probe in ("QAMap","QA_Maple","QAMaple1"):
            assert fields_only(named(c,probe,(404,)))=="not_found"
        lookup_state_only(c,b);lookup_state_only(e,b)
        assert fields_only(named(a,"qAcEdAr",(400,)))=="invalid_peer"
        assert fields_only(c.post("request",{"name":"QAMaple","id":b.id},(400,)))=="invalid_peer"
        assert fields_only(c.post("request",{},(400,)))=="invalid_peer"
        mark("no public/directory query; exact-only no prefix/suffix, no read/status leak; self and conflicting selectors rejected")
        # Old names should no longer match after explicit authenticated rename.
        assert rename(b,"QANewMaple")=={"ok":True}
        preserved(a,b,"QANewMaple",before)
        assert fields_only(named(c,"QAMaple",(404,)))=="not_found"
        assert named(c,"qAnEwMaPlE")=={"ok":True}
        req=relation(b,c,"incoming","QACaller")
        assert set(req)=={"id","name"},"incoming request contains presence/address"
        pending=relation(c,b,"outgoing","QANewMaple")
        assert set(pending)=={"id","name"},"outgoing request contains presence/address"
        none(c,b,"friends");none(b,c,"friends");lookup_state_only(e,b)
        c.chat(b,"not a mutual contact",(403,));c.read(b,status=(403,))
        b.peer("accept",c);relation(c,b,"friends","QANewMaple")
        c.chat(b,"Post-rename friend invitation by actual nickname")
        b.chat(c,"Separate history")
        preserved(a,b,"QANewMaple",before)
        mark("case-insensitive exact name creates only pending relation; mutual accept required; rename keeps token/id/existing DM")
        # An existing trusted ID stays trusted even if another account claims same visible name.
        assert rename(d,"qanewmaple")=={"ok":True}
        preserved(a,b,"QANewMaple",before)
        assert fields_only(named(e,"QANewMaple",(409,)))=="ambiguous_name"
        assert fields_only(named(e,"qanewmaple",(409,)))=="ambiguous_name"
        lookup_state_only(e,b);lookup_state_only(e,d)
        # Explicit old code path remains usable to resolve ambiguities out of band.
        e.peer("request",b);b.peer("accept",e)
        relation(e,b,"friends","QANewMaple");none(e,d,"friends")
        preserved(a,b,"QANewMaple",before)
        mark("duplicate/case-collision yields only ambiguity error; old ID path still explicitly addresses intended account")
        rename(d,"QABirch") # remove duplicate before testing blocked lookup
        c.peer("block",b)
        assert fields_only(named(c,"qANewMaple",(404,)))=="not_found"
        assert fields_only(named(b,"qacaller",(404,)))=="not_found"
        for u,v in ((c,b),(b,c)):
            st=u.state()
            for k in ("friends","incoming","outgoing"):assert not any(p["id"]==v.id for p in st[k])
            u.read(v,status=(403,))
        c.peer("unblock",b)
        named(b,"QACaller");c.peer("accept",b)
        assert c.read(b)["messages"]==[] and b.read(c)["messages"]==[]
        mark("exact nickname cannot bypass either direction of a block; no history leakage after re-friending")
        # Concurrent old-name invitation vs rename: either old lookup fails or the pending identity follows rename.
        f=register(bare,"QARacer")
        with ThreadPoolExecutor(2) as pool:
            q=pool.submit(named,f,"QABirch",(200,404))
            rename(d,"QAElm")
            out=q.result()
        if out.get("error") is not None:
            assert fields_only(out)=="not_found";named(f,"qaelm")
        assert relation(d,f,"incoming","QARacer")
        assert relation(f,d,"outgoing","QAElm")
        assert fields_only(named(f,"qabirch",(404,)))=="not_found"
        d.peer("accept",f);relation(f,d,"friends","QAElm")
        mark("lookup/rename race never points to wrong identity; accepted roster follows final name")
        # Per-user 12/min limit must count failed lookups as attempts, not just successful invites.
        quota=register(bare,"QAQuota")
        for i in range(12):
            assert fields_only(named(quota,"QANoSuch"+str(i),(404,)))=="not_found"
        assert fields_only(named(quota,"QANoSuch12",(429,)))=="rate_limited"
        assert fields_only(named(quota,"QAElm",(429,)))=="rate_limited"
        fresh=register(bare,"QAFree")
        assert named(fresh,"qaelm")=={"ok":True}
        # Strip exotic chars/non-ASCII case folding, no control chars that could enter a game UI.
        for i,bad in enumerate(("QANick\n","QANick\r","QANick "," QANick","QANické","QANick\u2028","QANick\u212a","", "a"*17,3,False)):
            subject=(a,b,e)[i%3]
            err=fields_only(rename(subject,bad,(400,)))
            assert err in ("invalid_name","invalid_peer")
        preserved(a,b,"QANewMaple",before)
        mark("negative nickname probes are capped; separate member unaffected; invalid rename cannot mutate current identity")
        all_accounts=[a.me,b.me,c.me,d.me,e.me,f.me,quota.me,fresh.me]
    with starter(new,persist) as bare:
        a,b,c,d,e,f,quota,fresh=[Client(bare.root,x) for x in all_accounts]
        preserved(a,b,"QANewMaple",before)
        relation(f,d,"friends","QAElm")
        relation(e,b,"friends","QANewMaple")
        relation(fresh,d,"outgoing","QAElm")
        assert fields_only(named(quota,"QABirch",(404,429))) in ("not_found","rate_limited")
        mark("restart of new schema preserves renamed identity, legacy relation, accepted contacts and pending requests")
        # All databases are disposable, still exercise account deletion revokes names and tokens.
        for p in (a,b,c,d,e,f,quota,fresh):
            p.post("account/delete",{"confirm":"DELETE"})
            p.get("state",(401,))
        mark("synthetic account deletion leaves credentials invalid")
def main():
    ap=argparse.ArgumentParser();ap.add_argument("old",type=Path);ap.add_argument("new",type=Path);ap.add_argument("--wrangler",type=Path);args=ap.parse_args()
    with TemporaryDirectory(prefix="nickname-schema-migration-") as t:
        if args.wrangler:
            starter=lambda project,persist:worker(project.resolve(),persist,ttl=75,wrangler=args.wrangler.resolve())
            persist=Path(t)/"worker-storage"
        else:
            starter=lambda project,persist:python_relay(project.resolve(),persist,ttl=75)
            persist=Path(t)/"relay.sqlite"
        run(args.old,args.new,persist,starter)
if __name__=="__main__":main()
