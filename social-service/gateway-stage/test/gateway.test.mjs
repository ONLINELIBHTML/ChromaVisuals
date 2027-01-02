import test from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import {once} from 'node:events';
const mod=await import('../gateway.mjs').catch(e=>{if(e.code==='ERR_MODULE_NOT_FOUND')return {};throw e;});
const tok='Bearer '+'S'.repeat(43); // synthetic, never valid on a live service
const methods={GET:['/healthz','/v1/state','/v1/messages?peer=abcdef123456&after=6'],POST:['/v1/register','/v1/presence','/v1/sync','/v1/request','/v1/accept','/v1/remove','/v1/block','/v1/unblock','/v1/messages','/v1/account/delete','/v1/account/name']};
async function fixture(handler,fn,opts={}) {
  assert.equal(typeof mod.loopbackFixture,'function','staging gateway is missing');
  const s=http.createServer(handler);s.listen(0,'127.0.0.1');await once(s,'listening');
  try{return await fn(mod.loopbackFixture('http://127.0.0.1:'+s.address().port,opts))}finally{s.closeAllConnections();await new Promise(r=>s.close(r));}
}
function req(path='/healthz', method='GET',headers={},body) {
  return new Request('https://stage.invalid'+path,{method,headers:{authorization:tok,accept:'*/*',cookie:'do-not-forward=1','x-forwarded-for':'192.0.2.10','cf-connecting-ip':'192.0.2.11','x-arbitrary-header':'omit','content-type':'application/json',...headers},body});
}
const json=(res,status,o,headers={})=>{res.writeHead(status,{'content-type':'application/json','set-cookie':'omit','x-debug':'omit','cache-control':'public',...headers});res.end(JSON.stringify(o));};
test('exact routes visit ONLY the fixed synthetic upstream, bodies retained, private headers stripped',async()=>{
  const seen=[];
  await fixture(async(q,r)=>{let body='';for await(const c of q)body+=c;seen.push([q.method,q.url,q.headers,body]);json(r,q.url==='/v1/register'?201:200,q.url==='/healthz'?{ok:true,version:1}:{ok:true});},async handle=>{
    for(const [method,paths] of Object.entries(methods))for(const path of paths){
      const resp=await handle(req(path,method,{},method==='POST'?'{"name":"Ada_Test"}':undefined));
      assert.equal(resp.status,path==='/v1/register'?201:200);assert.deepEqual(await resp.json(),path==='/healthz'?{ok:true,version:1}:{ok:true});assert.equal(resp.headers.get('cache-control'),'no-store');assert.equal(resp.headers.get('set-cookie'),null);assert.equal(resp.headers.get('x-debug'),null);
      const [m,p,h,b]=seen.at(-1);assert.equal(m,method);assert.equal(p,path);assert.equal(b,method==='POST'?'{"name":"Ada_Test"}':'');assert.equal(h.authorization,['/healthz','/v1/register'].includes(path)?undefined:tok);for(const k of ['cookie','cf-connecting-ip','x-forwarded-for','x-arbitrary-header'])assert.equal(h[k],undefined);
    }assert.equal(seen.length,14);
  });
});
test('unknown routes, invalid query/token/content type/body rejected before any upstream I/O',async()=>{
  let sent=0;await fixture((q,r)=>{sent++;json(r,200,{ok:true})},async handle=>{
    for(const [r,st] of [[req('/elsewhere'),404],[req('/healthz','POST',{},'{}'),404],[req('/v1/state?foo=123'),400],[req('/v1/messages?peer=abcdef123456&peer=abcdef123456'),400],[req('/v1/messages?peer=no'),400],[req('/v1/messages?peer=abcdef123456&after=9999999999999999'),400],[req('/v1/state','GET',{authorization:'bad'}),400],[req('/v1/sync','POST',{'content-type':'text/plain'},'{}'),415],[req('/v1/register','POST',{},'{}'+' '.repeat(8192)),413],[req('/v1/register','POST',{},'[]'),400],[req('/v1/register','POST',{},'{}!'),400]]){const out=await handle(r);assert.equal(out.status,st,'status '+r.url);}
  });assert.equal(sent,0);
});
test('authoritative JSON app failures and shared 429 preserve status; HTML outages do not reject account',async()=>{
  await fixture((q,r)=>{const mode=q.url.split('/').pop();if(mode==='state')return json(r,401,{error:'unauthorized'});if(mode==='block')return json(r,403,{error:'not_friends'});if(mode==='register'){r.writeHead(429,{'retry-after':'120','content-type':'text/html'});return r.end('<html>');}if(mode==='accept')return json(r,409,{error:'no_request'});r.writeHead(401,{'content-type':'text/html'});r.end('<html>')},async handle=>{
    for(const [p,m,status,code] of [['/v1/state','GET',401,'unauthorized'],['/v1/block','POST',403,'not_friends'],['/v1/register','POST',429,'rate_limited'],['/v1/accept','POST',409,'no_request'],['/v1/remove','POST',502,'gateway_unavailable']]){
      const r=await handle(req(p,m,{},m==='POST'?'{}':undefined));assert.equal(r.status,status);assert.deepEqual(await r.json(),{error:code});if(status===429)assert.equal(r.headers.get('retry-after'),'120');
    }
  });
});
test('only valid upstream 401 is an identity rejection',async()=>{
  await fixture((q,r)=>json(r,401,{message:'site login required'}),async h=>assert.equal((await h(req('/v1/state'))).status,502));
});
test('bounded replies, no private redirect or response contents reflected in errors',async()=>{
 let requests=0,redirects=0;
 await fixture((q,r)=>{requests++;if(q.url==='/v1/request'){r.writeHead(307,{location:'/v1/accept'});return r.end();}if(q.url==='/v1/accept')redirects++;if(q.url==='/v1/state'){r.writeHead(200,{'content-type':'application/json'});r.write('{"x":"');r.end('a'.repeat(384*1024)+'"}');return;}r.writeHead(200,{'content-type':'application/json'});r.end('malformed private');},async h=>{
 for(const [p,m] of [['/v1/request','POST'],['/v1/state','GET'],['/healthz','GET']]){const out=await h(req(p,m,{},m==='POST'?'{}':undefined));assert.equal(out.status,502);assert.equal(out.headers.get('location'),null);assert.deepEqual(await out.json(),{error:'gateway_unavailable'});}
 });assert.equal(requests,3);assert.equal(redirects,0);
});
test('lost mutation response is not replayed; bounded wait even with a stalled upstream body',async()=>{
 let mutations=0;
 await fixture(async(q,r)=>{if(q.url==='/v1/messages'&&q.method==='POST'){mutations++;r.socket.destroy();return;}r.writeHead(200,{'content-type':'application/json'});r.write('{');},async h=>{
   assert.equal((await h(req('/v1/messages','POST',{},'{"id":"abcdef123456","text":"fixture"}'))).status,502);
   const start=Date.now();assert.equal((await h(req())).status,504);assert.ok(Date.now()-start<1200);
 },{timeoutMs:200});assert.equal(mutations,1);
});
test('fixture overrides cannot designate a non-loopback or decorated address',()=>{
  assert.equal(typeof mod.loopbackFixture,'function','staging gateway is missing');for(const s of ['https://example.org','http://example.org','http://127.0.0.1:1/path','http://user@127.0.0.1:10','http://127.0.0.1:10?x','http://127.0.0.1','http://127.1:4000'])assert.throws(()=>mod.loopbackFixture(s));
});
test('a gateway route miss never pretends the canonical service lacks sync; an HTML HTTP 404 is not a legacy signal',async()=>{
 await fixture((q,r)=>{r.writeHead(404,{'content-type':'text/html'});r.end('not found')},async h=>{
 const wrong=await h(req('/wrong'));assert.equal(wrong.status,404);assert.notEqual((await wrong.json()).error,'not_found');
 const wrongFront=await h(req('/v1/sync','POST',{},'{}'));assert.equal(wrongFront.status,502);assert.notEqual((await wrongFront.json()).error,'not_found');
 });
});
test('health requires exact upstream Chroma v1 success, not a generic JSON 200',async()=>{
 let which=0;
 const cases=[[200,{ok:true}],[200,{ok:false,version:1}],[200,{ok:true,version:'1'}],[200,{ok:true,version:1,provider:'host'}],[201,{ok:true,version:1}],[200,{ok:true,version:1}]];
 await fixture((_q,r)=>{const [st,obj]=cases[which++];json(r,st,obj);},async h=>{
   for(let i=0;i<cases.length;i++){const r=await h(req());assert.equal(r.status,i===cases.length-1?200:502);}
 });
});
test('valid Retry-After survives HTML 503 and malformed 503 JSON mapped to 502',async()=>{
 let n=0;await fixture((_q,r)=>{const mime=n++===0?'text/html':'application/json';r.writeHead(503,{'content-type':mime,'retry-after':'95'});r.end('temporarily unavailable');},async h=>{
   for(let i=0;i<2;i++){const r=await h(req());assert.equal(r.status,502);assert.equal(r.headers.get('retry-after'),'95');}
 });
});
