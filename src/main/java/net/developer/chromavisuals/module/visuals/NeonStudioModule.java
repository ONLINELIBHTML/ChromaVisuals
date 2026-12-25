package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.module.effects.OptimizationModule;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.pvp.CombatTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class NeonStudioModule extends Module {
    private static NeonStudioModule instance;

    public static NeonStudioModule get() { return instance; }
    private final ModeSetting palette = register(new ModeSetting("Neon Palette", "Colors for glass, rings and sparks",
            new String[]{"Aurora", "Ember", "Glacier", "Orchid", "By Server"}, 0));
    private final ModeSetting quality = register(new ModeSetting("Neon Detail", "Auto adjusts geometry to FPS",
            new String[]{"Auto", "Eco", "Balanced", "Ultra"}, 0));
    private final BooleanSetting glass = register(new BooleanSetting("Neon Glass", "Tint the default theme and synced glass HUD", true));
    private final BooleanSetting motion = register(new BooleanSetting("Color Flow", "Slowly shift the accent between two colors", true));
    private final BooleanSetting jumps = register(new BooleanSetting("Jump Halo", "Expanding light rings at takeoff", true));
    private final BooleanSetting hits = register(new BooleanSetting("Impact Sparks", "Crystal sparks on attack", true));
    private final NumberSetting light = register(new NumberSetting("World Glow", "Brightness of rings and sparks", 0, 100, 5, 75, "%"));

    private static final int STEPS = 48;
    private static final float[] X = new float[STEPS + 1], Z = new float[STEPS + 1];
    static {
        for (int i = 0; i <= STEPS; i++) {
            X[i] = (float) Math.cos(i * Math.PI * 2 / STEPS);
            Z[i] = (float) Math.sin(i * Math.PI * 2 / STEPS);
        }
    }

    private record Burst(double x, double y, double z, long birth, boolean ring, boolean crit) {}
    private final Burst[] bursts = new Burst[6];
    private int next;
    private int detail;
    private NeonPalette.Budget budget = new NeonPalette.Budget();
    private NeonPalette server = NeonPalette.AURORA;
    private long sampleAt;
    private boolean grounded;
    private double lastY;
    private Object owner;
    private Object world;

    public NeonStudioModule() {
        super("Neon Studio", "Animated glass, jump halos and crystal sparks", Category.VISUALS, true);
        instance = this;
        WorldDraw.add(this::render);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> clearWorld());
        CombatTracker.onHit((target, crit) -> {
            if (isEnabled() && hits.get() && world == Minecraft.getInstance().level && light.get() > 0) {
                emit(target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), false, crit);
            }
        });
    }

    public static boolean themed() {
        return instance != null && instance.isEnabled() && instance.glass.get() && ModConfig.menuTheme == 0
                && ModConfig.menuAccentR == 119 && ModConfig.menuAccentG == 0 && ModConfig.menuAccentB == 238;
    }


    private NeonPalette colors() {
        return switch (palette.index()) {
            case 1 -> NeonPalette.EMBER;
            case 2 -> NeonPalette.GLACIER;
            case 3 -> NeonPalette.ORCHID;
            case 4 -> server;
            default -> NeonPalette.AURORA;
        };
    }

    private static float phase() {
        return instance.motion.get() ? (float) Math.sin(System.nanoTime() * 0.00000085) : 0;
    }

    public static int accent() {
        NeonPalette p = instance.colors();
        return UiTheme.lerpColor(p.start, p.end, 0.38f + 0.36f * phase());
    }

    public static void shine(GuiGraphicsExtractor g, int x, int y, int width, float alpha) {
        if (width <= 0) return;
        NeonPalette p = instance.colors();
        int steps = Math.min(width, width > 200 ? 32 : 8);
        float peak = 0.5f + phase() * 0.32f;
        for (int i = 0; i < steps; i++) {
            float t = (i + 0.5f) / steps;
            int c = UiTheme.lerpColor(p.start, p.end, t);
            float intensity = 0.32f + 0.68f * Math.max(0, 1 - Math.abs(t - peak) * 3);
            UiTheme.fill(g, x + width * i / steps, y, x + width * (i + 1) / steps, y + 1,
                    UiTheme.withAlpha(c, alpha * intensity));
        }
    }

    @Override
    protected void onDisable() {
        clearWorld();
    }

    private void clearWorld() {
        owner = world = null;
        java.util.Arrays.fill(bursts, null);
        server = NeonPalette.AURORA;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return;
        if (owner != player || world != mc.level) {
            clearWorld();
            owner = player;
            world = mc.level;
            var data = mc.getCurrentServer();
            server = NeonPalette.server(data == null ? null : data.ip);
            grounded = false;
            budget = new NeonPalette.Budget();
            detail = 0;
            sampleAt = 0;
        }
        long now = System.nanoTime();
        if (sampleAt == 0 || now - sampleAt >= 1_000_000_000L) {
            detail = budget.sample(mc.getFps());
            sampleAt = now;
        }
        if (grounded && !player.onGround() && player.getY() - lastY > 0.12 && player.getY() - lastY < 1.5
                && jumps.get() && light.get() > 0 && !player.isPassenger() && !player.isInWater()) {
            emit(player.getX(), lastY + 0.035, player.getZ(), true, false);
        }
        grounded = player.onGround();
        lastY = player.getY();
    }

    private void emit(double x, double y, double z, boolean ring, boolean crit) {
        bursts[next] = new Burst(x, y, z, System.nanoTime(), ring, crit);
        next = (next + 1) % bursts.length;
    }

    private void render(WorldDraw.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || mc.options.hideGui || mc.level != world || mc.player != owner || light.get() <= 0) return;
        int tier = OptimizationModule.neonDetail(quality.index() == 0 ? detail : quality.index() - 1);
        long now = System.nanoTime();
        NeonPalette p = colors();
        for (int i = 1; i <= 2 + 2 * tier; i++) {
            Burst b = bursts[(next + bursts.length - i) % bursts.length];
            if (b == null || !(b.ring ? jumps.get() : hits.get())) continue;
            float t = (now - b.birth) / (b.ring ? 760_000_000f : 480_000_000f);
            if (t < 0 || t >= 1) continue;
            float x = (float) (b.x - frame.cam.x), y = (float) (b.y - frame.cam.y), z = (float) (b.z - frame.cam.z);
            if (x*x + y*y + z*z > 32*32) continue;
            float alpha = light.get() * 0.01f * (1 - t * t);
            VertexConsumer v = frame.glow();
            int step = tier == 0 ? 3 : tier == 1 ? 2 : 1;
            if (b.ring) {
                float radius = 0.18f + 1.15f * t * (2 - t);
                for (int j = 0; j < STEPS; j += step) {
                    int c = UiTheme.lerpColor(p.start, p.end, 0.5f + 0.5f * X[(j + (int)(t * 24)) % STEPS]);
                    band(frame, v, x, y, z, j, j + step, radius, 0.025f, UiTheme.withAlpha(c, alpha));
                    band(frame, v, x, y, z, j, j + step, radius, 0.095f, UiTheme.withAlpha(c, alpha * 0.21f));
                    if (tier > 0 && j % (step * 3) != 0)
                        band(frame, v, x, y, z, j, j + step, radius * 0.76f, 0.012f, UiTheme.withAlpha(c, alpha * 0.7f));
                }
            } else {
                for (int j = 0; j < STEPS; j += step * 2) {
                    float r = (0.2f + t * (1.7f - t)) * (b.crit ? 1.18f : 0.86f);
                    float px = x + X[j] * r, pz = z + Z[j] * r;
                    float py = y + t * (0.45f + 1.65f * (0.5f + 0.5f * Z[(j * 5 + 3) % STEPS])) - 1.3f * t * t;
                    float s = (b.crit ? 0.09f : 0.06f) * (1 - t);
                    int c = UiTheme.lerpColor(p.start, p.end, 0.5f + X[j] * 0.5f);
                    if (b.crit) c = UiTheme.lerpColor(c, 0xFFFFFFFF, 0.4f);
                    int color = UiTheme.withAlpha(c, alpha);
                    WorldDraw.quad(v, frame.pose, px-s,py,pz, px,py+s*2,pz, px+s,py,pz, px,py-s*2,pz, color);
                    WorldDraw.quad(v, frame.pose, px,py,pz-s, px,py+s*2,pz, px,py,pz+s, px,py-s*2,pz, color);
                }
            }
        }
    }

    private static void band(WorldDraw.Frame f, VertexConsumer v, float x, float y, float z,
                             int a, int b, float r, float w, int color) {
        WorldDraw.quad(v, f.pose,
                x + X[a]*(r-w), y, z + Z[a]*(r-w), x + X[b]*(r-w), y, z + Z[b]*(r-w),
                x + X[b]*(r+w), y, z + Z[b]*(r+w), x + X[a]*(r+w), y, z + Z[a]*(r+w), color);
    }
}
