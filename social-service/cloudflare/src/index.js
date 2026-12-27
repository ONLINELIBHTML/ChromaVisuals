import { DurableObject } from "cloudflare:workers";

/** Single-owner, opt-in Chroma Social pilot. One SQLite store, no external calls or telemetry. */
const MAX_BODY = 8192;
const MAX_LINKS = 256;
const MAX_INCOMING_PENDING = 64;
const MAX_MESSAGES = 200;
const MAX_AGE = 30 * 86400;
const GLOBAL_MESSAGE_LIMIT = 20_000;
const ONLINE_TTL = 75;
const RESPONSE_HEADERS = {
  "Content-Type": "application/json; charset=utf-8",
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};
const ID = /^[0-9a-f]{12}$/;
const BEARER = /^Bearer ([A-Za-z0-9_-]{43})$/;
const POST = new Set(["/v1/register", "/v1/presence", "/v1/sync", "/v1/request",
  "/v1/accept", "/v1/remove", "/v1/block", "/v1/unblock", "/v1/messages", "/v1/account/delete", "/v1/account/name"]);
const GET = new Set(["/healthz", "/v1/state", "/v1/messages"]);
const DDL = `
CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, token_hash TEXT NOT NULL UNIQUE,
  seen INTEGER NOT NULL DEFAULT 0, server TEXT
);
CREATE INDEX IF NOT EXISTS users_by_seen ON users(seen);
CREATE INDEX IF NOT EXISTS users_by_name_ci ON users(name COLLATE NOCASE);
CREATE TABLE IF NOT EXISTS edges (
  a TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  b TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  requester TEXT NOT NULL, accepted INTEGER NOT NULL CHECK(accepted IN (0,1)),
  PRIMARY KEY(a,b), CHECK(a<b), CHECK(requester=a OR requester=b)
);
CREATE INDEX IF NOT EXISTS edges_by_b ON edges(b);
CREATE TABLE IF NOT EXISTS blocks (
  owner TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  peer TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  PRIMARY KEY(owner,peer)
);
CREATE INDEX IF NOT EXISTS blocks_by_peer ON blocks(peer);
CREATE TABLE IF NOT EXISTS messages (
  id INTEGER PRIMARY KEY AUTOINCREMENT, a TEXT NOT NULL, b TEXT NOT NULL,
  sender TEXT NOT NULL, text TEXT NOT NULL, ts INTEGER NOT NULL,
  FOREIGN KEY(a,b) REFERENCES edges(a,b) ON DELETE CASCADE,
  CHECK(sender=a OR sender=b)
);
CREATE INDEX IF NOT EXISTS messages_by_pair ON messages(a,b,id);
CREATE INDEX IF NOT EXISTS messages_by_time ON messages(ts);
`;

class ApiError extends Error {
  constructor(status, code) { super(code); this.status = status; this.code = code; }
}
const fail = (status, code) => { throw new ApiError(status, code); };
const unix = () => Math.floor(Date.now() / 1000);
const response = (status, obj) => Response.json(obj, {
  status, headers: status === 429 ? { ...RESPONSE_HEADERS, "Retry-After": "60" } : RESPONSE_HEADERS,
});
function exception(e) {
  if (e instanceof ApiError) return response(e.status, { error:e.code });
  // Internal SQL/errors must not render request data, SQL params or headers into logs.
  return response(503,{error:"store_unavailable"});
}
const enc = new TextEncoder();
const rand = n => crypto.getRandomValues(new Uint8Array(n));
const hex = arr => Array.from(arr, x=>x.toString(16).padStart(2,"0")).join("");
const newToken = () => btoa(String.fromCharCode(...rand(32))).replaceAll("+","-").replaceAll("/","_").replace(/=+$/, "");
async function digest(s) { return hex(new Uint8Array(await crypto.subtle.digest("SHA-256",enc.encode(s)))); }
function boundedInt(x,min,max,defaultVal) {
  return /^\d+$/.test(String(x)) && Number(x)>=min && Number(x)<=max ? Number(x) : defaultVal;
}
function validName(x) {
  if(typeof x!=="string" || x.length<1 || x.length>16 || /[^A-Za-z0-9_]/.test(x)) fail(400,"invalid_name");
  return x;
}
function validPeer(x, self) {
  if(typeof x!=="string" || x.length!==12 || !ID.test(x) || x===self) fail(400,"invalid_peer");
  return x;
}
function validMessage(x) {
  if (typeof x!=="string" || !x.trim() || [...x].length>500) fail(400,"invalid_message");
  for (const c of x) {
    if (/[\p{Cc}\p{Cs}\p{Zl}\p{Zp}]/u.test(c) ||
        (/\p{Cf}/u.test(c) && c!=="\u200c" && c!=="\u200d")) fail(400,"invalid_message");
  }
  return x.trim();
}
function validCursor(x) {
  if(typeof x==="string" && /^\d{1,16}$/.test(x)) x=Number(x);
  if(!Number.isSafeInteger(x)||x<0) fail(400,"invalid_cursor");
  return x;
}
// A displayed server is only a label; no DNS, TCP, connection, metadata or URL fetching.
// Fail closed on literal-private, transitional and ambiguous addresses.
function publicIPv4(h) {
  const p=h.split(".");
  if(p.length!==4||p.some(x=>! /^(0|[1-9][0-9]{0,2})$/.test(x)||Number(x)>255))return false;
  const [a,b,c]=p.map(Number);
  return ! (a===0||a===10||a===127||a>=224||(a===100&&b>=64&&b<=127)||
    (a===169&&b===254)||(a===172&&b>=16&&b<=31)||
    (a===192&&(b===168||b===0||b===88||b===2))||
    (a===198&&(b===18||b===19||(b===51&&c===100)))||
    (a===203&&b===0&&c===113));
}
function publicIPv6(h) {
  if(!/^[0-9a-f:]+$/.test(h))return false;
  const two=h.split("::"); if(two.length>2)return false;
  const l=two[0]?two[0].split(":"):[], r=two.length===2&&two[1]?two[1].split(":"):[];
  if([...l,...r].some(x=>!/^[0-9a-f]{1,4}$/.test(x)))return false;
  if(two.length===1&&l.length!==8 || two.length===2&&l.length+r.length>=8)return false;
  const nums=[...l,...Array(two.length===2?8-l.length-r.length:0).fill("0"),...r].map(x=>parseInt(x,16));
  return (nums[0]&0xe000)===0x2000 && !(nums[0]===0x2001&&(nums[1]===0xdb8||nums[1]<0x200)) &&
         nums[0]!==0x2002;
}
function validServer(raw) {
  if(typeof raw!=="string"||raw.length>253||raw.trim()!==raw) fail(400,"invalid_server");
  const m6=/^\[([0-9a-fA-F:]+)\](?::(\d{1,5}))?$/.exec(raw);
  const m=m6||/^([A-Za-z0-9.-]+)(?::(\d{1,5}))?$/.exec(raw);
  if(!m||m[2]&&(+m[2]<1||+m[2]>65535)) fail(400,"invalid_server");
  let host=m[1].toLowerCase();
  if(m6) {
    if(!publicIPv6(host))fail(400,"invalid_server");
    host="["+host+"]";
  } else if(/^[0-9.]+$/.test(host)) {
    if(!publicIPv4(host))fail(400,"invalid_server");
  } else {
    const p=host.split(".");const tld=p.at(-1);
    if(p.length<2||!p.every(x=>/^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/.test(x))||
       !(/^[a-z]{2,63}$/.test(tld)||/^xn--[a-z0-9-]+$/.test(tld))||
       ["home","lan","local","localhost","localdomain","onion","internal","test","invalid"].includes(tld)||
       host.endsWith(".home.arpa")) fail(400,"invalid_server");
  }
  return host+(m[2]?":"+Number(m[2]):"");
}
function parseTarget(request) {
  const url=new URL(request.url);
  const path=url.pathname;
  if(path.length+url.search.length>512)fail(400,"invalid_target");
  const q={};
  for(const [k,v] of url.searchParams) {
    if(!["peer","after"].includes(k)||Object.hasOwn(q,k))fail(400,"invalid_query");
    q[k]=v;
  }
  return {path,q};
}
async function readObject(request) {
  if(request.headers.get("Content-Type")?.split(";")[0].trim().toLowerCase()!=="application/json")
    fail(415,"json_required");
  const length=request.headers.get("Content-Length");
  if(length!==null && (!/^\d{1,9}$/.test(length)||+length<1||+length>MAX_BODY))fail(413,"invalid_size");
  if(!request.body)fail(400,"invalid_body");
  const reader=request.body.getReader();
  let size=0; const chunks=[];
  try {
    for (;;) {
      const {value,done}=await reader.read();
      if(done)break;
      size+=value.byteLength;
      if(size>MAX_BODY){await reader.cancel();fail(413,"invalid_size");}
      chunks.push(value);
    }
  } finally {reader.releaseLock();}
  if(!size||length!==null&&+length!==size)fail(400,"invalid_body");
  const all=new Uint8Array(size);let at=0;
  for(const chunk of chunks){all.set(chunk,at);at+=chunk.byteLength;}
  let o;
  try{o=JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(all));}
  catch{fail(400,"invalid_json");}
  if(!o||Array.isArray(o)||typeof o!=="object")fail(400,"invalid_json");
  return o;
}
class Limits {
  constructor(){this.buckets=new Map();this.salt=hex(rand(16));this.last=0;}
  async ipkey(addr){return digest(this.salt+":"+addr);}
  take(key, limit, period) {
    const now=unix();
    if(now-this.last>60||this.buckets.size>36000){
      for(const [k,v] of this.buckets)if(!v.q.length||v.q.at(-1)+v.period<=now)this.buckets.delete(k);
      this.last=now;
    }
    if(!this.buckets.has(key)&&this.buckets.size>=40000)fail(429,"rate_limited");
    const v=this.buckets.get(key)||{q:[],period};this.buckets.set(key,v);
    while(v.q.length&&v.q[0]<=now-period)v.q.shift();
    if(v.q.length>=limit)fail(429,"rate_limited");
    v.q.push(now);
  }
}

export class SocialStore extends DurableObject {
  constructor(ctx,env) {
    super(ctx,env);
    this.storage=ctx.storage;
    this.sql=this.storage.sql;
    this.rates=new Limits();
    this.ttl=boundedInt(env.PRESENCE_TTL,1,600,ONLINE_TTL);
    this.maxUsers=boundedInt(env.MAX_USERS,1,100000,2000);
    this.wakeAt=undefined;
    this.storage.transactionSync(()=>{for(const s of DDL.split(";").map(x=>x.trim()).filter(Boolean))this.sql.exec(s);});
  }
  rows(query,...args){return this.sql.exec(query,...args).toArray();}
  one(query,...args){return this.rows(query,...args)[0];}
  exec(query,...args){return this.sql.exec(query,...args);}
  async fetch(request) {
    try {
      const {path,q}=parseTarget(request);
      const verb=request.method;
      if(verb==="GET"&&path==="/healthz")return response(200,{ok:true,version:1});
      const obj=verb==="POST"?await readObject(request):{};
      const auth=request.headers.get("Authorization")||"";
      const register=verb==="POST"&&path==="/v1/register";
      let input;
      if(register) {
        const ipkey=await this.rates.ipkey(request.headers.get("CF-Connecting-IP")||"unknown");
        this.rates.take("reg:"+ipkey,20,600);
        this.rates.take("reg_total",120,600);
        const name=validName(obj.name);const token=newToken();
        input={name,token,hash:await digest(token)};
      } else {
        const m=BEARER.exec(auth);
        if(!m||m[0].length!==auth.length)fail(401,"unauthorized");
        input={hash:await digest(m[1])};
      }
      const [status,out,wake]=this.storage.transactionSync(()=>this.action(verb,path,q,obj,input));
      if(wake)await this.schedule(wake);
      return response(status,out);
    } catch(e) {return exception(e);}
  }
  async schedule(wake) {
    // Alarms scrub expired server labels even after all users close their clients.
    if(this.wakeAt===undefined)this.wakeAt=await this.storage.getAlarm();
    if(this.wakeAt===null||wake<this.wakeAt){
      await this.storage.setAlarm(wake);this.wakeAt=wake;
    }
  }
  async alarm() {
    this.wakeAt=null;
    const next=this.storage.transactionSync(()=>{
      const now=unix();
      this.exec("UPDATE users SET seen=0,server=NULL WHERE seen>0 AND seen<=?",now-this.ttl);
      this.exec("DELETE FROM messages WHERE ts<?",now-MAX_AGE);
      const seen=this.one("SELECT seen FROM users WHERE seen>0 ORDER BY seen LIMIT 1")?.seen;
      const ts=this.one("SELECT ts FROM messages ORDER BY ts LIMIT 1")?.ts;
      const wakes=[seen?seen+this.ttl:null,ts?ts+MAX_AGE+1:null].filter(x=>x!==null);
      return wakes.length?Math.max(Date.now()+1000,Math.min(...wakes)*1000):null;
    });
    if(next!==null)await this.schedule(next);
  }
  // Accepted edges and outgoing pending requests use the owner's link budget.
  // Incoming pending requests use a separate recipient inbox; strangers cannot consume
  // the owner's own friend slots. Existing larger legacy inboxes remain intact.
  countOwnedEdges(who) {
    return this.one("SELECT count(*) AS n FROM edges WHERE (a=? OR b=?) AND (accepted=1 OR requester=?)",who,who,who).n;
  }
  countIncoming(who) {
    return this.one("SELECT count(*) AS n FROM edges WHERE (a=? OR b=?) AND accepted=0 AND requester<>?",who,who,who).n;
  }
  state(user,name,now) {
    const friends=[],incoming=[],outgoing=[];
    for(const v of this.rows(`SELECT u.id,u.name,u.seen,u.server,e.requester,e.accepted
      FROM edges e JOIN users u ON u.id=CASE WHEN e.a=? THEN e.b ELSE e.a END
      WHERE e.a=? OR e.b=? ORDER BY u.name COLLATE NOCASE,u.id`,user,user,user)) {
      const p={id:v.id,name:v.name};
      if(v.accepted) {
        const online=v.seen>0&&v.seen>now-this.ttl;
        friends.push({...p,online,server:online?v.server:null});
      } else (v.requester===user?outgoing:incoming).push(p);
    }
    const blocked=this.rows(`SELECT u.id,u.name FROM users u JOIN blocks b
      ON u.id=b.peer WHERE b.owner=? ORDER BY u.name COLLATE NOCASE,u.id`,user);
    return {self:{id:user,name},friends,incoming,outgoing,blocked};
  }
  presence(row,obj,now) {
    const flag=obj.online,share=obj.shareServer===undefined?false:obj.shareServer;
    if(typeof flag!=="boolean"||typeof share!=="boolean")fail(400,"invalid_presence");
    const addr=flag&&share&&obj.server?validServer(obj.server):null;
    const seen=flag?now:0;
    const gap=Math.max(1,Math.min(25,Math.floor(this.ttl/2)));
    // Most fast chat polls should not write presence rows; hide, switch, sign-off write immediately.
    if(addr!==row.server||(!flag&&row.seen!==0)||(flag&&(!row.seen||now-row.seen>=gap))){
      this.exec("UPDATE users SET seen=?,server=? WHERE id=?",seen,addr,row.id);
      return flag?(seen+this.ttl)*1000:null;
    }
    // Reschedule after recovery even if the timestamp is coalesced.
    return flag?(row.seen+this.ttl)*1000:null;
  }
  messageFrom(row,a,b) {
    return {id:row.id,from:row.sender,to:row.sender===a?b:a,text:row.text,ts:row.ts};
  }
  chat(user,peer,after,now) {
    peer=validPeer(peer,user);after=validCursor(after);
    const [a,b]=[user,peer].sort();
    if(!this.one("SELECT 1 AS ok FROM edges WHERE a=? AND b=? AND accepted=1",a,b))
      fail(403,"not_friends");
    return this.rows(`SELECT id,sender,text,ts FROM messages WHERE a=? AND b=? AND id>?
      AND ts>=? ORDER BY id LIMIT 100`,a,b,after,now-MAX_AGE).map(m=>this.messageFrom(m,a,b));
  }
  action(verb,path,q,obj,input) {
    const now=unix();
    const ok={ok:true};
    if(path==="/v1/register"&&verb==="POST") {
      if(this.one("SELECT count(*) AS n FROM users").n>=this.maxUsers)fail(503,"capacity");
      let user;
      for(let i=0;i<4;i++){
        const candidate=hex(rand(6));
        if(!this.one("SELECT 1 AS ok FROM users WHERE id=?",candidate)){user=candidate;break;}
      }
      if(!user)fail(503,"busy");
      this.exec("INSERT INTO users(id,name,token_hash) VALUES (?,?,?)",user,input.name,input.hash);
      return [201,{id:user,name:input.name,token:input.token}];
    }
    const row=this.one("SELECT id,name,seen,server FROM users WHERE token_hash=?",input.hash);
    if(!row)fail(401,"unauthorized");
    const user=row.id,name=row.name;
    this.rates.take("api:"+user,150,60);
    if(path==="/v1/state"&&verb==="GET")return [200,this.state(user,name,now)];
    if((path==="/v1/presence"||path==="/v1/sync")&&verb==="POST"){
      const wake=this.presence(row,obj,now);
      if(path==="/v1/presence")return [200,ok,wake];
      const state=this.state(user,name,now);
      let messages=[],messagesError=null;
      if(obj.peer!==undefined&&obj.peer!==null){
        try{
          const cursor=obj.after===undefined?0:obj.after;
          if(typeof cursor!=="number")fail(400,"invalid_cursor");
          messages=this.chat(user,obj.peer,cursor,now);
        }
        catch(e){if(!(e instanceof ApiError))throw e;messagesError=e.code;}
      }
      return [200,{...state,messages,messagesError},wake];
    }
    if(path==="/v1/account/name"&&verb==="POST"){
      this.rates.take("rename:"+user,6,60);
      const next=validName(obj.name);
      if(next!==name)this.exec("UPDATE users SET name=? WHERE id=?",next,user);
      return [200,ok];
    }
    if(path==="/v1/account/delete"&&verb==="POST"){
      if(obj.confirm!=="DELETE")fail(400,"confirmation_required");
      this.exec("DELETE FROM users WHERE id=?",user);
      return [200,ok];
    }
    const actions=new Set(["/v1/request","/v1/accept","/v1/remove","/v1/block","/v1/unblock","/v1/messages"]);
    if(!actions.has(path)||verb==="GET"&&path!=="/v1/messages")fail(404,"not_found");
    let peer;
    if(path==="/v1/request"){
      // Charge every attempt, including misses and ambiguous matches, before nickname resolution.
      this.rates.take("invite:"+user,12,60);
      const byName=Object.hasOwn(obj,"name"),byId=Object.hasOwn(obj,"id");
      if(byName===byId)fail(400,"invalid_peer");
      if(byName){
        const wanted=validName(obj.name);
        const matches=this.rows("SELECT id FROM users WHERE name=? COLLATE NOCASE LIMIT 2",wanted);
        if(matches.length===0)fail(404,"not_found");
        if(matches.length!==1)fail(409,"ambiguous_name");
        peer=validPeer(matches[0].id,user);
      }else peer=validPeer(obj.id,user);
    }else peer=validPeer(verb==="GET"?q.peer:obj.id,user);
    const [a,b]=[user,peer].sort();
    if(path==="/v1/messages"){
      if(verb==="GET")return [200,{messages:this.chat(user,peer,q.after??"0",now)}];
      if(!this.one("SELECT 1 AS ok FROM edges WHERE a=? AND b=? AND accepted=1",a,b))fail(403,"not_friends");
      const text=validMessage(obj.text);
      this.rates.take("dm:"+user,30,60);
      const inserted=this.one("INSERT INTO messages(a,b,sender,text,ts) VALUES(?,?,?,?,?) RETURNING id",a,b,user,text,now);
      const mid=inserted.id;
      this.exec(`DELETE FROM messages WHERE a=? AND b=? AND id<=
        (SELECT id FROM messages WHERE a=? AND b=? ORDER BY id DESC LIMIT 1 OFFSET ?)`,a,b,a,b,MAX_MESSAGES);
      if(mid%64===0)this.exec("DELETE FROM messages WHERE id<=?",mid-GLOBAL_MESSAGE_LIMIT);
      return [201,{message:this.messageFrom({id:mid,sender:user,text,ts:now},a,b)},(now+MAX_AGE+1)*1000];
    }
    if(!this.one("SELECT 1 AS ok FROM users WHERE id=?",peer))fail(404,"not_found");
    if(path==="/v1/remove")this.exec("DELETE FROM edges WHERE a=? AND b=?",a,b);
    else if(path==="/v1/unblock")this.exec("DELETE FROM blocks WHERE owner=? AND peer=?",user,peer);
    else if(path==="/v1/block"){
      if(!this.one("SELECT 1 AS ok FROM blocks WHERE owner=? AND peer=?",user,peer)){
        if(this.one("SELECT count(*) AS n FROM blocks WHERE owner=?",user).n>=MAX_LINKS)fail(409,"limit_reached");
        this.exec("INSERT INTO blocks(owner,peer) VALUES(?,?)",user,peer);
      }
      this.exec("DELETE FROM edges WHERE a=? AND b=?",a,b);
    }else{
      if(this.one("SELECT 1 AS ok FROM blocks WHERE (owner=? AND peer=?) OR (owner=? AND peer=?)",user,peer,peer,user))
        fail(404,"not_found");
      const edge=this.one("SELECT requester,accepted FROM edges WHERE a=? AND b=?",a,b);
      if(path==="/v1/request"){
        if(edge?.accepted)fail(409,"already_friends");
        if(edge&&edge.requester!==user)fail(409,"incoming_request");
        if(!edge){
          if(this.countOwnedEdges(user)>=MAX_LINKS||this.countIncoming(peer)>=MAX_INCOMING_PENDING)fail(409,"limit_reached");
          this.exec("INSERT INTO edges(a,b,requester,accepted) VALUES(?,?,?,0)",a,b,user);
        }
      }else{
        if(!edge||edge.requester!==peer||edge.accepted)fail(409,"no_request");
        // Accepting spends a new owned slot for the recipient. The sender already
        // reserved its outgoing slot, so exactly MAX_LINKS remains valid for it.
        if(this.countOwnedEdges(user)>=MAX_LINKS||this.countOwnedEdges(peer)>MAX_LINKS)fail(409,"limit_reached");
        this.exec("UPDATE edges SET accepted=1 WHERE a=? AND b=?",a,b);
      }
    }
    return [200,ok];
  }
}

export default {
  async fetch(request,env) {
    try {
      const {path}=parseTarget(request);const verb=request.method;
      if(!(verb==="GET"&&GET.has(path)||verb==="POST"&&POST.has(path))) {
        fail(404,"not_found");
      }
      if(path!=="/v1/register"&&path!=="/healthz"){
        const value=request.headers.get("Authorization")||"";
        const m=BEARER.exec(value);
        if(!m||m[0].length!==value.length)fail(401,"unauthorized");
      }
      const length=request.headers.get("Content-Length");
      if(verb==="POST"&&length!==null&&(!/^\d{1,9}$/.test(length)||+length<1||+length>MAX_BODY))
        fail(413,"invalid_size");
      return await env.SOCIAL.get(env.SOCIAL.idFromName("chroma-social-v1")).fetch(request);
    }catch(e){return exception(e);}
  },
};
