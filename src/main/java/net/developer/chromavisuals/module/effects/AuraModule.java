package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.client.render.LightMesh;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.visuals.PrismWingMesh;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;

/** Косметическая аура вокруг вашего персонажа. Частицы видите только вы. */
public final class AuraModule extends Module {
    private static final String[] SHAPES = {"Ring", "Halo", "Spiral", "Orbit", "Wings", "Planets", "Constellation"};
    private static final String[] PARTICLES = {"Color Dust", "Flame", "Soul Flame", "End Rod", "Enchant", "Cherry", "Note"};

    private final ModeSetting shape = register(new ModeSetting("Shape", "Shape of the aura", SHAPES, 0));
    private final ModeSetting particle = register(new ModeSetting("Particle", "Which particle to use", PARTICLES, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Color for Color Dust", 170, 90, 255, 255));
    private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", "Cycle Color Dust through the rainbow", false));
    private final NumberSetting radius = register(new NumberSetting("Radius", "Size of the aura", 0.3f, 2.0f, 0.1f, 0.8f, " b"));
    private final NumberSetting speed = register(new NumberSetting("Speed", "Rotation speed", 0.2f, 3.0f, 0.1f, 1.0f, "x"));
    private final BooleanSetting firstPerson = register(new BooleanSetting("In First Person", "Also show it in first person view (for a glow at your feet, try Ground Aura)", true));

    private final ModeSetting finish = register(new ModeSetting("Aura Finish", "Light ribbons or classic particles",
            new String[]{"Particles", "Silk", "Jewels"}, 1));
    private float angle;
    private final int[] wingPalette = new int[PrismWingMesh.BANDS * PrismWingMesh.SHADES];
    private boolean haveWingPalette;
    private int wingFrom, wingTo;

    public AuraModule() {
        super("Aura", "Particle aura around you", Category.EFFECTS, false);
        net.developer.chromavisuals.client.render.WorldDraw.add(this::render);
    }

    private void render(net.developer.chromavisuals.client.render.WorldDraw.Frame f) {
        if (!isEnabled() || (finish.index() == 0 && shape.index()<5)) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isInvisible() || p.isSpectator() || mc.options.hideGui ||
                (!firstPerson.get() && mc.options.getCameraType().isFirstPerson())) return;
        var pos = p.getPosition(f.partial);
        float x = (float)(pos.x - f.cam.x), y = (float)(pos.y - f.cam.y), z = (float)(pos.z - f.cam.z);
        float spin = angle + f.partial * 0.25f * speed.get();
        float r = radius.get()*(1f+0.18f*net.developer.chromavisuals.client.ChromaEngine.beat()), h = p.getBbHeight();
        int primary = rainbow.get() ? net.developer.chromavisuals.client.render.WorldDraw.chroma(1,0,255)
                : color.argb() == 0xFFAA5AFF ? NeonStudioModule.spectrum(0) : color.argb();
        int second = rainbow.get() ? net.developer.chromavisuals.client.render.WorldDraw.chroma(1,0.4f,255)
                : NeonStudioModule.spectrum(1);
        if (shape.index() == 4 && finish.index() == 1) {
            renderSilkWings(f, p, x, y + h * 0.68f, z, r, spin, primary, second);
            return;
        }
        if (shape.index()>=5) {
            int count=shape.index()==5?3:6+NeonStudioModule.detailLevel()*3;
            for (int i=0;i<count;i++) {
                float a=spin*(shape.index()==5?0.45f+i*0.24f:0.68f)+i*6.283185f/count;
                float d=r*(shape.index()==5?0.71f+i*0.21f:1);
                float lift=y+h*(0.53f+0.32f*(float)Math.sin(a*2));
                float cx=x+d*(float)Math.cos(a),cz=z+d*(float)Math.sin(a);
                if (shape.index()==5) {
                    LightMesh.crystal(f,cx,lift,cz,0.093f,primary);
                    LightMesh.arc(f,cx,lift,cz,0.19f,0.045f,a,5.8f,0.12f,0.9f,second,primary);
                } else {
                    float end=y+h*(0.53f+0.32f*(float)Math.sin((a+6.283185f/count)*2));
                    LightMesh.arc(f,x,(lift+end)/2,z,d,0.029f,a,6.283185f/count,end-lift,0.83f,primary,second);
                    LightMesh.spark(f,cx,lift,cz,0.055f,second,1);
                }
            }
            return;
        }
        int n = finish.index() == 2 ? LightMesh.segments()/3 : 3;
        if (shape.index() == 4) {
            // Silk already used the player's interpolated torso. Jewels must stay on the same back
            // when looking sideways, including across the ±180° seam between physics ticks.
            float yaw = bodyYaw(p, f.partial);
            float cy = (float)Math.cos(yaw), sy = (float)Math.sin(yaw);
            float spread = 0.32f + 0.15f * (float)Math.sin(spin);
            for (int i = 0; i < n; i++) {
                float u = (i + 1f) / n;
                float back = 0.3f + u * spread;
                int tint = UiTheme.lerpColor(primary, second, u);
                for (int side = -1; side <= 1; side += 2) {
                    float lateral = side * (0.14f + u * r);
                    LightMesh.crystal(f, x + lateral * cy + back * sy, y + h * (0.55f + u * 0.5f),
                            z + lateral * sy - back * cy, 0.08f + 0.05f * u, tint);
                }
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            float a = spin + i * 6.283185f / n;
            float cy = y + 0.09f, slope = 0;
            if (shape.index() == 1) {
                cy = y + h + 0.23f;
                r = Math.min(0.5f, r);
            } else if (shape.index() == 2) {
                cy = y + h * (0.5f + 0.28f*(float)Math.sin(a));
                slope = h * 0.4f;
            } else if (shape.index() == 3) {
                cy = y + h * (0.5f + 0.3f*(float)Math.sin(a*2));
                slope = h*0.4f*(float)Math.cos(a*2);
            }
            if (finish.index() == 1)
                LightMesh.arc(f,x,cy,z,r,0.085f,a,1.75f,slope,0.92f,primary,second);
            float tip = finish.index() == 1 ? a+1.75f : a;
            LightMesh.crystal(f, x+r*(float)Math.cos(tip),cy+slope/2,z+r*(float)Math.sin(tip),
                    0.047f, i%2==0 ? primary : second);
        }
    }

    private void renderSilkWings(WorldDraw.Frame f, LocalPlayer p, float x, float y, float z,
                                 float span, float spin, int from, int to) {
        var mesh = PrismWingMesh.forTier(NeonStudioModule.detailLevel());
        refreshWingPalette(from, to);
        // Body yaw (not look direction): turning the head alone must not swivel the wings.
        float yaw = bodyYaw(p, f.partial);
        float cy = (float)Math.cos(yaw), sy = (float)Math.sin(yaw);
        float flap = (float)Math.sin(spin * 0.62f);
        float sweep = 0.45f + 0.19f * flap;
        float cs = (float)Math.cos(sweep), sn = (float)Math.sin(sweep);
        var buffer = f.glow();
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < mesh.vertexCount(); i++) {
                var v = mesh.vertex(i);
                float out = side * (0.12f + span * (cs * v.out() - sn * v.back()));
                float back = 0.26f + span * (sn * v.out() + cs * v.back());
                float lift = span * (v.up() + 0.095f * flap * v.out() * v.out());
                buffer.addVertex(f.pose, x + out * cy + back * sy, y + lift, z + out * sy - back * cy)
                        .setColor(wingPalette[v.band() * PrismWingMesh.SHADES + v.shade()]);
            }
        }
    }

    private static float bodyYaw(LocalPlayer p, float partial) {
        return (p.yBodyRotO + partial * Mth.wrapDegrees(p.yBodyRot - p.yBodyRotO)) * 0.017453293f;
    }

    private void refreshWingPalette(int from, int to) {
        if (haveWingPalette && wingFrom == from && wingTo == to) return;
        wingFrom = from;
        wingTo = to;
        haveWingPalette = true;
        for (int i = 0; i < PrismWingMesh.BANDS; i++) {
            int c = UiTheme.lerpColor(from, to, i / (float)(PrismWingMesh.BANDS - 1));
            int ix = i * PrismWingMesh.SHADES;
            wingPalette[ix] = UiTheme.withAlpha(c, 0.07f);
            wingPalette[ix + 1] = UiTheme.withAlpha(c, 0.32f);
            wingPalette[ix + 2] = UiTheme.withAlpha(c, 0.76f);
            wingPalette[ix + 3] = UiTheme.lerpColor(c, (c & 0xFF000000) | 0xFFFFFF, 0.36f);
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.isInvisible() || p.isSpectator()) {
            return;
        }
        if (!this.firstPerson.get() && mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        this.angle += 0.25f * this.speed.get();
        if (finish.index() != 0 || shape.index()>=5) return;
        double r = this.radius.get();
        double x = p.getX();
        double y = p.getY();
        double z = p.getZ();
        float h = p.getBbHeight();
        ParticleOptions opt = this.options();
        switch (this.shape.index()) {
            case 0 -> {
                for (int i = 0; i < 3; i++) {
                    double a = this.angle + i * Math.PI * 2 / 3;
                    ModParticles.spawn(opt, x + Math.cos(a) * r, y + 0.1, z + Math.sin(a) * r, 0, 0, 0);
                }
            }
            case 1 -> {
                double hr = Math.min(r, 0.45);
                for (int i = 0; i < 2; i++) {
                    double a = this.angle + i * Math.PI;
                    ModParticles.spawn(opt, x + Math.cos(a) * hr, y + h + 0.25, z + Math.sin(a) * hr, 0, 0, 0);
                }
            }
            case 2 -> {
                double t = (this.angle * 0.15) % 1.0;
                for (int i = 0; i < 2; i++) {
                    double a = this.angle + i * Math.PI;
                    ModParticles.spawn(opt, x + Math.cos(a) * r, y + t * h, z + Math.sin(a) * r, 0, 0, 0);
                }
            }
            case 3 -> {
                double a = this.angle;
                double oy = y + h * 0.55 + Math.sin(this.angle * 0.5) * 0.3;
                ModParticles.spawn(opt, x + Math.cos(a) * r, oy, z + Math.sin(a) * r, 0, 0, 0);
                ModParticles.spawn(opt, x - Math.cos(a) * r, y + h * 0.55 - Math.sin(this.angle * 0.5) * 0.3, z - Math.sin(a) * r, 0, 0, 0);
            }
            default -> this.wings(p, opt, x, y + h * 0.7, z);
        }
    }

    private void wings(LocalPlayer p, ParticleOptions opt, double x, double y, double z) {
        float yaw = (float) Math.toRadians(p.yBodyRot);
        double backX = Mth.sin(yaw) * 0.35;
        double backZ = -Mth.cos(yaw) * 0.35;
        double sideX = Mth.cos(yaw);
        double sideZ = Mth.sin(yaw);
        double flap = 0.25 + Math.sin(this.angle * 0.6) * 0.15;
        double span = this.radius.get();
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 1; i <= 4; i++) {
                double t = i / 4.0;
                double out = t * span * side;
                double lift = Math.sin(t * Math.PI) * 0.35 - t * 0.2;
                ModParticles.spawn(opt, x + backX * (1 + t * flap) + sideX * out, y + lift,
                        z + backZ * (1 + t * flap) + sideZ * out, 0, 0, 0);
            }
        }
    }

    private ParticleOptions options() {
        return switch (this.particle.index()) {
            case 1 -> ParticleTypes.SMALL_FLAME;
            case 2 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 3 -> ParticleTypes.END_ROD;
            case 4 -> ParticleTypes.ENCHANT;
            case 5 -> ParticleTypes.CHERRY_LEAVES;
            case 6 -> ParticleTypes.NOTE;
            default -> {
                int rgb;
                if (this.rainbow.get()) {
                    rgb = Mth.hsvToRgb((System.currentTimeMillis() % 4000L) / 4000f, 0.8f, 1f);
                } else {
                    rgb = this.color.argb() & 0xFFFFFF;
                }
                yield new DustParticleOptions(rgb, 0.8f);
            }
        };
    }
}
