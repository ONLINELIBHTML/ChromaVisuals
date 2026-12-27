package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.AtmosphereColor;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.Level;

/**
 * Своё небо: цвет неба (с сохранением смены дня и ночи), цвет заката, северное сияние,
 * дополнительные мерцающие звёзды и мягкое свечение у горизонта ночью.
 * Всё рисуется "за" ландшафтом, поэтому горы и постройки его закрывают.
 */
public class CustomSkyModule extends Module {

    public static CustomSkyModule INSTANCE;

    private final BooleanSetting customColor = register(new BooleanSetting("Custom Sky Color",
            "Tint the sky with your color; day and night brightness are kept", true));
    private final ColorSetting skyColor = register(new ColorSetting("Sky Color", "Sky tint; opacity blends with the original sky", 96, 140, 255, 255));
    private final BooleanSetting twilight = register(new BooleanSetting("Studio Sunset","Shift the horizon through the Studio gradient",false));
    private final BooleanSetting customSunset = register(new BooleanSetting("Custom Sunset", "Your own sunrise and sunset color", false));
    private final ColorSetting sunsetColor = register(new ColorSetting("Sunset Color", "Sunrise and sunset glow", 255, 110, 150, 200));
    private final BooleanSetting aurora = register(new BooleanSetting("Aurora", "Northern lights at night", true));
    private final ColorSetting auroraA = register(new ColorSetting("Aurora Color 1", "Color and opacity of the lower aurora", 60, 255, 160, 255));
    private final ColorSetting auroraB = register(new ColorSetting("Aurora Color 2", "Color and opacity of the upper aurora", 150, 90, 255, 255));
    private final NumberSetting auroraStrength = register(new NumberSetting("Aurora Strength", "How bright the aurora is", 10, 100, 5, 55, "%"));
    private final BooleanSetting stars = register(new BooleanSetting("Extra Stars", "More stars that softly twinkle", true));
    private final NumberSetting starCount = register(new NumberSetting("Star Count", "How many extra stars", 100, 2000, 50, 700, ""));
    private final BooleanSetting horizonGlow = register(new BooleanSetting("Night Horizon Glow", "A soft colored glow near the horizon at night", true));
    private final ColorSetting horizonColor = register(new ColorSetting("Horizon Color", "Color and opacity of the night glow", 90, 70, 200, 255));

    private SkyStarField starField;
    private final AuroraCurtains curtains = new AuroraCurtains();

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
        if (this.customColor.get() && this.skyColor.a() > 0) {
            int vanilla = state.skyColor;
            float bright = Math.max(ARGB.red(vanilla), Math.max(ARGB.green(vanilla), ARGB.blue(vanilla))) / 255f;
            int c = this.skyColor.argb();
            float max = Math.max(1, Math.max(ARGB.red(c), Math.max(ARGB.green(c), ARGB.blue(c)))) / 255f;
            int tinted = ARGB.scaleRGB(c, Math.min(2f, bright / max));
            state.skyColor = AtmosphereColor.tint(vanilla, tinted, this.skyColor.a());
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
        boolean horizonVisible = horizonGlow.get() && horizonColor.a() != 0;
        boolean auroraVisible = aurora.get() && (auroraA.a() != 0 || auroraB.a() != 0);
        if (night <= 0.02f || (!horizonVisible && !stars.get() && !auroraVisible)) {
            return;
        }

        float radius = 64f;
        VertexConsumer vc = f.skyGlow();
        PoseStack.Pose pose = f.pose;
        int tier = Math.max(0, Math.min(2, NeonStudioModule.detailLevel()));
        // A monotonic master cycle. The integer harmonics in both effects make its wrap invisible.
        float phase = (float)(Math.floorMod(System.nanoTime(), 64_000_000_000L) *
                (2 * Math.PI / 64_000_000_000L));

        if (horizonVisible) {
            this.drawHorizon(vc, pose, radius, night);
        }
        if (this.stars.get()) {
            if (starField == null) starField = new SkyStarField();
            starField.render(vc, pose, radius, night, phase, Math.round(starCount.get()), tier);
        }
        if (auroraVisible) {
            curtains.render(vc, pose, radius, auroraStrength.get() * 0.01f * night,
                    phase, auroraA.argb(), auroraB.argb(), tier);
        }
    }

    // Keep the original 48-sided upper band. Precompute the same ring coordinates once;
    // both halves reuse them and share the existing depth-tested sky buffer and render pass.
    private static final int HORIZON_SEGMENTS = 48;
    private static final float[] HORIZON_X = new float[HORIZON_SEGMENTS + 1];
    private static final float[] HORIZON_Z = new float[HORIZON_SEGMENTS + 1];
    static {
        for (int i = 0; i <= HORIZON_SEGMENTS; i++) {
            double a = Math.PI * 2 * i / HORIZON_SEGMENTS;
            HORIZON_X[i] = (float)Math.cos(a);
            HORIZON_Z[i] = (float)Math.sin(a);
        }
    }

    private void drawHorizon(VertexConsumer vc, PoseStack.Pose pose, float r, float night) {
        int base = this.horizonColor.argb();
        int peak = ARGB.color(Math.round(90 * night * (horizonColor.a() / 255f)), base);
        int clear = ARGB.color(0, base);
        // The old band stopped at peak brightness just below eye level. From an elevated
        // camera it ended in a hard stripe. Extend downwards only; keep the upper pixels.
        float low = -r * 0.21f, crest = -r * 0.05f, top = r * 0.35f;
        for (int i = 0; i < HORIZON_SEGMENTS; i++) {
            float x0 = HORIZON_X[i] * r, z0 = HORIZON_Z[i] * r;
            float x1 = HORIZON_X[i + 1] * r, z1 = HORIZON_Z[i + 1] * r;
            vc.addVertex(pose, x0, crest, z0).setColor(peak);
            vc.addVertex(pose, x1, crest, z1).setColor(peak);
            vc.addVertex(pose, x1, top, z1).setColor(clear);
            vc.addVertex(pose, x0, top, z0).setColor(clear);
            vc.addVertex(pose, x0, low, z0).setColor(clear);
            vc.addVertex(pose, x1, low, z1).setColor(clear);
            vc.addVertex(pose, x1, crest, z1).setColor(peak);
            vc.addVertex(pose, x0, crest, z0).setColor(peak);
        }
    }
}
