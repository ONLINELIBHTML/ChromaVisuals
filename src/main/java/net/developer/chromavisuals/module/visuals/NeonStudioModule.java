package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.client.render.LightMesh;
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
    private final ModeSetting halo = register(new ModeSetting("Halo Style", "Choose the jump ring pattern",
            new String[]{"Ripple", "Eclipse", "Crown", "Runes", "Galaxy"}, 1));
    private final NumberSetting haloSize = register(new NumberSetting("Halo Radius", "Radius of the outer ring", 0.5f, 2.5f, 0.1f, 1.35f, " b"));
    private final BooleanSetting hits = register(new BooleanSetting("Impact Sparks", "Crystal sparks on attack", true));
    private final ModeSetting spark = register(new ModeSetting("Spark Shape","Impact silhouette",
            new String[]{"Crystal","Star","Heart","Cross"},0));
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
        return UiTheme.lerpColor(p.start, p.end, 0.38f + 0.36f * phase() + 0.24f*net.developer.chromavisuals.client.ChromaEngine.beat());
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
                && !player.isSpectator() && !player.getAbilities().flying && jumps.get() && light.get() > 0 && !player.isPassenger() && !player.isInWater()) {
            emit(player.getX(), lastY + 0.035, player.getZ(), true, false);
        }
        grounded = player.onGround();
        lastY = player.getY();
    }

    private void emit(double x, double y, double z, boolean ring, boolean crit) {
        bursts[next] = new Burst(x, y, z, System.nanoTime(), ring, crit);
        next = (next + 1) % bursts.length;
    }

    public static int detailLevel() {
        int requested = instance == null || !instance.isEnabled() ? 2 :
                instance.quality.index() == 0 ? instance.detail : instance.quality.index() - 1;
        if (instance!=null && instance.quality.index()==0 && net.developer.chromavisuals.client.ChromaEngine.lowMemory())
            requested=Math.min(requested,1);
        return ModConfig.battery ? 0 : OptimizationModule.neonDetail(requested);
    }

    public static int spectrum(float t) {
        NeonPalette p = instance == null ? NeonPalette.AURORA : instance.colors();
        return UiTheme.lerpColor(p.start, p.end, t);
    }

    private void render(WorldDraw.Frame frame) {
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || mc.options.hideGui || mc.level != world || mc.player != owner || light.get() <= 0) return;
        int tier = detailLevel();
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
            int step = tier == 0 ? 3 : tier == 1 ? 2 : 1;
            if (b.ring) {
                float radius = 0.12f + 0.15f * net.developer.chromavisuals.client.ChromaEngine.beat() + (haloSize.get() - 0.12f) * t * (2 - t);
                float spin = 2.2f * t;
                LightMesh.arc(frame,x,y,z,radius,0.085f,spin,6.283185f,0,alpha,p.start,p.end);
                switch (halo.index()) {
                    case 3 -> {
                        int count=6+tier*3;
                        for (int k=0;k<count;k++) {
                            float a=6.283185f*k/count-spin;
                            LightMesh.arc(frame,x,y+0.01f,z,radius*0.79f,0.055f,a,4f/count,0,alpha,p.end,p.start);
                            float cx=x+radius*0.79f*(float)Math.cos(a),cz=z+radius*0.79f*(float)Math.sin(a);
                            LightMesh.arc(frame,cx,y+0.013f,cz,radius*0.095f,0.034f,a,5.5f,0,alpha,p.start,p.end);
                        }
                    }
                    case 4 -> {
                        for (int j=0;j<STEPS;j+=step) {
                            float u=(j%16+1)/16f, a=spin*2+j/16*2.094395f+u*3.2f;
                            float d=radius*(0.12f+u*0.78f);
                            LightMesh.crystal(frame,x+d*(float)Math.cos(a),y+0.21f*(1-u),z+d*(float)Math.sin(a),
                                    0.05f*(1-t*u),UiTheme.withAlpha(UiTheme.lerpColor(p.start,p.end,u),alpha));
                        }
                    }
                    case 1 -> {
                        for (int k = 0; k < 3; k++)
                            LightMesh.arc(frame,x,y+0.012f,z,radius*0.8f,0.045f,k*2.0944f-spin,1.65f,0,alpha,p.end,p.start);
                    }
                    case 2 -> {
                        for (int j = 0; j < STEPS; j += step*2) {
                            float lift = 0.32f * t * (2 - t) * (1 + Z[(j*3)%STEPS]);
                            LightMesh.crystal(frame,x + X[j]*radius,y+lift,z+Z[j]*radius,
                                    0.05f*(1-t),UiTheme.withAlpha(p.end,alpha));
                        }
                    }
                    default -> {
                        if (t > 0.18f) LightMesh.arc(frame,x,y+0.01f,z,radius*(t-0.18f),0.055f,
                                -spin,6.283185f,0,alpha*0.8f,p.end,p.start);
                    }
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
                    LightMesh.spark(frame,px,py,pz,s,color,spark.index());
                }
            }
        }
    }
}
