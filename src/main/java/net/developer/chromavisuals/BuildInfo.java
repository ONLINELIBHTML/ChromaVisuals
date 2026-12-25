package net.developer.chromavisuals;

import net.fabricmc.loader.api.FabricLoader;

/** The processed fabric.mod.json (from gradle.properties) is the runtime source of truth. */
public final class BuildInfo {
    private BuildInfo() {
    }

    public static final String VERSION = FabricLoader.getInstance().getModContainer("chromavisuals")
            .map(c -> c.getMetadata().getVersion().getFriendlyString())
            .orElse("dev");
}
