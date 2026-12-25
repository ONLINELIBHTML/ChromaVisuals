package net.developer.chromavisuals.compat;

import java.lang.reflect.Method;
import net.fabricmc.loader.api.FabricLoader;

/** Не смешиваем постобработку кадра с активным пакетом шейдеров Iris. */
public final class IrisCompat {
    private static Object api;
    private static Method query;
    private static long next;
    private static boolean active;

    static {
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            active=true; // fail closed until the installed Iris API confirms a shader is not active
            try {
                var type=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                api=type.getMethod("getInstance").invoke(null);
                query=type.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                active=true;
            }
        }
    }

    private IrisCompat() {}

    public static boolean shaderActive() {
        if (query==null) return active;
        long now=System.nanoTime();
        if (next==0 || now-next>=0) {
            next=now+250_000_000L;
            try {
                active=Boolean.TRUE.equals(query.invoke(api));
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                active=true;
            }
        }
        return active;
    }
}
