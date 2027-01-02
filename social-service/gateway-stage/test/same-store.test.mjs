import test from 'node:test';
import assert from 'node:assert/strict';
import {once} from 'node:events';
import {spawn} from 'node:child_process';
import {tmpdir} from 'node:os';
import {mkdtemp,rm,access} from 'node:fs/promises';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {loopbackFixture} from '../gateway.mjs';
import {createGatewayServer} from '../server.mjs';
// Set LOCAL_SOCIAL_SERVER to the checkout's first-party Python SQLite service.
// Never accepts a network URL; child listens exclusively on 127.0.0.1 with a new scratch DB.
const root=fileURLToPath(new URL('../../',import.meta.url));
const fallback=fileURLToPath(new URL('../../server.py',import.meta.url));
async function localServer(){
 for(const p of [process.env.LOCAL_SOCIAL_SERVER,fallback,path.join(root,'chroma-friends26-candidate/social-service/server.py'),path.join(root,'../chroma-friends26-candidate/social-service/server.py')].filter(Boolean)){
   if(!path.isAbsolute(p))continue;
   try{await access(p);return p;}catch{}
 }
 throw new Error('Set LOCAL_SOCIAL_SERVER to the absolute local path to social-service/server.py');
}
test('original SQLite: two users retain IDs, invite, chat history >16KiB and block between direct/alternate paths',async ctx=>{
 const script=await localServer(),dir=await mkdtemp(path.join(tmpdir(),'chroma-gateway-fixture-'));
 let front=null,p=null;
 try{
   p=spawn('python3',['-B',script,'--host','127.0.0.1','--port','0','--db',path.join(dir,'synthetic.sqlite3')],{stdio:['ignore','pipe','ignore']});const [line]=await once(p.stdout,'data',{signal:AbortSignal.timeout(4000)});
   const port=Number(String(line).match(/ready on port (\d+)/)?.[1]);assert.ok(port>0&&port<65536);const direct='http://127.0.0.1:'+port;
   front=createGatewayServer(loopbackFixture(direct));front.listen(0,'127.0.0.1');await once(front,'listening');const alt='http://127.0.0.1:'+front.address().port;
   async function exchange(origin,path,user,body,expected=200){const resp=await fetch(origin+path,{method:body===undefined?'GET':'POST',headers:{'Content-Type':'application/json',...(user?{Authorization:'Bearer '+user.token}:{})},body:body===undefined?undefined:JSON.stringify(body),signal:AbortSignal.timeout(3000)});assert.equal(resp.status,expected,path+' status');const bytes=await resp.arrayBuffer();return [JSON.parse(new TextDecoder().decode(bytes)),bytes.byteLength];}
   const [a]=await exchange(direct,'/v1/register',null,{name:'MoonFixture'},201);const [b]=await exchange(alt,'/v1/register',null,{name:'MapleFixture'},201);
   const state=async(o,user)=>(await exchange(o,'/v1/state',user))[0];
   assert.equal((await state(alt,a)).self.id,a.id);assert.equal((await state(direct,b)).self.id,b.id);
   await exchange(alt,'/v1/request',a,{name:b.name});assert.equal((await state(direct,b)).incoming[0].id,a.id);await exchange(direct,'/v1/accept',b,{id:a.id});
   await exchange(direct,'/v1/presence',a,{online:true,shareServer:true,server:'moon.example'});await exchange(alt,'/v1/presence',b,{online:true,shareServer:true,server:'maple.example'});
   assert.equal((await state(alt,b)).friends[0].server,'moon.example');assert.equal((await state(direct,a)).friends[0].server,'maple.example');
   const sent=[];
   for(let i=0;i<32;i++){const odd=i%2!==0;const text=i+':'+(odd?'М':'А').repeat(400);const [out]=await exchange(odd?alt:direct,'/v1/messages',odd?b:a,{id:odd?a.id:b.id,text},201);sent.push(out.message);}
   const [fromAlt,bytes]=await exchange(alt,'/v1/messages?peer='+b.id+'&after=0',a);
   const [fromDirect]=await exchange(direct,'/v1/messages?peer='+a.id+'&after=0',b);assert.deepEqual(fromAlt.messages,sent);assert.deepEqual(fromDirect.messages,sent);assert.ok(bytes>16*1024);
   await exchange(alt,'/v1/block',a,{id:b.id});assert.equal((await state(direct,b)).friends.length,0);for(const o of [alt,direct]){const [deny]=await exchange(o,'/v1/messages?peer='+a.id+'&after=0',b,undefined,403);assert.equal(deny.error,'not_friends');await exchange(o,'/v1/messages',b,{id:a.id,text:'must-not-be-sent'},403);}
   ctx.diagnostic('2 synthetic accounts; 32 unique messages; '+bytes+' bytes; direct and alternate results identical; both denied after block.');
 }finally{
  if(front){front.closeAllConnections();await new Promise(resolve=>front.close(resolve));}
  if(p&&p.exitCode===null&&p.signalCode===null){const done=once(p,'exit');p.kill('SIGTERM');await done;}
  await rm(dir,{force:true,recursive:true});
 }
});
