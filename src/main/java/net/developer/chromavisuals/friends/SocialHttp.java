package net.developer.chromavisuals.friends;

import com.google.gson.*;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.Flow;

/** Dedicated HTTPS transport. No redirects, game session, cookies, query secrets or implicit host discovery. */
public final class SocialHttp {
    private static final int MAX = 384 * 1024;
    private static class Engine { static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build(); }
    private SocialHttp() {}
    static final class Failure extends RuntimeException {
        final String code;
        final int status;
        final long retryAfterSeconds;
        Failure(String code) {this(code,0,0);}
        Failure(String code,int status,long retryAfterSeconds) {
            super(code); this.code=code;this.status=status;this.retryAfterSeconds=retryAfterSeconds;
        }
    }
    public static String origin(String raw) {
        try {
            URI u = URI.create(raw == null ? "" : raw.trim());
            String h = u.getHost(), scheme = u.getScheme();
            if (h == null || h.length() > 253 || u.getRawAuthority().endsWith(":") || h.contains("%") || u.getRawUserInfo()!=null || u.getRawQuery()!=null || u.getRawFragment()!=null
                    || !(u.getRawPath().isEmpty() || u.getRawPath().equals("/")) || u.getPort()==0 || u.getPort()>65535) return "";
            h = h.toLowerCase(Locale.ROOT);
            boolean tls = "https".equalsIgnoreCase(scheme);
            boolean loop = h.equals("127.0.0.1") || h.equals("[::1]") || h.equals("localhost");
            if (!tls && !("http".equalsIgnoreCase(scheme) && loop)) return "";
            return (tls?"https://":"http://")+h+(u.getPort()<0 || u.getPort()==(tls?443:80)?"":":"+u.getPort());
        } catch (RuntimeException e) { return ""; }
    }
    /** No DNS lookups. Do not publish literal private addresses, LAN names, paths or credentials. */
    public static String displayServer(String address) {
        if (address == null || address.isBlank() || address.length()>253 || !address.equals(address.trim())) return null;
        try {
            URI u = URI.create("mc://"+address);
            String host=u.getHost();
            if (host==null || u.getRawUserInfo()!=null || u.getRawQuery()!=null || u.getRawFragment()!=null
                    || !u.getRawPath().isEmpty() || u.getPort()==0 || u.getPort()>65535 || address.endsWith(":")) return null;
            String h=host.toLowerCase(Locale.ROOT);
            if (h.endsWith(".") || h.contains("%")) return null;
            if (h.startsWith("[")) {
                if(!h.matches("\\[[0-9a-f:]+\\]"))return null;
                InetAddress ip=InetAddress.getByName(h); // colon-delimited literal only; no hostname resolution
                byte[] b=ip.getAddress();
                if (!(ip instanceof Inet6Address) || (b[0]&0xe0)!=0x20 || ip.isAnyLocalAddress() || ip.isMulticastAddress()
                    || ip.isLinkLocalAddress() || ip.isLoopbackAddress() || ip.isSiteLocalAddress()) return null;
            } else if (h.matches("[0-9.]+")) {
                String[] oct=h.split("\\.",-1);
                if(oct.length!=4)return null;
                int[] n=new int[4];
                for(int i=0;i<4;i++){ if(!oct[i].matches("0|[1-9][0-9]{0,2}") || (n[i]=Integer.parseInt(oct[i]))>255)return null; }
                int a=n[0],b=n[1];
                if(a==0||a==10||a==127||a>=224||(a==169&&b==254)||(a==172&&b>=16&&b<=31)
                        ||(a==192&&(b==168||b==0||b==2||b==88))||(a==100&&b>=64&&b<=127)
                        ||(a==198&&(b==18||b==19||b==51))||(a==203&&b==0&&n[2]==113)) return null;
            } else {
                if(!h.matches("[a-z0-9-]+(?:\\.[a-z0-9-]+)+") || !h.substring(h.lastIndexOf('.')+1).matches("[a-z][a-z0-9-]*"))return null;
                for(String suffix:List.of(".local",".lan",".home",".home.arpa",".internal",".localhost",".localdomain",".onion",".test",".invalid"))
                    if(h.endsWith(suffix)) return null;
            }
            return h+(u.getPort()==-1?"":":"+u.getPort());
        } catch (RuntimeException|UnknownHostException e) { return null; }
    }
    static JsonObject json(Object... values) {
        var o=new JsonObject();
        for(int i=0;i<values.length;i+=2) {
            String k=(String)values[i]; Object v=values[i+1];
            if(v==null)o.add(k,JsonNull.INSTANCE);else if(v instanceof Boolean b)o.addProperty(k,b);else if(v instanceof Number n)o.addProperty(k,n);else o.addProperty(k,(String)v);
        }
        return o;
    }
    static JsonObject exchange(String origin,String token,String path,JsonObject body) {
        if(origin.isEmpty() || !origin.equals(origin(origin)) || !path.startsWith("/v1/")) throw new Failure("invalid_origin");
        var builder=HttpRequest.newBuilder(URI.create(origin+path)).timeout(Duration.ofSeconds(8)).header("Accept","application/json");
        if(token!=null)builder.header("Authorization","Bearer "+token);
        if(body==null)builder.GET();else builder.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString(),StandardCharsets.UTF_8));
        CompletableFuture<HttpResponse<byte[]>> future=Engine.CLIENT.sendAsync(builder.build(),info->new Limited());
        try {
            var r=future.get(9,TimeUnit.SECONDS);
            int status=r.statusCode();
            long wait=0;
            try {wait=Long.parseLong(r.headers().firstValue("Retry-After").orElse("0"));}
            catch(NumberFormatException bad){
                try {wait=Duration.between(java.time.Instant.now(),java.time.ZonedDateTime.parse(
                        r.headers().firstValue("Retry-After").orElse(""),java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).getSeconds();}
                catch(RuntimeException ignored){}
            }
            if(status==429)throw new Failure("rate_limited",status,wait);
            JsonObject out;
            try {out=JsonParser.parseString(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(r.body())).toString()).getAsJsonObject();}
            catch(RuntimeException|CharacterCodingException bad){throw new Failure(status==401||status==403?"unauthorized":"invalid_response",status,wait);}
            if(r.statusCode()/100!=2) {
                String err=out.has("error") && out.get("error").isJsonPrimitive()?out.get("error").getAsString():"service_error";
                throw new Failure(err.matches("[a-z_]{1,40}")?err:"service_error",status,wait);
            }
            return out;
        } catch(InterruptedException e) {
            future.cancel(true);Thread.currentThread().interrupt();throw new Failure("service_offline");
        } catch(TimeoutException|ExecutionException e) {
            future.cancel(true);throw new Failure("service_offline");
        }
    }
    // Reject oversized and chunked replies before buffering them in memory.
    private static final class Limited implements HttpResponse.BodySubscriber<byte[]> {
        final HttpResponse.BodySubscriber<byte[]> sink=HttpResponse.BodySubscribers.ofByteArray();
        Flow.Subscription subscription; long count; boolean done;
        public CompletionStage<byte[]> getBody(){return sink.getBody();}
        public void onSubscribe(Flow.Subscription s){subscription=s;sink.onSubscribe(s);}
        public void onNext(List<ByteBuffer> b){
            if(done)return;
            for(var x:b)count+=x.remaining();
            if(count>MAX){done=true;subscription.cancel();sink.onError(new IOException("response too large"));}else sink.onNext(b);
        }
        public void onComplete(){if(!done)sink.onComplete();}
        public void onError(Throwable t){if(!done)sink.onError(t);}
    }
}
