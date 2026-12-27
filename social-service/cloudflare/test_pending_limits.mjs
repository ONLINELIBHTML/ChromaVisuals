/** Exact Worker action SQL in a disposable Node SQLite database; no sockets, HTTP, Wrangler auth or production storage. */
import assert from "node:assert/strict";
import fs from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { createHash } from "node:crypto";

const fixture=JSON.parse(fs.readFileSync(0,"utf8"));
const original=fs.readFileSync(new URL("./src/index.js",import.meta.url),"utf8");
const base='import { DurableObject } from "cloudflare:workers";';
assert(original.startsWith(base));
const source=original.replace(base,"class DurableObject {}");
const {SocialStore}=await import("data:text/javascript;base64,"+Buffer.from(source).toString("base64"));
const db=new DatabaseSync(":memory:");db.exec("PRAGMA foreign_keys=ON");
const sql={exec(query,...args){const rows=db.prepare(query).all(...args);return {toArray:()=>rows};}};
const storage={sql,transactionSync(fn){db.exec("BEGIN");try{const out=fn();db.exec("COMMIT");return out;}catch(e){db.exec("ROLLBACK");throw e;}}};
const env={MAX_USERS:"2000",PRESENCE_TTL:"75"};
const old=new SocialStore({storage},env);
const digest=t=>createHash("sha256").update(t).digest("hex");
const users=new Map(fixture.users.map(u=>[u.id,u]));
storage.transactionSync(()=>{
  for(const u of fixture.users)old.exec("INSERT INTO users(id,name,token_hash) VALUES(?,?,?)",u.id,u.name,digest(u.token));
  for(const e of fixture.edges)old.exec("INSERT INTO edges(a,b,requester,accepted) VALUES(?,?,?,?)",...e);
  for(const e of fixture.messages)old.exec("INSERT INTO messages(a,b,sender,text,ts) VALUES(?,?,?,?,?)",...e);
});
const snapshot=()=>JSON.stringify(["users","edges","blocks","messages"].map(table=>
  db.prepare("SELECT * FROM "+table+" ORDER BY 1,2").all()));
const before=snapshot();
// Same existing schema, fresh instance/rate buckets. No DB recreation or pending deletion.
const worker=new SocialStore({storage},env);
assert.equal(snapshot(),before,"legacy synthetic storage changed on reinitialization");
const results=[];
for(const op of fixture.ops){
  const token=users.get(op.who).token;
  try {
    const [status,body]=storage.transactionSync(()=>worker.action(op.verb,op.path,op.q||{},op.obj||{}, {hash:digest(token)}));
    results.push({status,body});
  } catch(e){
    if(typeof e.status!=="number"||typeof e.code!=="string")throw e;
    results.push({status:e.status,body:{error:e.code}});
  }
}
console.log(JSON.stringify({legacyPreserved:true,results}));
db.close();
