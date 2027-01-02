// HTTP adapter exclusively behind a first-party HTTPS terminator. Never expose raw HTTP publicly.
import http from 'node:http';
import {Readable} from 'node:stream';
import {pathToFileURL} from 'node:url';
import {gateway,exactRoute} from './gateway.mjs';

const baseHeaders={'Cache-Control':'no-store','Content-Type':'application/json; charset=utf-8','X-Content-Type-Options':'nosniff'};
export function createGatewayServer(handle=gateway){
  const server=http.createServer({maxHeaderSize:12288,headersTimeout:6000,requestTimeout:8000,keepAliveTimeout:3000,connectionsCheckingInterval:1000},async(req,res)=>{
    const abort=new AbortController();
    res.once('close',()=>{if(!res.writableEnded)abort.abort();});
    try{
      const method=req.method,raw=req.url;
      if(!raw||raw.length>512||!raw.startsWith('/')||raw.startsWith('//')||raw.includes('\\')||raw.includes('#')||/[\r\n]/.test(raw)){
        res.writeHead(400,{...baseHeaders,Connection:'close'});res.end('{"error":"invalid_target"}');return;
      }
      if(!exactRoute(method,raw.split('?',1)[0])){res.writeHead(404,{...baseHeaders,Connection:'close'});res.end('{"error":"gateway_route_unavailable"}');return;}
      if(method==='GET'&&(req.headers['transfer-encoding']||Number(req.headers['content-length']??0)!==0)){
        res.writeHead(400,{...baseHeaders,Connection:'close'});res.end('{"error":"invalid_body"}');return;
      }
      const hdr=new Headers();
      for(const key of ['authorization','content-type','content-length','content-encoding']){
        // Node does not necessarily report duplicate Authorization in req.headers. Reject ambiguous headers.
        const all=req.headersDistinct[key];
        if(all?.length>1){res.writeHead(400,{...baseHeaders,Connection:'close'});res.end('{"error":"invalid_headers"}');return;}
        if(all?.length)hdr.set(key,all[0]);
      }
      const r=new Request('http://frontend.invalid'+raw,{method,headers:hdr,signal:abort.signal,
        ...(method==='POST'?{body:Readable.toWeb(req),duplex:'half'}:{})});
      const out=await handle(r);
      if(res.destroyed)return;
      const responseHeaders=Object.fromEntries(out.headers);
      if(!req.complete)responseHeaders.Connection='close';
      res.writeHead(out.status,responseHeaders);res.end(Buffer.from(await out.arrayBuffer()));
    }catch{
      if(!res.headersSent&&!res.destroyed){res.writeHead(502,{...baseHeaders,Connection:'close'});res.end('{"error":"gateway_unavailable"}');}
      else if(!res.destroyed)res.destroy();
    }
  });
  server.maxConnections=96;
  server.maxRequestsPerSocket=200;
  server.setTimeout(9000,s=>s.destroy());
  server.on('clientError',(_e,socket)=>socket.destroy()); // Never log raw headers/tokens.
  return server;
}
if(process.argv[1]&&import.meta.url===pathToFileURL(process.argv[1]).href){
  const port=Number(process.env.PORT??8080),bind=process.env.RELAY_BIND??'127.0.0.1';
  if(!Number.isInteger(port)||port<1||port>65535||!['127.0.0.1','0.0.0.0'].includes(bind)||(bind!=='127.0.0.1'&&process.env.RELAY_TLS_INGRESS!=='operator-confirmed'))
    throw new Error('Use a valid local bind or confirm the platform HTTPS ingress.');
  createGatewayServer().listen(port,bind);
}
