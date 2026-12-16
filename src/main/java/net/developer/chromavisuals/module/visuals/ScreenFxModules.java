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
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Эффекты поверх экрана. */
public final class ScreenFxModules {

    private static final Random RANDOM = new Random();

    private ScreenFxModules() {
    }

    private static void circle(GuiGraphicsExtractor g, float cx, float cy, float r, int color) {
        int ir = Math.max(1, Math.round(r));
        UiTheme.rrect(g, Math.round(cx) - ir, Math.round(cy) - ir, ir * 2, ir * 2, ir, color);
    }

    /** Блик от солнца, когда вы смотрите на него. */
    public static final class LensFlareModule extends Module {
        private final NumberSetting strength = register(new NumberSetting("Strength", "How bright the flare is", 0.1f, 1.0f, 0.05f, 0.6f, ""));
        private final double[] proj = new double[3];
        private float visible;
        private int checkTimer;
        private boolean blocked;

        public LensFlareModule() {
            super("Lens Flare", "A soft camera flare when you look at the sun", Category.VISUALS, false);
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
                return;
            }
            float partial = delta.getGameTimeDeltaPartialTick(true);
            Vec3 sun = sunDirection(level, partial);
            float target = 0f;
            float sx = 0;
            float sy = 0;
            boolean rain = ((LevelWeatherAccessor) level).chromavisuals$rainLevel() > 0.3f;
            if (sun.y > -0.05 && !rain && !p.isUnderWater() && WorldProjector.begin(mc)) {
                Vec3 eye = p.getEyePosition(partial);
                if (WorldProjector.project(eye.x + sun.x * 200, eye.y + sun.y * 200, eye.z + sun.z * 200, this.proj)) {
                    sx = (float) this.proj[0];
                    sy = (float) this.proj[1];
                    float w = g.guiWidth();
                    float h = g.guiHeight();
                    float dx = (sx - w / 2f) / (w / 2f);
                    float dy = (sy - h / 2f) / (h / 2f);
                    float off = (float) Math.sqrt(dx * dx + dy * dy);
                    if (--this.checkTimer <= 0) {
                        this.checkTimer = 5;
                        HitResult hit = level.clip(new ClipContext(eye, eye.add(sun.scale(160)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
                        this.blocked = hit.getType() != HitResult.Type.MISS;
                    }
                    if (!this.blocked && off < 1.4f) {
                        target = Mth.clamp(1.2f - off, 0f, 1f) * (float) Mth.clamp(sun.y * 6 + 0.3, 0, 1);
                    }
                }
            }
            this.visible += (target - this.visible) * 0.15f;
            if (this.visible < 0.01f || target == 0f && this.visible < 0.05f) {
                return;
            }
            float a = this.visible * this.strength.get();
            float cx = g.guiWidth() / 2f;
            float cy = g.guiHeight() / 2f;
            // свечение вокруг солнца
            for (int i = 4; i >= 1; i--) {
                circle(g, sx, sy, 10 * i, UiTheme.withAlpha(0xFFFFF2C8, a * 0.12f));
            }
            // кружки вдоль линии солнце - центр экрана
            float[] pos = {0.35f, 0.7f, 1.15f, 1.45f, 1.9f};
            float[] size = {6, 14, 4, 22, 10};
            int[] col = {0xFFFFE6A0, 0xFF9FD8FF, 0xFFFFFFFF, 0xFFB7A6FF, 0xFF9FFFC8};
            for (int i = 0; i < pos.length; i++) {
                float px = sx + (cx - sx) * pos[i];
                float py = sy + (cy - sy) * pos[i];
                circle(g, px, py, size[i], UiTheme.withAlpha(col[i], a * 0.22f));
            }
            // лёгкая засветка всего экрана
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), UiTheme.withAlpha(0xFFFFF4D6, a * 0.08f));
        }
    }

    /** Линии скорости по краям экрана при быстром движении. */
    public static final class SpeedLinesModule extends Module {
        private final NumberSetting minSpeed = register(new NumberSetting("Min Speed", "Speed in blocks per second where lines appear", 5f, 60f, 1f, 18f, " b/s"));
        private final ColorSetting color = register(new ColorSetting("Color", "Line color", 255, 255, 255, 160));
        private final float[] angle = new float[48];
        private final float[] phase = new float[48];
        private float intensity;

        public SpeedLinesModule() {
            super("Speed Lines", "Anime style speed lines when you move very fast", Category.VISUALS, false);
            for (int i = 0; i < this.angle.length; i++) {
                this.angle[i] = RANDOM.nextFloat() * Mth.TWO_PI;
                this.phase[i] = RANDOM.nextFloat();
            }
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.options.hideGui) {
                return;
            }
            double speed = p.getDeltaMovement().length() * 20.0;
            float target = (float) Mth.clamp((speed - this.minSpeed.get()) / this.minSpeed.get(), 0, 1);
            this.intensity += (target - this.intensity) * 0.1f;
            if (this.intensity < 0.02f) {
                return;
            }
            float cx = g.guiWidth() / 2f;
            float cy = g.guiHeight() / 2f;
            float maxR = (float) Math.hypot(cx, cy);
            long now = System.currentTimeMillis();
            for (int i = 0; i < this.angle.length; i++) {
                float t = (this.phase[i] + now / 450f) % 1f;
                if (t < 0.02f) {
                    this.angle[i] = RANDOM.nextFloat() * Mth.TWO_PI;
                }
                float r1 = maxR * (0.55f + t * 0.5f);
                float len = maxR * 0.25f * this.intensity;
                float ca = Mth.cos(this.angle[i]);
                float sa = Mth.sin(this.angle[i]);
                int steps = 8;
                for (int s = 0; s < steps; s++) {
                    float r = r1 + len * s / steps;
                    int x = Math.round(cx + ca * r);
                    int y = Math.round(cy + sa * r);
                    g.fill(x, y, x + 1, y + 1, UiTheme.withAlpha(this.color.argb(), this.intensity * (s + 1) / steps * ((this.color.argb() >>> 24) / 255f)));
                }
            }
        }
    }

    /** Капли дождя на экране, когда вы стоите под дождём. */
    public static final class RainOnScreenModule extends Module {
        private final NumberSetting amount = register(new NumberSetting("Amount", "How many drops", 5, 80, 1, 30, ""));
        private final List<float[]> drops = new ArrayList<>();

        public RainOnScreenModule() {
            super("Rain on Screen", "Water drops run down the screen while you stand in the rain", Category.VISUALS, false);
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

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) {
                this.drops.clear();
                return;
            }
            if (mc.options.getCameraType().isFirstPerson() && inRain(mc) && this.drops.size() < this.amount.get() && RANDOM.nextInt(3) == 0) {
                // x, y (0..1), размер, скорость, жизнь
                this.drops.add(new float[]{RANDOM.nextFloat(), RANDOM.nextFloat() * 0.8f, 2 + RANDOM.nextFloat() * 3, 0, 1f});
            }
            if (mc.player.isUnderWater()) {
                this.drops.clear();
            }
            for (int i = this.drops.size() - 1; i >= 0; i--) {
                float[] d = this.drops.get(i);
                if (RANDOM.nextInt(30) == 0) {
                    d[3] = 0.004f + RANDOM.nextFloat() * 0.01f;
                }
                d[1] += d[3];
                d[3] *= 0.92f;
                d[4] -= 0.006f;
                if (d[4] <= 0 || d[1] > 1.05f) {
                    this.drops.remove(i);
                }
            }
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (Minecraft.getInstance().options.hideGui) {
                return;
            }
            int w = g.guiWidth();
            int h = g.guiHeight();
            for (float[] d : this.drops) {
                float a = Math.min(1f, d[4] * 2f);
                int x = Math.round(d[0] * w);
                int y = Math.round(d[1] * h);
                int r = Math.round(d[2]);
                UiTheme.rrect(g, x - r, y - r, r * 2, r * 2 + 1, r, UiTheme.withAlpha(0xFFB8D4E8, a * 0.35f));
                g.fill(x - r / 2, y - r / 2, x - r / 2 + 1, y - r / 2 + 1, UiTheme.withAlpha(0xFFFFFFFF, a * 0.7f));
                if (d[3] > 0.003f) {
                    g.fill(x, y - r - 4, x + 1, y - r, UiTheme.withAlpha(0xFFB8D4E8, a * 0.25f));
                }
            }
        }
    }

    /** Чёрные полосы сверху и снизу, как в кино. */
    public static final class CinematicBarsModule extends Module {
        private final NumberSetting size = register(new NumberSetting("Size", "Bar height as a share of the screen", 0.03f, 0.2f, 0.01f, 0.1f, ""));
        private final BooleanSetting thirdPersonOnly = register(new BooleanSetting("Third Person Only", "Show bars only in third person view", false));
        private float shown;

        public CinematicBarsModule() {
            super("Cinematic Bars", "Black bars at the top and bottom for a movie look", Category.VISUALS, false);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            boolean on = mc.player != null && (!this.thirdPersonOnly.get() || !mc.options.getCameraType().isFirstPerson());
            this.shown += ((on ? 1f : 0f) - this.shown) * 0.12f;
            int bar = Math.round(g.guiHeight() * this.size.get() * this.shown);
            if (bar <= 0) {
                return;
            }
            g.fill(0, 0, g.guiWidth(), bar, 0xFF000000);
            g.fill(0, g.guiHeight() - bar, g.guiWidth(), g.guiHeight(), 0xFF000000);
        }
    }
}
