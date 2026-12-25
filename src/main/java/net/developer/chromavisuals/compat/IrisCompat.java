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

    /**
     * Optional Iris public API v0.3+. Called once per private sky pipeline, before first draw.
     * The POSITION_COLOR format selects the sky vertex-color program. Blend and depth remain
     * the mod's own. Never assign a vanilla pipeline or the general-purpose world glow pipeline.
     */
    public static void assignSkyPipeline(com.mojang.blaze3d.pipeline.RenderPipeline pipeline) {
        if (api == null || query == null) return; // Iris is optional
        try {
            Class<?> type = query.getDeclaringClass();
            int revision = (int) type.getMethod("getMinorApiRevision").invoke(api);
            if (revision < 3) return;
            Class<?> key = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
            Object sky = key.getField("SKY_BASIC").get(null);
            type.getMethod("assignPipeline", com.mojang.blaze3d.pipeline.RenderPipeline.class, key)
                    .invoke(api, pipeline, sky);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            org.slf4j.LoggerFactory.getLogger("ChromaVisuals/IrisCompat").warn(
                    "Iris sky program could not be assigned; keeping the standard pipeline", unavailable);
        }
    }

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
