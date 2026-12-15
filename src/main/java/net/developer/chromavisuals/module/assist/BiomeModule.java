package net.developer.chromavisuals.module.assist;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

public class BiomeModule extends AssistModule {

    public BiomeModule() {
        super("Biome", "Shows the current biome", false);
    }

    @Override
    public String line() {
        var player = Minecraft.getInstance().player;
        var level = Minecraft.getInstance().level;
        if (player == null || level == null) {
            return null;
        }

        var biomeHolder = level.getBiome(player.blockPosition());
        ResourceKey<Biome> key = biomeHolder.unwrapKey().orElse(null);

        String id = key != null ? key.identifier().getPath() : "unknown";
        return "Biome: " + id;
    }
}
