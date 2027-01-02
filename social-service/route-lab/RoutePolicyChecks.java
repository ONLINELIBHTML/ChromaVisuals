import java.net.URI;
import java.util.*;

public final class RoutePolicyChecks {
    static final URI P=URI.create("https://primary.example.invalid"),B=URI.create("https://mirror.example.invalid"), C=URI.create("https://custom.example.invalid");
    static int assertions;
    static void ok(boolean b){assertions++;if(!b)throw new AssertionError("check "+assertions);}
    static List<String> trace=new ArrayList<>();
    static String consent= B.toString();
    static boolean enabled=true;
    static String code="ok";
    static boolean locallyClassified=true;
    static RoutePolicy.Sent<String> api=route->{trace.add("api:"+route);if(!code.equals("ok"))throw new RoutePolicy.PathFailure(code,locallyClassified);return "success";};
    static boolean probeOk=true;
    static String run(RoutePolicy plan, URI origin){
        try{return plan.once(origin,()->enabled,()->consent, route->{trace.add("probe:"+route);return probeOk;},api);}
        catch(RoutePolicy.PathFailure e){return e.code;}
    }
    public static void main(String[] args){
        for(String f:List.of("network_dns","network_timeout","network_connect","service_offline")){
            var plan=new RoutePolicy(P,B);trace.clear();code=f;ok(run(plan,P).equals(f));ok(trace.equals(List.of("api:"+P)));
            // Only NOW can a separate action (read, sync or deliberate manual send) select another host.
            trace.clear();code="ok";ok(run(plan,P).equals("success"));ok(trace.equals(List.of("probe:"+B,"api:"+B)));
            trace.clear();ok(run(plan,C).equals("success"));ok(trace.equals(List.of("api:"+C)));
        }
        for(String f:List.of("unauthorized","rate_limited","network_tls","network_gateway","invalid_response","request_cancelled","store_unavailable","not_found","forbidden")){
            var plan=new RoutePolicy(P,B);trace.clear();code=f;run(plan,P);code="ok";run(plan,P);ok(trace.equals(List.of("api:"+P,"api:"+P)));
        }
        var forged=new RoutePolicy(P,B);trace.clear();code="network_dns";locallyClassified=false;run(forged,P);
        locallyClassified=true;code="ok";run(forged,P);ok(trace.equals(List.of("api:"+P,"api:"+P)));
        for(String allowed:List.of("", C.toString(),B+"/evil",B+".example")){
            var plan=new RoutePolicy(P,B);trace.clear();consent=allowed;code="network_dns";run(plan,P);code="ok";run(plan,P);
            ok(trace.equals(List.of("api:"+P,"api:"+P)));
        }
        consent=B.toString();
        var plan=new RoutePolicy(P,B);trace.clear();code="network_dns";run(plan,P);
        probeOk=false;code="ok";ok(run(plan,P).equals("probe_failed"));ok(trace.equals(List.of("api:"+P,"probe:"+B)));
        // A failed alternate probe ended the last operation without dispatch. If primary recovers,
        // a later operation must be able to use it rather than getting stuck probing the dead backup.
        trace.clear();ok(run(plan,P).equals("success"));ok(trace.equals(List.of("api:"+P)));
        // Cancel or withdraw named permission while the tokenless health probe is in flight.
        for(boolean optOut:List.of(true,false)){
            plan=new RoutePolicy(P,B);code="network_dns";enabled=true;consent=B.toString();run(plan,P);trace.clear();code="ok";
            try{plan.once(P,()->enabled,()->consent,route->{trace.add("probe:"+route);if(optOut)enabled=false;else consent="";return true;},api);throw new AssertionError("not cancelled");}
            catch(RoutePolicy.PathFailure e){ok(e.code.equals("request_cancelled"));}
            ok(trace.equals(List.of("probe:"+B)));
        }
        enabled=false;trace.clear();run(plan,P);ok(trace.isEmpty());enabled=true;consent=B.toString();probeOk=true;
        var empty=new RoutePolicy(P,null);trace.clear();code="network_timeout";run(empty,P);code="ok";run(empty,P);ok(trace.equals(List.of("api:"+P,"api:"+P)));
        for(String s:List.of("http://mirror.example.invalid","https://u@mirror.example.invalid","https://mirror.example.invalid/redirect","https://mirror.example.invalid?addr=x","https://mirror.example.invalid:99999")){
            try{new RoutePolicy(P,URI.create(s));throw new AssertionError("unsafe target accepted");}catch(IllegalArgumentException expected){assertions++;}
        }
        System.out.println("ROUTE_LAB_PASS "+assertions+" assertions; no sockets, public hosts or real credentials");
    }
}
