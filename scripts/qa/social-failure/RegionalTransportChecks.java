package net.developer.chromavisuals.friends;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Real production controller through loopback only. All credentials/messages are fixtures. */
public final class RegionalTransportChecks {
    static final String ID="aaaaaaaaaaaa", TOKEN="x".repeat(43);
    static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    static void reply(HttpExchange h,int code,String type,String text) throws Exception{
        h.getResponseHeaders().set("Content-Type",type);byte[] b=text.getBytes(StandardCharsets.UTF_8);
        h.sendResponseHeaders(code,b.length);h.getResponseBody().write(b);
    }
    public static void main(String[] args)throws Exception {
        String mode=args[0];
        if(mode.equals("gate-causes")){
            Throwable[] causes={new java.util.concurrent.ExecutionException(new java.net.ConnectException("name").initCause(new java.nio.channels.UnresolvedAddressException())),
                new java.net.UnknownHostException("sensitive.test"), new java.net.http.HttpTimeoutException("secret"),new java.util.concurrent.TimeoutException("private"),
                new java.net.ConnectException("secret IP"),new javax.net.ssl.SSLHandshakeException("private certificate"),new java.io.IOException("private network path")};
            String[] codes={"network_dns","network_dns","network_timeout","network_timeout","network_connect","network_tls","service_offline"};
            for(int i=0;i<codes.length;i++){var f=SocialHttp.transportFailure(causes[i]);check(f.code.equals(codes[i])&&codes[i].equals(f.getMessage())&&f.getCause()==null,"unexpected details in classifier");}
            System.out.println("REGIONAL_PASS gate-causes (7 bounded categories; no provider text exposed)");return;
        }
        if(mode.equals("gate-refused")){
            int port;
            try(var socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=socket.getLocalPort();}
            try{SocialHttp.exchange("http://127.0.0.1:"+port,null,"/v1/state",null);throw new AssertionError("closed port succeeded");}
            catch(SocialHttp.Failure f){check("network_connect".equals(f.code)&&!f.accountRejected(),"real connection refusal incorrectly classified");}
            System.out.println("REGIONAL_PASS gate-refused (real loopback TCP connect failure)");return;
        }
        if(mode.equals("gate-tls")){
            try(var socket=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))){
                var t=new Thread(()->{try(var client=socket.accept()){client.setSoTimeout(2000);client.getInputStream().read();client.getOutputStream().write("HTTP/1.1 400 Plaintext\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));}catch(Exception ignored){}});t.setDaemon(true);t.start();
                try{SocialHttp.exchange("https://127.0.0.1:"+socket.getLocalPort(),null,"/v1/state",null);throw new AssertionError("invalid TLS endpoint accepted");}
                catch(SocialHttp.Failure f){check("network_tls".equals(f.code)&&!f.accountRejected(),"bad TLS reported "+f.code);}
            }System.out.println("REGIONAL_PASS gate-tls (real secure connection rejected plaintext)");return;
        }
        Path game=Files.createTempDirectory("cv-path-test-"),file=game.resolve(".chromavisuals-private/social.json");
        System.setProperty("cv.gameDir",game.toString());
        var calls=new AtomicInteger();var redirected=new AtomicInteger();var failures=new CopyOnWriteArrayList<Throwable>();
        var other=HttpServer.create(new InetSocketAddress("127.0.0.1",0),4);
        other.createContext("/",h->{redirected.incrementAndGet();h.close();});other.start();
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),4);
        server.createContext("/",h->{try(h){
            calls.incrementAndGet();check(h.getRequestURI().getPath().equals("/v1/sync"),"unexpected API path");
            check(("Bearer "+TOKEN).equals(h.getRequestHeaders().getFirst("Authorization")),"lost synthetic identity");
            h.getRequestBody().readAllBytes();
            switch(mode){
                case "gate-html401" -> reply(h,401,"text/html","<html>Sign in first</html>");
                case "gate-json-type" -> reply(h,401,"text/html","{\"error\":\"unauthorized\"}");
                case "gate-extra" -> reply(h,401,"application/json","{\"error\":\"unauthorized\",\"provider\":\"edge\"}");
                case "gate-badjson" -> reply(h,401,"application/json","{error: 'unauthorized'}");
                case "gate-duplicate" -> reply(h,401,"application/json","{\"error\":\"different\",\"error\":\"unauthorized\"}");
                case "gate-html403" -> reply(h,403,"text/html","<html>Access denied</html>");
                case "gate-intercept" -> reply(h,200,"text/html","<form>Log in</form>");
                case "gate-large" -> reply(h,200,"application/json","x".repeat(400000));
                case "gate-redirect" -> {h.getResponseHeaders().set("Location","http://127.0.0.1:"+other.getAddress().getPort()+"/different");reply(h,307,"text/html","");}
                case "gate-throttle-large" -> {h.getResponseHeaders().set("Retry-After","180");reply(h,429,"text/html","x".repeat(410000));}
                case "gate-throttle" -> {h.getResponseHeaders().set("Retry-After","180");reply(h,429,"text/html","limit");}
                case "gate-auth" -> reply(h,401,"application/json; charset=utf-8","{ \"error\" : \"unauthorized\" }");
                default->throw new AssertionError(mode);
            }
        }catch(java.io.IOException ignored){/* bounded subscriber may cancel */}
        catch(Throwable t){failures.add(t);}});server.start();
        String origin="http://127.0.0.1:"+server.getAddress().getPort();
        var c=new SocialCredentials(file);c.enabled=true;c.origin=origin;
        c.accounts.put(origin,new SocialCredentials.Account(ID,"Self",TOKEN));check(c.save(),"seed config");
        try{
            long until=System.nanoTime()+5_000_000_000L;
            do{SocialClient.pump(null);Thread.sleep(10);}while(SocialClient.state().error().isEmpty()&&System.nanoTime()<until);
            String expected=switch(mode){case "gate-throttle","gate-throttle-large"->"rate_limited";case "gate-auth"->"unauthorized";
             case "gate-large"->"invalid_response";default->"network_gateway";};
            check(expected.equals(SocialClient.state().error()),mode+": expected "+expected+" but was "+SocialClient.state().error());
            check(SocialClient.canForgetRejectedAccount()==mode.equals("gate-auth"),"network fault offered credential reset, or genuine rejection hidden");
            check(!SocialClient.state().fresh()&&SocialClient.enabled(),"stale state, service remains configured");
            check(c.accounts.equals(SocialCredentials.load(file).accounts),"identity changed");
            for(int i=0;i<5;i++){SocialClient.pump(null);SocialClient.refreshSoon();}Thread.sleep(100);
            check(calls.get()==1&&redirected.get()==0&&failures.isEmpty(),"replay, wrong path, or leaked credential");
            System.out.println("REGIONAL_PASS "+mode);
        }finally{server.stop(0);other.stop(0);try(var paths=Files.walk(game)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
