package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.mixin.LevelWeatherAccessor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Screen-only cinematic effects. */
public final class ScreenFxModules {
    private static final Random RANDOM = new Random();
    private ScreenFxModules() {}

    private static void circle(GuiGraphicsExtractor g, float cx, float cy, float r, int color) {
        int ir = Math.max(1, Math.round(r));
        UiTheme.rrect(g, Math.round(cx) - ir, Math.round(cy) - ir, ir * 2, ir * 2, ir, color);
    }

    /** Sun glare with real-time interpolation and bounded occlusion updates. */
    public static final class LensFlareModule extends Module {
        private final NumberSetting strength = register(new NumberSetting("Strength", "How bright the flare is", 0.1f, 1.0f, 0.05f, 0.6f, ""));
        private static final float[] GHOST_POS = {0.35f, 0.7f, 1.15f, 1.45f, 1.9f};
        private static final float[] GHOST_SIZE = {6, 14, 4, 22, 10};
        private static final int[] GHOST_COLOR = {0xFFFFE6A0, 0xFF9FD8FF, 0xFFFFFFFF, 0xFFB7A6FF, 0xFF9FFFC8};
        private final double[] proj = new double[3];
        private final ScreenFxPolish.Clock clock = new ScreenFxPolish.Clock();
        private LocalPlayer owner;
        private Object world;
        private float visible, lastX, lastY;
        private long lastCheck;
        private boolean checked, blocked;

        public LensFlareModule() {
            super("Lens Flare", "Flare when looking at the sun", Category.VISUALS, false);
        }

        private static Vec3 sunDirection(ClientLevel level, float partial) {
            double t = level.getDefaultClockTime() + partial;
            double c = Mth.frac(t / 24000.0 - 0.25);
            c = (c * 2.0 + 0.5 - Math.cos(c * Math.PI) / 2.0) / 3.0;
            double phi = c * Math.PI * 2.0;
            return new Vec3(-Math.sin(phi), Math.cos(phi), 0);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || mc.options.hideGui || level.dimension() != Level.OVERWORLD) {
                reset(); return;
            }
            if (owner != p || world != level) {
                reset(); owner = p; world = level;
            }
            int w = g.guiWidth(), h = g.guiHeight();
            if (w <= 0 || h <= 0) return;
            long now = System.nanoTime();
            float dt = clock.step(now);
            float partial = delta.getGameTimeDeltaPartialTick(true);
            Vec3 sun = sunDirection(level, partial);
            float target = 0f;
            boolean projected = false;
            boolean rain = ((LevelWeatherAccessor) level).chromavisuals$rainLevel() > 0.3f;
            if (sun.y > -0.05 && !rain && !p.isUnderWater() && WorldProjector.begin(mc)) {
                Vec3 eye = p.getEyePosition(partial);
                if (WorldProjector.project(eye.x + sun.x * 200, eye.y + sun.y * 200, eye.z + sun.z * 200, this.proj)) {
                    float sx = (float)proj[0], sy = (float)proj[1];
                    float dx = (sx - w / 2f) / (w / 2f);
                    float dy = (sy - h / 2f) / (h / 2f);
                    float off = (float)Math.sqrt(dx * dx + dy * dy);
                    if (off < 1.4f && Float.isFinite(off)) {
                        projected = true;
                        lastX = sx / w; lastY = sy / h;
                        if (!checked || now - lastCheck >= 120_000_000L) {
                            checked = true;
                            lastCheck = now;
                            HitResult hit = level.clip(new ClipContext(eye, eye.add(sun.scale(160)),
                                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
                            blocked = hit.getType() != HitResult.Type.MISS;
                        }
                        if (!blocked) {
                            target = Mth.clamp(1.2f - off, 0f, 1f) * (float)Mth.clamp(sun.y * 6 + 0.3, 0, 1);
                        }
                    }
                }
            }
            if (!projected) checked = false;
            visible = ScreenFxPolish.approach(visible, target, dt, target > visible ? 9 : 7);
            if (visible < 0.01f) { visible = 0; return; }
            float a = visible * strength.get();
            // When projection is briefly lost, fade at the last valid position, never at (0,0).
            float sx = lastX * w, sy = lastY * h;
            float cx = w / 2f, cy = h / 2f;
            for (int i = 4; i >= 1; i--) {
                circle(g, sx, sy, 10 * i, UiTheme.withAlpha(0xFFFFF2C8, a * 0.12f));
            }
            for (int i = 0; i < GHOST_POS.length; i++) {
                float px = sx + (cx - sx) * GHOST_POS[i];
                float py = sy + (cy - sy) * GHOST_POS[i];
                circle(g, px, py, GHOST_SIZE[i], UiTheme.withAlpha(GHOST_COLOR[i], a * 0.22f));
            }
            g.fill(0, 0, w, h, UiTheme.withAlpha(0xFFFFF4D6, a * 0.08f));
        }

        @Override
        protected void onDisable() { reset(); }

        private void reset() {
            owner = null; world = null; visible = 0; checked = blocked = false;
            clock.clear();
        }
    }

    /** Soft radial streaks; phases are stable and derived from a monotonic short cycle. */
    public static final class SpeedLinesModule extends Module {
        private final NumberSetting minSpeed = register(new NumberSetting("Min Speed", "Speed in blocks per second where lines appear", 5f, 60f, 1f, 18f, " b/s"));
        private final ColorSetting color = register(new ColorSetting("Color", "Line color", 255, 255, 255, 160));
        private final BooleanSetting calmMotion = register(new BooleanSetting("Calm Motion", "Reduced motion: fewer, slower streaks at the edges", false));
        private final float[] angle = new float[48], phase = new float[48], cos = new float[48], sin = new float[48];
        private final ScreenFxPolish.Clock clock = new ScreenFxPolish.Clock();
        private LocalPlayer owner;
        private Object world;
        private float intensity;

        public SpeedLinesModule() {
            super("Speed Lines", "Speed lines when moving fast", Category.VISUALS, false);
            Random layout = new Random(26015);
            for (int i = 0; i < angle.length; i++) {
                angle[i] = (i + 0.25f + 0.5f * layout.nextFloat()) * Mth.TWO_PI / angle.length;
                phase[i] = layout.nextFloat();
                cos[i] = Mth.cos(angle[i]);
                sin[i] = Mth.sin(angle[i]);
            }
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null || mc.options.hideGui) { reset(); return; }
            if (p != owner || mc.level != world) {
                reset(); owner = p; world = mc.level;
            }
            long now = System.nanoTime();
            float dt = clock.step(now);
            double speed = p.getDeltaMovement().length() * 20.0;
            if (!Double.isFinite(speed)) { intensity = 0; return; }
            float target = (float)Mth.clamp((speed - minSpeed.get()) / minSpeed.get(), 0, 1);
            intensity = ScreenFxPolish.approach(intensity, target, dt, target > intensity ? 7 : 5);
            if (intensity < 0.02f) return;
            float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
            if (cx <= 0 || cy <= 0) return;
            boolean calm = calmMotion.get();
            long period = calm ? 1_150_000_000L : 720_000_000L;
            float cycle = Math.floorMod(now, period) / (float)period;
            int tier = ScreenFxPolish.tier();
            int step = calm || tier == 0 ? 3 : tier == 1 ? 2 : 1;
            int base = color.argb();
            for (int i = 0; i < angle.length; i += step) {
                float t = phase[i] + cycle;
                if (t >= 1) t -= 1;
                float a = intensity * ScreenFxPolish.smooth(t / 0.18f)
                        * (1 - ScreenFxPolish.smooth((t - 0.70f) / 0.30f)) * (calm ? 0.54f : 1);
                if (a < 0.015f) continue;
                float dx = cos[i], dy = sin[i];
                float edge = Math.min(cx / Math.max(0.0001f, Math.abs(dx)),
                        cy / Math.max(0.0001f, Math.abs(dy)));
                float r = edge * (calm ? 0.62f + 0.38f * t : 0.45f + 0.55f * t);
                float len = Math.min(edge - r, edge * (0.11f + 0.12f * intensity)
                        * (0.68f + 0.32f * phase[i]) * (calm ? 0.64f : 1));
                ScreenFxPolish.streak(g, cx + dx * r, cy + dy * r, angle[i], len,
                        calm ? 0.65f : 0.65f + intensity * 0.42f, UiTheme.withAlpha(base, a), !calm && tier > 0);
            }
        }

        @Override
        protected void onDisable() { reset(); }

        private void reset() {
            owner = null; world = null; intensity = 0; clock.clear();
        }
    }

    /** Interpolated droplets with a reusable shaded mask instead of many small fills per drop. */
    public static final class RainOnScreenModule extends Module {
        private final NumberSetting amount = register(new NumberSetting("Amount", "How many drops", 5, 80, 1, 30, ""));
        private final List<float[]> drops = new ArrayList<>();
        private static final Identifier DROP = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/rain_drop");
        private static final int W = 16, H = 24;
        private static DynamicTexture drop;
        private LocalPlayer owner;
        private Object world;

        public RainOnScreenModule() {
            super("Rain on Screen", "Raindrops on the screen", Category.VISUALS, false);
        }

        private static boolean inRain(Minecraft mc) {
            ClientLevel level = mc.level;
            LocalPlayer p = mc.player;
            if (level == null || p == null || ((LevelWeatherAccessor) level).chromavisuals$rainLevel() < 0.2f) {
                return false;
            }
            BlockPos pos = BlockPos.containing(p.getEyePosition());
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY()
                    && level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel()) == net.minecraft.world.level.biome.Biome.Precipitation.RAIN;
        }

        private static boolean ensureDrop() {
            if (drop != null) return true;
            drop = ScreenFxPolish.mask(DROP, W, H, (x, y) -> {
                float nx = (x - (W - 1) * 0.5f) / 6.8f;
                float ny = (y - (H - 1) * 0.5f) / 10.5f;
                float d = (float)Math.sqrt(nx * nx + ny * ny);
                float coverage = 1 - ScreenFxPolish.smooth((d - 0.86f) / 0.14f);
                if (coverage <= 0) return 0;
                float rim = ScreenFxPolish.smooth((d - 0.51f) / 0.37f);
                float sx = nx + 0.28f, sy = ny + 0.36f;
                float glint = (float)Math.exp(-sx * sx / 0.045f - sy * sy / 0.055f);
                int tint = UiTheme.lerpColor(0xFF91BDD8, 0xFFFFFFFF, glint);
                int alpha = Math.min(255, Math.round(coverage * (23 + 91 * rim + 151 * glint)));
                return (alpha << 24) | (tint & 0xFFFFFF);
            });
            return drop != null;
        }

        private int cap() {
            int tier = ScreenFxPolish.tier();
            return Math.min(Math.round(amount.get()), tier == 0 ? 18 : tier == 1 ? 38 : 80);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) { reset(); return; }
            if (mc.player != owner || mc.level != world) {
                reset(); owner = mc.player; world = mc.level;
            }
            if (mc.player.isUnderWater() || !mc.options.getCameraType().isFirstPerson()) {
                drops.clear(); return;
            }
            int cap = cap();
            while (drops.size() > cap) drops.remove(0);
            if (drops.size() < cap && RANDOM.nextInt(3) == 0 && inRain(mc)) {
                float y = RANDOM.nextFloat() * 0.8f;
                // x, y, size, speed, life, previous y.
                drops.add(new float[]{RANDOM.nextFloat(), y, 2 + RANDOM.nextFloat() * 3, 0, 1f, y});
            }
            for (int i = drops.size() - 1; i >= 0; i--) {
                float[] d = drops.get(i);
                d[5] = d[1];
                if (RANDOM.nextInt(30) == 0) d[3] = 0.004f + RANDOM.nextFloat() * 0.01f;
                d[1] += d[3];
                d[3] *= 0.92f;
                d[4] -= 0.006f;
                if (d[4] <= 0 || d[1] > 1.05f) drops.remove(i);
            }
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.player != owner || mc.level != world || drops.isEmpty()
                    || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson() || !ensureDrop()) return;
            int w = g.guiWidth(), h = g.guiHeight();
            float partial = ScreenFxPolish.clamp(delta.getGameTimeDeltaPartialTick(false));
            int count = Math.min(drops.size(), cap());
            for (int i = 0; i < count; i++) {
                float[] d = drops.get(i);
                float a = Math.min(1f, d[4] * 2f);
                int x = Math.round(d[0] * w);
                int y = Math.round((d[5] + (d[1] - d[5]) * partial) * h);
                int width = Math.max(2, Math.round(d[2] * 2));
                int height = Math.round(width * (1.18f + Math.min(0.65f, d[3] * 45)));
                if (d[3] > 0.003f) {
                    g.fillGradient(x, y - height / 2 - 5, x + 1, y - height / 2,
                            0x00B8D4E8, UiTheme.withAlpha(0xFFB8D4E8, a * 0.26f));
                }
                g.blit(RenderPipelines.GUI_TEXTURED, DROP, x - width / 2, y - height / 2,
                        0f, 0f, width, height, W, H, W, H, UiTheme.withAlpha(0xFFFFFFFF, a));
            }
        }

        @Override
        protected void onDisable() { reset(); }

        private void reset() {
            owner = null; world = null; drops.clear();
        }
    }

    /** Cinematic bars use the same time constant at every frame rate. */
    public static final class CinematicBarsModule extends Module {
        private final NumberSetting size = register(new NumberSetting("Size", "Bar height as a share of the screen", 0.03f, 0.2f, 0.01f, 0.1f, ""));
        private final BooleanSetting thirdPersonOnly = register(new BooleanSetting("Third Person Only", "Show bars only in third person view", false));
        private final ScreenFxPolish.Clock clock = new ScreenFxPolish.Clock();
        private float shown;

        public CinematicBarsModule() {
            super("Cinematic Bars", "Black movie bars", Category.VISUALS, false);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) { shown = 0; clock.clear(); return; }
            boolean on = !this.thirdPersonOnly.get() || !mc.options.getCameraType().isFirstPerson();
            shown = ScreenFxPolish.approach(shown, on ? 1 : 0, clock.step(System.nanoTime()), 7.7f);
            int bar = Math.round(g.guiHeight() * this.size.get() * shown);
            if (bar <= 0) return;
            g.fill(0, 0, g.guiWidth(), bar, 0xFF000000);
            g.fill(0, g.guiHeight() - bar, g.guiWidth(), g.guiHeight(), 0xFF000000);
        }

        @Override
        protected void onDisable() { shown = 0; clock.clear(); }
    }
}
