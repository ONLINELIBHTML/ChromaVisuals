package net.developer.chromavisuals.module.effects;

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
    private static final String[] SHAPES = {"Ring", "Halo", "Spiral", "Orbit", "Wings"};
    private static final String[] PARTICLES = {"Color Dust", "Flame", "Soul Flame", "End Rod", "Enchant", "Cherry", "Note"};

    private final ModeSetting shape = register(new ModeSetting("Shape", "Shape of the aura", SHAPES, 0));
    private final ModeSetting particle = register(new ModeSetting("Particle", "Which particle to use", PARTICLES, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Color for Color Dust", 170, 90, 255, 255));
    private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", "Cycle Color Dust through the rainbow", false));
    private final NumberSetting radius = register(new NumberSetting("Radius", "Size of the aura", 0.3f, 2.0f, 0.1f, 0.8f, " b"));
    private final NumberSetting speed = register(new NumberSetting("Speed", "Rotation speed", 0.2f, 3.0f, 0.1f, 1.0f, "x"));
    private final BooleanSetting firstPerson = register(new BooleanSetting("In First Person", "Also show it in first person view", false));

    private float angle;

    public AuraModule() {
        super("Aura", "Cosmetic particle aura around your character: ring, halo, spiral, orbit or wings", Category.EFFECTS, false);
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
