// Web Fetch API, Node 22.11+. No dependencies, storage, observability or dynamic upstream.
const ORIGIN = 'https://chroma-social.zeevbac2.workers.dev';
const POST = new Set(['/v1/register','/v1/presence','/v1/sync','/v1/request','/v1/accept','/v1/remove','/v1/block','/v1/unblock','/v1/messages','/v1/account/delete','/v1/account/name']);
const GET = new Set(['/healthz','/v1/state','/v1/messages']);
const HEADERS = { 'Content-Type':'application/json; charset=utf-8', 'Cache-Control':'no-store','X-Content-Type-Options':'nosniff' };
const MAX_REQ=8192, MAX_RESP=384*1024, MAX_IN_FLIGHT=32;
class Rejection extends Error {constructor(status,code){super(code);this.status=status;}}
const reject=(s,c)=>{throw new Rejection(s,c)};
const error=(s,c,extra={})=>new Response(JSON.stringify({error:c}),{status:s,headers:{...HEADERS,...extra}});

export const exactRoute=(method,path)=>(method==='GET'&&GET.has(path))||(method==='POST'&&POST.has(path));
function route(request){
  const url=new URL(request.url), p=url.pathname, m=request.method;
  if (!exactRoute(m,p))reject(404,'gateway_route_unavailable');
  if(p.length+url.search.length>512)reject(400,'invalid_target');
  if(m==='GET'&&p==='/v1/messages'){
    const q=url.searchParams;let peer=q.get('peer'), after=q.get('after');
    if(q.size>2||q.getAll('peer').length!==1||q.getAll('after').length>1||[...q.keys()].some(k=>!['peer','after'].includes(k))||!/^[0-9a-f]{12}$/.test(peer??'')||
      (after!==null&&(!/^\d{1,16}$/.test(after)||!Number.isSafeInteger(Number(after)))))reject(400,'invalid_query');
    return p+'?peer='+peer+(after===null?'':'&after='+after);
  }
  if(url.search)reject(400,'invalid_query');
  return p; // a literal allowlisted path, never a caller-supplied host.
}
function retryHeader(h) {
  if(!h)return {};
  if(/^\d{1,9}$/.test(h))return {'Retry-After':h};
  const t=Date.parse(h);if(!Number.isNaN(t)&&new Date(t).toUTCString()===h)return {'Retry-After':h};
  return {};
}
function discard(stream){if(stream)stream.cancel().catch(()=>{});}
async function readLimited(stream,max,length,signal,request) {
  const invalid=()=>reject(request?413:502,request?'invalid_size':'gateway_unavailable');
  if(length!==null&&(!/^\d{1,9}$/.test(length)||+length<1||+length>max)){discard(stream);invalid();}
  if(!stream)reject(request?400:502,request?'invalid_body':'gateway_unavailable');
  const buffer=new Uint8Array(max);let used=0;
  const reader=stream.getReader();
  const stop=()=>{reader.cancel().catch(()=>{});};
  signal.addEventListener('abort',stop,{once:true});
  try{
    for(;;){signal.throwIfAborted();const {value,done}=await reader.read();signal.throwIfAborted();if(done)break;
      if(value.length>max-used){stop();invalid();}
      buffer.set(value,used);used+=value.length;
    }
    if(used===0||(length!==null&&+length!==used))reject(request?400:502,request?'invalid_body':'gateway_unavailable');
    return buffer.subarray(0,used);
  }finally{signal.removeEventListener('abort',stop);reader.releaseLock();}
}
function object(bytes,request){
  try{const obj=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes));if(obj!==null&&typeof obj==='object'&&!Array.isArray(obj))return obj;}catch{}
  reject(request?400:502,request?'invalid_json':'gateway_unavailable');
}
const isJson=h=>h?.split(';',1)[0].trim().toLowerCase()==='application/json';
function build(origin,timeoutMs){
  let active=0;
  return async function handle(request){
    if(active>=MAX_IN_FLIGHT)return error(503,'gateway_busy',{'Retry-After':'2'});
    active++;
    const deadline=AbortSignal.timeout(timeoutMs),signal=AbortSignal.any([deadline,request.signal]);
    let extra={};
    try{
      const path=route(request),m=request.method;
      const h={'Accept':'application/json','Accept-Encoding':'identity'};
      if(path!=='/healthz'&&path!=='/v1/register'){
        const token=request.headers.get('Authorization');
        // Missing/invalid LOCAL credentials are not evidence the canonical account was revoked.
        if(!/^Bearer [a-zA-Z0-9_-]{43}$/.test(token??''))reject(400,'invalid_authorization');
        h.Authorization=token;
      }
      let body;
      if(m==='POST'){
        if(!isJson(request.headers.get('content-type'))||request.headers.has('content-encoding'))reject(415,'json_required');
        body=await readLimited(request.body,MAX_REQ,request.headers.get('content-length'),signal,true);
        object(body,true);
        h['Content-Type']='application/json';
      }
      const upstream=await fetch(origin+path,{method:m,headers:h,body,redirect:'manual',cache:'no-store',credentials:'omit',signal});
      const st=upstream.status;extra=retryHeader(upstream.headers.get('retry-after'));
      if(st===429){discard(upstream.body);return error(429,'rate_limited',extra);}
      if(st<200||(st>=300&&st<400)||!isJson(upstream.headers.get('content-type'))){discard(upstream.body);return error(502,'gateway_unavailable',extra);}
      // Fetch decodes compression; the limit always applies to decoded bytes.
      const count=upstream.headers.has('content-encoding')?null:upstream.headers.get('content-length');
      const bytes=await readLimited(upstream.body,MAX_RESP,count,signal,false),obj=object(bytes,false);
      if(st>=400){
        if(typeof obj.error!=='string'||!/^[a-z_]{1,40}$/.test(obj.error)||(st===401&&obj.error!=='unauthorized'))return error(502,'gateway_unavailable',extra);
        return error(st,obj.error,extra); // never reflect raw error payload or upstream headers
      }
      if(path==='/healthz'&&(st!==200||obj.ok!==true||obj.version!==1||Object.keys(obj).length!==2))
        return error(502,'gateway_unavailable',extra);
      return new Response(bytes,{status:st,headers:{...HEADERS}});
    }catch(e){
      if(deadline.aborted)return error(504,'gateway_timeout',extra);
      if(e instanceof Rejection)return error(e.status,e.message,extra);
      return error(502,'gateway_unavailable',extra);
    }finally{active--;}
  };
}
export const gateway=build(ORIGIN,5500);
// No deployment env/query/header can override the fixed upstream. This entry exists only for tests.
export function loopbackFixture(origin,{timeoutMs=5500}={}){
  if(!/^http:\/\/127\.0\.0\.1:[1-9]\d{0,4}$/.test(origin)||new URL(origin).origin!==origin||!Number.isInteger(timeoutMs)||timeoutMs<10||timeoutMs>5500)throw new TypeError('local fixture required');
  return build(origin,timeoutMs);
}
