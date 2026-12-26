#!/usr/bin/env python3
"""Independent black-box tests of /sync atomic/legacy equivalence and edge privacy.
Run with the same fixture launcher as replay.py; no production URLs.
"""
from __future__ import annotations
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from tempfile import TemporaryDirectory
from contextlib import contextmanager
import argparse,time
from social_acceptance import Client,FORBIDDEN,launch
from replay import worker

def poll(c, peer=None, after=None, **presence):
    p={'online':True,'shareServer':False,'server':None}
    p.update(presence)
    if peer is not None:p['peer']=peer.id if isinstance(peer,Client) else peer
    if after is not None:p['after']=after
    state=c.post('sync',p)
    assert set(['self','friends','incoming','outgoing','blocked','messages','messagesError'])<=set(state)
    assert isinstance(state['messages'],list)
    return state

def profile(s,c):
    return next((p for p in s['friends'] if p['id']==c.id),None)

def eq(c,s):
    legacy=c.state()
    for k in ('self','friends','incoming','outgoing','blocked'):
        assert s[k]==legacy[k],f"sync vs legacy mismatch in {k}"

def ok(group):print("CV_SYNC_QA_PASS",group,flush=True)

def exercise(start,state):
    with start(state) as bare:
        bare.post('sync',{'online':True,'shareServer':False,'server':None},(401,))
        a,b,c=(bare.register(n) for n in ('VioletQA','OakQA','AshQA'))
        assert len({x.id for x in (a,b,c)})==3
        invalid=Client(bare.root,{'token':'X'*52})
        invalid.post('sync',{'online':True,'shareServer':True,'server':'play.bad.example.org'},(401,))
        sa=poll(a,online=True,shareServer=False,server='play.violet.example.org')
        eq(a,sa);assert not sa['messages'] and sa['messagesError'] is None
        a.peer('request',b)
        sb=poll(b,a)
        assert profile(sb,a) is None and sb['messages']==[] and sb['messagesError']=='not_friends'
        assert [x['id'] for x in sb['incoming']]==[a.id] and 'server' not in sb['incoming'][0]
        assert poll(c,a)['messagesError']=='not_friends'
        b.peer('accept',a)
        sb=poll(b,online=True,shareServer=True,server='play.oak.example.org:25566');eq(b,sb)
        sa=poll(a,online=True,shareServer=True,server='play.violet.example.org:25565');eq(a,sa)
        assert profile(sa,b)['server']=='play.oak.example.org:25566'
        assert profile(sb,a)['server'] is None  # A had never opted in before this sync
        assert profile(poll(b),a)['server']=='play.violet.example.org:25565'
        ok('authenticated atomic presence/state; pending requests are not contacts; legacy state parity')
        # Explicitly hidden, invalid/local disclosed address, and unrelated callers.
        poll(a,online=True,shareServer=False,server='play.violet.example.org:25565')
        row=profile(poll(b),a);assert row['online'] is True and row['server'] is None
        badaddr={'online':True,'shareServer':True,'server':'192.168.1.60:25565'}
        a.post('sync',badaddr,(400,))
        assert profile(poll(b),a)['server'] is None
        poll(a,online=True,shareServer=True,server='play.new.example.org')
        assert profile(poll(b),a)['server']=='play.new.example.org'
        assert poll(c,a)['messagesError']=='not_friends' and not poll(c)['friends']
        badpeer=poll(a,'not-an-id')
        assert badpeer['messagesError']=='invalid_peer' and not badpeer['messages']
        badcur=poll(a,b,-1)
        assert badcur['messagesError']=='invalid_cursor' and not badcur['messages']
        # Bad chat fields are deliberately independent of presence (here the opt-out).
        assert profile(poll(b),a)['server'] is None
        ok('hide/switch address, reject private addresses, outsiders and malformed cursor, valid presence still committed')
        first=a.chat(b,"Привет 🌸")['message']
        second=b.chat(a,"Hello")['message']
        fetched=poll(a,b,0);equiv=a.read(b,0)
        assert fetched['messages']==equiv['messages']
        assert [m['id'] for m in fetched['messages']]==[first['id'],second['id']]
        assert [m['id'] for m in poll(a,b,first['id'])['messages']]==[second['id']]
        assert poll(a,b,second['id'])['messages']==[]
        assert poll(c,b,0)['messagesError']=='not_friends'
        # Corrupt cursor never returns unrelated history or treats numeric strings as a cursor.
        for bad in (-1,1.25,True,"1",10**40):
            x=poll(a,b,bad)
            assert x['messagesError']=='invalid_cursor' and not x['messages']
        ok('strict cursor and 2-way Cyrillic / emoji; combined retrieval identical to legacy')
        # In a real Worker, one object can process requests concurrently.
        # Race outcome may return pre- or post-removal snapshot; after the removal acknowledges,
        # *new* syncs cannot leak conversation or contact, independent of the earlier response.
        def lookup():
            return poll(a,b,0)
        with ThreadPoolExecutor(2) as pool:
            f=pool.submit(lookup)
            a.peer('remove',b)
            f.result()
        for who,peer in ((a,b),(b,a)):
            now=poll(who,peer,0)
            assert now['messagesError']=='not_friends' and not now['messages'] and profile(now,peer) is None
        a.chat(b,'revoked',FORBIDDEN)
        b.peer('request',a);a.peer('accept',b)
        assert poll(a,b,0)['messages']==[]
        b.chat(a,'will expire')
        with ThreadPoolExecutor(2) as pool:
            f=pool.submit(lookup)
            b.peer('block',a)
            f.result()
        assert poll(a,b)['messagesError']=='not_friends'
        assert poll(b,a)['messagesError']=='not_friends'
        a.peer('request',b,FORBIDDEN)
        ok('remove and block races revoke future accesses; no old chat after reaccept')
        b.peer('unblock',a);b.peer('request',a);a.peer('accept',b)
        assert poll(a,b)['messages']==[]
        poll(b,shareServer=True,server='lobby.oak.example.org')
        dl=time.monotonic()+10
        while time.monotonic()<dl:
            row=profile(a.state(),b)
            if not row['online']:break
            time.sleep(.2)
        assert profile(poll(a),b)==profile(a.state(),b)
        row=profile(a.state(),b);assert row['online'] is False and row.get('server') is None
        ids=[x.me for x in(a,b,c)]
        m=a.chat(b,'survives fixture restart')['message']
        ok('presence TTL driven by wall clock and no stale server')
    with start(state) as new:
        a,b,c=(Client(new.root,x) for x in ids)
        sa=poll(a,b,0);eq(a,sa)
        assert sa['self']['id']==a.id
        assert [x['text'] for x in sa['messages']]==[m['text']]
        assert poll(c,b,0)['messagesError']=='not_friends'
        ok('restart preserves friendships and history with no credential or outsider leak')

def main():
    parser=argparse.ArgumentParser();parser.add_argument("project",type=Path);parser.add_argument("--wrangler",type=Path);args=parser.parse_args()
    with TemporaryDirectory(prefix="sync-replay-") as td:
        if args.wrangler:
            starter=lambda state:worker(args.project.resolve(),state,wrangler=args.wrangler.resolve())
            state=Path(td)/"persist"
        else:
            starter=lambda state:launch(args.project.resolve(),state)
            state=Path(td)/"test.sqlite"
        exercise(starter,state)
if __name__=="__main__":main()
