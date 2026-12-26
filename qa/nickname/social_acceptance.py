#!/usr/bin/env python3
"""Black-box acceptance; uses only public service API and freshly created synthetic profiles.
No Minecraft credentials, commercial authentication tokens, or live deployment.
Run: python3 qa/social_acceptance.py social-service/server.py
"""
from __future__ import annotations
import json, os, socket, subprocess, sys, tempfile, time
import urllib.error, urllib.parse, urllib.request
from contextlib import contextmanager
from pathlib import Path

class Client:
    def __init__(self, root, identity=None):
        self.root = root
        self.me = identity or {}
    def request(self, method, path, data=None, status=(200,)):
        raw = None if data is None else json.dumps(data,ensure_ascii=False).encode('utf-8')
        headers={'Content-Type':'application/json','Accept':'application/json'}
        if 'token' in self.me:
            headers['Authorization']='Bearer '+self.me['token']
        req=urllib.request.Request(self.root+'/v1/'+path,raw,headers,method=method)
        try:
            with urllib.request.urlopen(req,timeout=3) as response:
                code=response.status; body=response.read()
        except urllib.error.HTTPError as exc:
            code=exc.code;body=exc.read()
        assert code in status, (method,path,code,'expected',status)
        obj=json.loads(body or b'{}')
        # No registration tokens may become visible in another endpoint.
        if path!='register': assert 'token' not in json.dumps(obj,ensure_ascii=False).lower().split('"')[1::2] or code>=400, path
        return obj
    def post(self,path,body,status=(200,)):return self.request('POST',path,body,status)
    def get(self,path,status=(200,)):return self.request('GET',path,None,status)
    def state(self):return self.get('state')
    def register(self,name):
        identity=self.post('register',{'name':name},(201,))
        assert len(identity['id'])==12 and identity['token'] and identity['name']==name
        return Client(self.root,identity)
    def peer(self,action,who,status=(200,)):return self.post(action,{'id':who.id},status)
    @property
    def id(self):return self.me['id']
    def presence(self,online,share,server):self.post('presence',{'online':online,'shareServer':share,'server':server})
    def chat(self,who,text,status=(201,)):return self.post('messages',{'id':who.id,'text':text},status)
    def read(self,who,after=0,status=(200,)):
        q=urllib.parse.urlencode({'peer':who.id,'after':after})
        return self.get('messages?'+q,status)
    def assert_friend(self,who,online,server):
        row=self.state()['friends']; row=next(x for x in row if x['id']==who.id)
        assert row['online'] is online and row.get('server')==server, (row['online'],row.get('server'),online,server)
    def assert_absent(self,who):
        assert all(x['id']!=who.id for x in self.state()['friends'])

FORBIDDEN=(400,401,403,404,409)
def mark(s): print('CV_SOCIAL_ACCEPTANCE_PASS '+s,flush=True)
@contextmanager
def launch(script,db):
    with socket.socket() as probe: probe.bind(('127.0.0.1',0)); port=probe.getsockname()[1]
    # Bootstrap log belongs only to this synthetic test. Never capture or print request credentials.
    proc=subprocess.Popen([sys.executable,str(script),'--host','127.0.0.1','--port',str(port),'--db',str(db),'--ttl','3'],
                          stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    try:
        root=f'http://127.0.0.1:{port}'
        until=time.monotonic()+12
        while True:
            assert proc.poll() is None, ('service exited',proc.returncode)
            try: Client(root).get('state',(401,)); break
            except urllib.error.URLError:
                if time.monotonic()>=until:raise AssertionError('startup timeout')
                time.sleep(.05)
        yield Client(root)
    finally:
        proc.terminate()
        try:proc.wait(4)
        except subprocess.TimeoutExpired:proc.kill();proc.wait()

def run(script,db):
    with launch(script,db) as bare:
        a,b,c=[bare.register(x) for x in ('CedarTest','MapleTest','LarchTest')]
        assert len({x.id for x in (a,b,c)})==3
        for client in (a,b,c):
            state=client.state();assert state['self']['id']==client.id
            assert all(state[k]==[] for k in ('friends','incoming','outgoing'))
        mark('three independent opt-in profiles; unauthenticated state unavailable')
        a.presence(True,True,'play.cedar.example:25565')
        b.presence(True,True,'play.maple.example:25566')
        a.peer('request',b)
        assert [v['id'] for v in a.state()['outgoing']]==[b.id]
        incoming=b.state()['incoming'];assert [v['id'] for v in incoming]==[a.id]
        assert not any('server' in v or 'online' in v for v in incoming)
        a.assert_absent(b);b.assert_absent(a);c.assert_absent(a)
        a.chat(b,'pending',FORBIDDEN);a.read(b,status=FORBIDDEN)
        mark('pending request is not friendship or private chat')
        b.peer('accept',a)
        a.presence(True,True,'play.cedar.example:25565');b.presence(True,True,'play.maple.example:25566')
        a.assert_friend(b,True,'play.maple.example:25566');b.assert_friend(a,True,'play.cedar.example:25565')
        assert not a.state()['outgoing'] and not b.state()['incoming']
        c.assert_absent(a);c.assert_absent(b);c.read(a,status=FORBIDDEN)
        b.presence(True,False,None);a.assert_friend(b,True,None)
        b.presence(True,True,'play.spruce.example:25567');a.assert_friend(b,True,'play.spruce.example:25567')
        b.presence(False,False,None);a.assert_friend(b,False,None)
        mark('accepted friends only; independent servers, hidden server, switch and explicit disconnect')
        first='Привет с другого сервера 🌙';other='Вижу тебя!'
        msg=a.chat(b,first)['message'];assert msg['from']==a.id and msg['to']==b.id and msg['text']==first
        assert [m['text'] for m in b.read(a)['messages']]==[first]
        second=b.chat(a,other)['message']
        assert second['id']>msg['id'] and second['text']==other
        assert [m['text'] for m in a.read(b,after=msg['id'])['messages']]==[other]
        assert b.read(a,after=second['id'])['messages']==[]
        c.chat(a,'hello',FORBIDDEN);c.chat(b,'hello',FORBIDDEN)
        mark('bidirectional Cyrillic and emoji DM, unread cursor, outsider excluded')
        b.presence(True,True,'play.maple.example:25566');a.assert_friend(b,True,'play.maple.example:25566')
        until=time.monotonic()+10
        while time.monotonic()<until:
            row=next(x for x in a.state()['friends'] if x['id']==b.id)
            if not row['online']:break
            time.sleep(.3)
        a.assert_friend(b,False,None)
        mark('silent disconnect expires presence and server')
        a.peer('remove',b);a.assert_absent(b);b.assert_absent(a)
        a.read(b,status=FORBIDDEN);b.chat(a,'removed',FORBIDDEN)
        b.peer('request',a);a.peer('accept',b)
        assert a.read(b)['messages']==[] and b.read(a)['messages']==[], 're-friending leaked removed history'
        a.chat(b,'temporary')
        a.peer('block',b);a.assert_absent(b);b.assert_absent(a)
        b.peer('request',a,status=FORBIDDEN);b.read(a,status=FORBIDDEN)
        b.chat(a,'blocked',FORBIDDEN)
        mark('remove/block revoke reads, sends and presence; blocked request unavailable')
        identities=[x.me for x in (a,b,c)]
    with launch(script,db) as new:
        a,b,c=(Client(new.root,x) for x in identities)
        assert a.state()['self']['id']==a.id
        a.assert_absent(b);b.peer('request',a,status=FORBIDDEN)
        a.peer('unblock',b);b.peer('request',a);a.peer('accept',b)
        b.presence(True,False,None);a.assert_friend(b,True,None)
        assert a.read(b)['messages']==[] and b.read(a)['messages']==[], 'blocking did not purge history'
        mark('restart retains identity, revocation and mutual opt-in')

if __name__=='__main__':
    script=Path(sys.argv[1]).resolve()
    with tempfile.TemporaryDirectory(prefix='cv-social-qa-') as temp:run(script,Path(temp)/'acceptance.sqlite3')
