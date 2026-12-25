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

    private final ModeSetting colorMode = register(new ModeSetting("Color Mode",
            "Static color or a rainbow that changes over time", new String[]{"Static", "Chroma"}, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Color of the hurt flash", 120, 80, 255, 180));
    private final BooleanSetting sparks = register(new BooleanSetting("Hit Sparks",
            "Small sparks of the same color fly out of a hurt mob", true));
    private final NumberSetting sparkCount = register(new NumberSetting("Spark Count", "Sparks per hit", 2, 30, 1, 10, ""));

    private DynamicTexture activeTexture;
    private NativeImage activeImage;
    private int[] originalPixels;
    private int appliedColor;
    private boolean colorApplied;

    public HitColorModule() {
        super("Hit Color", "Hurt mobs flash in your color",
                Category.VISUALS, false);
    }

    private int currentColor() {
        int a = this.color.a();
        return this.colorMode.index() == 1 ? WorldDraw.chroma(1.5f, 0f, a) : this.color.argb();
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        int argb = this.currentColor();
        this.apply(mc, argb);

        if (!this.sparks.get() || mc.level == null || mc.player == null) {
            return;
        }

        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity living && living.hurtTime == living.hurtDuration - 1 && living.hurtDuration > 0
                    && e.distanceToSqr(mc.player) < 48 * 48
                    && net.developer.chromavisuals.client.LegitVisibility.canSee(e)) {
                int rgb = argb & 0xFFFFFF;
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
    protected void onDisable() { restore(); }

    @Override
    public void onClientStopping() { restore(); }

    private void apply(Minecraft mc, int argb) {
        if (mc.gameRenderer == null) return;
        try {
            DynamicTexture texture = ((OverlayTextureAccessor) mc.gameRenderer.overlayTexture()).chromavisuals$texture();
            if (texture != activeTexture) {
                restore();
                activeTexture = texture;
            }
            if (texture == null) return;
            NativeImage pixels = texture.getPixels();
            if (pixels == null || pixels.getWidth() < 16 || pixels.getHeight() < 8) return;
            if (activeImage != pixels) {
                activeImage = pixels;
                originalPixels = null;
                colorApplied = false;
            }
            if (colorApplied && appliedColor == argb) return;
            if (originalPixels == null) {
                int[] snapshot = new int[16 * 8];
                for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) {
                    snapshot[y * 16 + x] = pixels.getPixel(x, y);
                }
                originalPixels = snapshot;
            }
            colorApplied = false;
            for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) {
                pixels.setPixel(x, y, argb);
            }
            texture.upload();
            appliedColor = argb;
            colorApplied = true;
        } catch (RuntimeException ignored) {
            // Texture may have been replaced by a resource reload; retry on the next tick.
        }
    }

    private void restore() {
        try {
            if (activeTexture != null && originalPixels != null) {
                NativeImage pixels = activeTexture.getPixels();
                if (pixels != null && pixels == activeImage && pixels.getWidth() >= 16 && pixels.getHeight() >= 8) {
                    for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) {
                        pixels.setPixel(x, y, originalPixels[y * 16 + x]);
                    }
                    activeTexture.upload();
                }
            }
        } catch (RuntimeException ignored) {
            // An already-disposed texture no longer affects the renderer.
        } finally {
            activeTexture = null;
            activeImage = null;
            originalPixels = null;
            colorApplied = false;
        }
    }
}
