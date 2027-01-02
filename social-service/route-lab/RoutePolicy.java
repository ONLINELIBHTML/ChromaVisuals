import java.net.URI;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Synthetic staging model; NOT packaged in the mod. Constructor endpoints represent an
 * immutable operator-approved build manifest, never runtime discovery or an editable setting.
 * Call serially from the existing IO queue AFTER the canonical account's retry deadline.
 */
final class RoutePolicy {
    private static final Set<String> LINK_FAILURES=Set.of("network_dns","network_connect","network_timeout","service_offline");
    private final URI primary, backup;
    private boolean primaryFailed;
    RoutePolicy(URI primary,URI backup){
        this.primary=origin(primary);this.backup=backup==null?null:origin(backup);
        if(primary.equals(backup))throw new IllegalArgumentException("identical origins");
    }
    private static URI origin(URI u){
        if(u==null||!"https".equals(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||u.getRawFragment()!=null||
           u.getRawQuery()!=null||!u.getRawPath().isEmpty()||u.getPort()>65535||u.getPort()==0||u.getRawAuthority().endsWith(":"))
            throw new IllegalArgumentException("invalid fixed HTTPS origin");
        return u;
    }
    static final class PathFailure extends RuntimeException {
        final String code; final boolean fromLocalTransport;
        PathFailure(String code,boolean local){super(code);this.code=code;this.fromLocalTransport=local;}
    }
    @FunctionalInterface interface Sent<T> { T once(URI endpoint); }
    <T> T once(URI identity,BooleanSupplier allowed,Supplier<String> approvedEndpoint,
               Predicate<URI> tokenlessHealth,Sent<T> api){
        if(!allowed.getAsBoolean())throw new PathFailure("request_cancelled",true);
        boolean useBackup=primaryFailed && primary.equals(identity) && backup!=null && backup.toString().equals(approvedEndpoint.get());
        URI endpoint=useBackup?backup:identity;
        if(useBackup){
            // The callback has NO access to token, path, request body, query, account or player name.
            boolean healthy=false;
            try{healthy=tokenlessHealth.test(backup);}
            finally{if(!healthy)primaryFailed=false;} // next distinct operation can retry the primary
            if(!healthy)throw new PathFailure("probe_failed",true);
            if(!allowed.getAsBoolean()||!backup.toString().equals(approvedEndpoint.get()))throw new PathFailure("request_cancelled",true);
        }
        try{
            T result=api.once(endpoint); // never retry or replay here
            if(primary.equals(endpoint))primaryFailed=false;
            return result;
        }catch(PathFailure e){
            if(primary.equals(identity)&&e.fromLocalTransport&&LINK_FAILURES.contains(e.code))primaryFailed=endpoint.equals(primary);
            throw e;
        }
    }
}
