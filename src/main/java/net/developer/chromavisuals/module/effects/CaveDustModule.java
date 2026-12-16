package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.LightLayer;

import java.util.Random;

/** Медленно парящая пыль в пещерах и тёмных помещениях. */
public class CaveDustModule extends Module {

    private final NumberSetting density = register(new NumberSetting("Density", "How much dust floats around", 1, 10, 1, 4, ""));
    private final Random random = new Random();

    public CaveDustModule() {
        super("Cave Dust", "Slowly floating dust in caves and dark rooms", Category.EFFECTS, false);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null) {
            return;
        }
        BlockPos head = BlockPos.containing(p.getEyePosition());
        if (level.getBrightness(LightLayer.SKY, head) > 3 || p.isUnderWater()) {
            return;
        }
        int n = Math.round(this.density.get());
        for (int i = 0; i < n; i++) {
            double x = p.getX() + (this.random.nextDouble() - 0.5) * 16;
            double y = p.getEyeY() + (this.random.nextDouble() - 0.5) * 8;
            double z = p.getZ() + (this.random.nextDouble() - 0.5) * 16;
            if (!level.getBlockState(BlockPos.containing(x, y, z)).isAir()) {
                continue;
            }
            ModParticles.spawn(ParticleTypes.WHITE_ASH, x, y, z, 0, 0, 0);
        }
    }
}
