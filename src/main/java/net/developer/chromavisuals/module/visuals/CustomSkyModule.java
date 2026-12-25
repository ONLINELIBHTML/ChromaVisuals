package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.Level;

import java.util.Random;

/**
 * Своё небо: цвет неба (с сохранением смены дня и ночи), цвет заката, северное сияние,
 * дополнительные мерцающие звёзды и мягкое свечение у горизонта ночью.
 * Всё рисуется "за" ландшафтом, поэтому горы и постройки его закрывают.
 */
public class CustomSkyModule extends Module {

    public static CustomSkyModule INSTANCE;

    private final BooleanSetting customColor = register(new BooleanSetting("Custom Sky Color",
            "Tint the sky with your color; day and night brightness are kept", true));
    private final ColorSetting skyColor = register(new ColorSetting("Sky Color", "Color of the sky", 96, 140, 255, 255));
    private final BooleanSetting twilight = register(new BooleanSetting("Studio Sunset","Shift the horizon through the Studio gradient",false));
    private final BooleanSetting customSunset = register(new BooleanSetting("Custom Sunset", "Your own sunrise and sunset color", false));
    private final ColorSetting sunsetColor = register(new ColorSetting("Sunset Color", "Sunrise and sunset glow", 255, 110, 150, 200));
    private final BooleanSetting aurora = register(new BooleanSetting("Aurora", "Northern lights at night", true));
    private final ColorSetting auroraA = register(new ColorSetting("Aurora Color 1", "Lower color of the aurora", 60, 255, 160, 255));
    private final ColorSetting auroraB = register(new ColorSetting("Aurora Color 2", "Upper color of the aurora", 150, 90, 255, 255));
    private final NumberSetting auroraStrength = register(new NumberSetting("Aurora Strength", "How bright the aurora is", 10, 100, 5, 55, "%"));
    private final BooleanSetting stars = register(new BooleanSetting("Extra Stars", "More stars that softly twinkle", true));
    private final NumberSetting starCount = register(new NumberSetting("Star Count", "How many extra stars", 100, 2000, 50, 700, ""));
    private final BooleanSetting horizonGlow = register(new BooleanSetting("Night Horizon Glow", "A soft colored glow near the horizon at night", true));
    private final ColorSetting horizonColor = register(new ColorSetting("Horizon Color", "Color of the night glow", 90, 70, 200, 255));

    private float[] starDirs = new float[0];
    private int starSeedCount = -1;

    public CustomSkyModule() {
        super("Custom Sky", "Custom sky, sunsets and auroras", Category.VISUALS, false);
        INSTANCE = this;
        WorldDraw.addSky(this::renderWorld);
    }

    /** Вызывается миксином после того, как игра посчитала цвета неба на кадр. */
    public void adjust(SkyRenderState state) {
        if (!this.isEnabled() || !this.overworld()) {
            return;
        }
        if (this.customColor.get()) {
            int vanilla = state.skyColor;
            float bright = Math.max(ARGB.red(vanilla), Math.max(ARGB.green(vanilla), ARGB.blue(vanilla))) / 255f;
            int c = this.skyColor.argb();
            float max = Math.max(1, Math.max(ARGB.red(c), Math.max(ARGB.green(c), ARGB.blue(c)))) / 255f;
            state.skyColor = ARGB.color(ARGB.alpha(vanilla), ARGB.scaleRGB(c, Math.min(2f, bright / max)));
        }
        if ((twilight.get() || this.customSunset.get()) && ARGB.alpha(state.sunriseAndSunsetColor) > 0) {
            int a = Math.min(ARGB.alpha(state.sunriseAndSunsetColor), this.sunsetColor.a());
            int tint=twilight.get()?NeonStudioModule.spectrum(ARGB.alpha(state.sunriseAndSunsetColor)/255f):this.sunsetColor.argb();
            state.sunriseAndSunsetColor = ARGB.color(a,tint);
        }
    }

    private boolean overworld() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension() == Level.OVERWORLD;
    }

    private float night(Minecraft mc, float partial) {
        float t = (mc.level.getDefaultClockTime() % 24000L) / 24000f;
        float day = 0.5f + 0.75f * (float) Math.cos((t - 0.25f) * 2.0 * Math.PI);
        float n = 1f - Math.max(0f, Math.min(1f, day));
        return n * (1f - mc.level.getRainLevel(partial));
    }

    private void renderWorld(WorldDraw.Frame f) {
        if (!this.isEnabled() || !this.overworld()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float night = this.night(mc, f.partial);
        if (night <= 0.02f) {
            return;
        }

        float radius = 64f;
        VertexConsumer vc = f.glow();
        PoseStack.Pose pose = f.pose;
        float time = (System.currentTimeMillis() % 3_600_000L) / 1000f;

        if (this.horizonGlow.get()) {
            this.drawHorizon(vc, pose, radius, night);
        }
        if (this.stars.get()) {
            this.drawStars(vc, pose, radius, night, time);
        }
        if (this.aurora.get()) {
            this.drawAurora(vc, pose, radius, night, time);
        }
    }

    private void drawHorizon(VertexConsumer vc, PoseStack.Pose pose, float r, float night) {
        int seg = 48;
        int base = this.horizonColor.argb();
        int bottom = ARGB.color(Math.round(90 * night), base);
        int top = ARGB.color(0, base);
        float y0 = -r * 0.05f;
        float y1 = r * 0.35f;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg;
            double a1 = Math.PI * 2 * (i + 1) / seg;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r;
            float x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            vc.addVertex(pose, x0, y0, z0).setColor(bottom);
            vc.addVertex(pose, x1, y0, z1).setColor(bottom);
            vc.addVertex(pose, x1, y1, z1).setColor(top);
            vc.addVertex(pose, x0, y1, z0).setColor(top);
        }
    }

    private void drawStars(VertexConsumer vc, PoseStack.Pose pose, float r, float night, float time) {
        int count = Math.round(this.starCount.get());
        if (count != this.starSeedCount) {
            this.starSeedCount = count;
            this.starDirs = new float[count * 4];
            Random rnd = new Random(1337);
            for (int i = 0; i < count; i++) {
                double y = 0.08 + rnd.nextDouble() * 0.92;
                double a = rnd.nextDouble() * Math.PI * 2;
                double h = Math.sqrt(1 - y * y);
                this.starDirs[i * 4] = (float) (Math.cos(a) * h);
                this.starDirs[i * 4 + 1] = (float) y;
                this.starDirs[i * 4 + 2] = (float) (Math.sin(a) * h);
                this.starDirs[i * 4 + 3] = rnd.nextFloat();
            }
        }

        count=Math.min(count,256<<NeonStudioModule.detailLevel());
        for (int i = 0; i < count; i++) {
            float dx = this.starDirs[i * 4], dy = this.starDirs[i * 4 + 1], dz = this.starDirs[i * 4 + 2];
            float seed = this.starDirs[i * 4 + 3];
            float twinkle = 0.55f + 0.45f * (float) Math.sin(time * (1.5f + seed * 3f) + seed * 40f);
            int alpha = Math.round(255 * night * twinkle * (0.4f + 0.6f * seed));
            if (alpha < 6) {
                continue;
            }
            float size = r * (0.0012f + seed * 0.0018f);
            float cx = dx * r, cy = dy * r, cz = dz * r;
            // Два вектора, перпендикулярных направлению на звезду
            float ux, uy, uz;
            if (Math.abs(dy) < 0.95f) {
                ux = dz; uy = 0; uz = -dx;
            } else {
                ux = 1; uy = 0; uz = 0;
            }
            float ul = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul; uy /= ul; uz /= ul;
            float vx = dy * uz - dz * uy, vy = dz * ux - dx * uz, vz = dx * uy - dy * ux;
            int col = seed > 0.85f ? ARGB.color(alpha, 0xFFD8C8) : (seed < 0.15f ? ARGB.color(alpha, 0xC8D8FF) : ARGB.color(alpha, 0xFFFFFF));
            vc.addVertex(pose, cx - ux * size - vx * size, cy - uy * size - vy * size, cz - uz * size - vz * size).setColor(col);
            vc.addVertex(pose, cx + ux * size - vx * size, cy + uy * size - vy * size, cz + uz * size - vz * size).setColor(col);
            vc.addVertex(pose, cx + ux * size + vx * size, cy + uy * size + vy * size, cz + uz * size + vz * size).setColor(col);
            vc.addVertex(pose, cx - ux * size + vx * size, cy - uy * size + vy * size, cz - uz * size + vz * size).setColor(col);
        }
    }

    private void drawAurora(VertexConsumer vc, PoseStack.Pose pose, float r, float night, float time) {
        float strength = this.auroraStrength.get() / 100f * night;
        int ca = this.auroraA.argb();
        int cb = this.auroraB.argb();
        int bands = 1+NeonStudioModule.detailLevel();
        int seg = 24*bands;
        for (int b = 0; b < bands; b++) {
            float phase = b * 1.7f;
            float dist = r * (0.75f + b * 0.08f);
            for (int i = 0; i < seg; i++) {
                float u0 = (float) i / seg, u1 = (float) (i + 1) / seg;
                // Полоса тянется по северной стороне неба (−Z), изгибаясь волной
                double a0 = Math.PI * (0.15 + 0.7 * u0);
                double a1 = Math.PI * (0.15 + 0.7 * u1);
                float w0 = (float) Math.sin(u0 * 9 + time * 0.35f + phase) * 0.08f;
                float w1 = (float) Math.sin(u1 * 9 + time * 0.35f + phase) * 0.08f;
                float x0 = (float) Math.cos(a0) * dist, z0 = -(float) Math.sin(a0) * dist * (1f + w0);
                float x1 = (float) Math.cos(a1) * dist, z1 = -(float) Math.sin(a1) * dist * (1f + w1);
                float base0 = dist * (0.34f + 0.06f * (float) Math.sin(u0 * 5 + time * 0.2f + phase));
                float base1 = dist * (0.34f + 0.06f * (float) Math.sin(u1 * 5 + time * 0.2f + phase));
                float h0 = dist * (0.3f + 0.22f * (0.5f + 0.5f * (float) Math.sin(u0 * 13 - time * 0.6f + phase)));
                float h1 = dist * (0.3f + 0.22f * (0.5f + 0.5f * (float) Math.sin(u1 * 13 - time * 0.6f + phase)));
                float edge0 = (float) Math.sin(Math.PI * u0);
                float edge1 = (float) Math.sin(Math.PI * u1);
                float flick0 = 0.6f + 0.4f * (float) Math.sin(u0 * 31 + time * 1.3f + phase);
                float flick1 = 0.6f + 0.4f * (float) Math.sin(u1 * 31 + time * 1.3f + phase);
                int lo0 = ARGB.color(Math.round(255 * strength * edge0 * flick0), ca);
                int lo1 = ARGB.color(Math.round(255 * strength * edge1 * flick1), ca);
                int hi0 = ARGB.color(0, cb);
                int hi1 = ARGB.color(0, cb);
                int mid0 = ARGB.color(Math.round(170 * strength * edge0 * flick0), cb);
                int mid1 = ARGB.color(Math.round(170 * strength * edge1 * flick1), cb);
                // нижняя половина: цвет 1 → цвет 2
                vc.addVertex(pose, x0, base0, z0).setColor(lo0);
                vc.addVertex(pose, x1, base1, z1).setColor(lo1);
                vc.addVertex(pose, x1, base1 + h1 * 0.5f, z1).setColor(mid1);
                vc.addVertex(pose, x0, base0 + h0 * 0.5f, z0).setColor(mid0);
                // верхняя половина: цвет 2 → прозрачный
                vc.addVertex(pose, x0, base0 + h0 * 0.5f, z0).setColor(mid0);
                vc.addVertex(pose, x1, base1 + h1 * 0.5f, z1).setColor(mid1);
                vc.addVertex(pose, x1, base1 + h1, z1).setColor(hi1);
                vc.addVertex(pose, x0, base0 + h0, z0).setColor(hi0);
            }
        }
    }
}
