import test from 'node:test';import assert from 'node:assert/strict';import http from 'node:http';import {once} from 'node:events';
import {loopbackFixture} from '../gateway.mjs';
const mod=await import('../server.mjs').catch(e=>{if(e.code==='ERR_MODULE_NOT_FOUND')return {};throw e;});
const listen=async s=>{s.listen(0,'127.0.0.1');await once(s,'listening');return 'http://127.0.0.1:'+s.address().port;};
const close=async s=>{s.closeAllConnections();await new Promise(r=>s.close(r));};
test('real HTTP adapter handles production-shaped JSON and 429 end to end, without changing the account namespace',async()=>{
 assert.equal(typeof mod.createGatewayServer,'function','HTTP adapter missing');
 const account={id:'abcdef123456',name:'Fixture',token:'F'.repeat(43)};let count=0;
 const backend=http.createServer(async(q,r)=>{count++;let received='';for await(const c of q)received+=c;assert.equal(q.headers['x-forwarded-for'],undefined);r.setHeader('content-type','application/json');if(q.url==='/v1/register'){assert.deepEqual(JSON.parse(received),{name:'Fixture'});r.writeHead(201);r.end(JSON.stringify(account));}else if(q.url==='/v1/state'&&q.headers.authorization==='Bearer '+account.token){r.end(JSON.stringify({self:{id:account.id,name:account.name}}));}else {r.writeHead(429,{'retry-after':'60'});r.end('{"error":"rate_limited"}');}});
 const home=await listen(backend),front=mod.createGatewayServer(loopbackFixture(home)),addr=await listen(front);
 try{
 const created=await fetch(addr+'/v1/register',{method:'POST',headers:{'Content-Type':'application/json','x-forwarded-for':'192.0.2.1'},body:JSON.stringify({name:'Fixture'})});assert.equal(created.status,201);const who=await created.json();assert.deepEqual(who,account);
 const headers={Authorization:'Bearer '+who.token};const state=await fetch(addr+'/v1/state',{headers});assert.equal(state.status,200);assert.deepEqual(await state.json(),{self:{id:account.id,name:account.name}});const limited=await fetch(addr+'/v1/presence',{method:'POST',headers:{...headers,'content-type':'application/json'},body:'{}'});assert.equal(limited.status,429);assert.equal(limited.headers.get('retry-after'),'60');assert.equal(count,3);
 }finally{await close(front);await close(backend);}
});
test('raw non-allowlisted paths cannot become health after URL normalization',async()=>{
 let contacts=0;const backend=http.createServer((_q,r)=>{contacts++;r.setHeader('content-type','application/json');r.end('{"ok":true,"version":1}');});
 const home=await listen(backend),front=mod.createGatewayServer(loopbackFixture(home));await listen(front);
 try{
  for(const raw of ['/v1/foo/../../healthz','/v1/%2e%2e/healthz','/v1/../healthz','/v1/%2E%2e/healthz']){
    const st=await new Promise((resolve,reject)=>{const r=http.get({host:'127.0.0.1',port:front.address().port,path:raw},out=>{out.resume();resolve(out.statusCode);});r.on('error',reject);});assert.equal(st,404,raw);
  }assert.equal(contacts,0);
 }finally{await close(front);await close(backend);}
});
