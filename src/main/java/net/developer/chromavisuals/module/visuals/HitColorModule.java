package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.render.ModParticles;
import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.mixin.OverlayTextureAccessor;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Hit Color: мобы и игроки при уроне вспыхивают выбранным цветом вместо стандартного красного.
 * Дополнительно - искры цвета удара вокруг задетого существа.
 */
public class HitColorModule extends Module {

    private static final int VANILLA = 0xB2FF0000;

    private final ModeSetting colorMode = register(new ModeSetting("Color Mode",
            "Static color or a rainbow that changes over time", new String[]{"Static", "Chroma"}, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of the hurt flash", 120, 80, 255, 180));
    private final BooleanSetting sparks = register(new BooleanSetting("Hit Sparks",
            "Small sparks of the same color fly out of a hurt mob", true));
    private final NumberSetting sparkCount = register(new NumberSetting("Spark Count", "Sparks per hit", 2, 30, 1, 10, ""));

    private int applied = VANILLA;

    public HitColorModule() {
        super("Hit Color", "Hurt mobs flash with your color instead of the usual red, with optional sparks",
                Category.VISUALS, false);
    }

    private int currentColor() {
        int a = this.color.a();
        return this.colorMode.index() == 1 ? WorldDraw.chroma(1.5f, 0f, a) : this.color.argb();
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        this.apply(mc, this.currentColor());

        if (!this.sparks.get() || mc.level == null || mc.player == null) {
            return;
        }

        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity living && living.hurtTime == living.hurtDuration - 1 && living.hurtDuration > 0
                    && e.distanceToSqr(mc.player) < 48 * 48) {
                int rgb = this.currentColor() & 0xFFFFFF;
                DustParticleOptions dust = new DustParticleOptions(rgb, 0.9f);
                int n = Math.round(this.sparkCount.get());
                for (int i = 0; i < n; i++) {
                    double x = e.getX() + (java.util.concurrent.ThreadLocalRandom.current().nextDouble() - 0.5) * e.getBbWidth();
                    double y = e.getY() + java.util.concurrent.ThreadLocalRandom.current().nextDouble() * e.getBbHeight();
                    double z = e.getZ() + (java.util.concurrent.ThreadLocalRandom.current().nextDouble() - 0.5) * e.getBbWidth();
                    ModParticles.spawn(dust, x, y, z, 0, 0.05, 0);
                }
            }
        }
    }

    @Override
    protected void onDisable() {
        this.apply(Minecraft.getInstance(), VANILLA);
    }

    @Override
    public void onClientStopping() {
        this.apply(Minecraft.getInstance(), VANILLA);
    }

    private void apply(Minecraft mc, int argb) {
        if (argb == this.applied || mc.gameRenderer == null) {
            return;
        }
        try {
            DynamicTexture texture = ((OverlayTextureAccessor) mc.gameRenderer.overlayTexture()).chromavisuals$texture();
            NativeImage pixels = texture.getPixels();
            if (pixels == null) {
                return;
            }
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 16; x++) {
                    pixels.setPixel(x, y, argb);
                }
            }
            texture.upload();
            this.applied = argb;
        } catch (RuntimeException ignored) {
            // Текстура ещё не создана - попробуем на следующем тике
        }
    }
}
