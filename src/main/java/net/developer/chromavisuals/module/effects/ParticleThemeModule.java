package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.visuals.LandingTracker;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Particle Theme: свои частицы в цвете темы - всплеск при ударе, звёзды крита,
 * след при беге и кольцо при приземлении. Плюс перекраска стандартных частиц крита.
 */
public class ParticleThemeModule extends Module {

    public static ParticleThemeModule INSTANCE;

    private final ModeSetting colorMode = register(new ModeSetting("Color Mode",
            "Menu accent, your own color or a moving rainbow", new String[]{"Accent", "Custom", "Chroma"}, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Color for the Custom mode", 120, 80, 255, 255));
    private final BooleanSetting tintVanilla = register(new BooleanSetting("Tint Crit Particles",
            "Paint the usual crit and magic-hit particles in the theme color", true));
    private final BooleanSetting hitBurst = register(new BooleanSetting("Hit Burst", "A burst of particles when you hit something", true));
    private final BooleanSetting critStars = register(new BooleanSetting("Crit Stars", "A star-shaped flash on critical hits", true));
    private final BooleanSetting sprintTrail = register(new BooleanSetting("Sprint Trail", "A trail behind your feet while sprinting", true));
    private final BooleanSetting landingRing = register(new BooleanSetting("Landing Ring", "A ring of particles when you land after a fall", true));
    private final NumberSetting amount = register(new NumberSetting("Amount", "How many particles to spawn", 0.25f, 3f, 0.25f, 1f, "x"));
    private final NumberSetting size = register(new NumberSetting("Size", "Size of the particles", 0.3f, 2.5f, 0.1f, 1f, "x"));

    private final LandingTracker landings = new LandingTracker();
    private Object owner, world;
    private net.minecraft.world.phys.Vec3 lastPosition;
    private int trailTick;

    public ParticleThemeModule() {
        super("Particle Theme", "Hit and move particles in your color", Category.EFFECTS, false);
        INSTANCE = this;
        // Title-screen ticks still run, but ModuleManager.tickAll does not.
        // Release the old world/player and landing history on the client thread.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if ((mc.level == null || mc.player == null) && (owner != null || world != null)) reset();
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && player == Minecraft.getInstance().player && this.isEnabled()) {
                this.onAttack(entity);
            }
            return InteractionResult.PASS;
        });
    }

    private int rgb(float offset) {
        return switch (this.colorMode.index()) {
            case 1 -> this.color.argb() & 0xFFFFFF;
            case 2 -> WorldDraw.chroma(1.2f, offset, 255) & 0xFFFFFF;
            default -> net.developer.chromavisuals.client.gui.components.UiTheme.accent() & 0xFFFFFF;
        };
    }

    /** Из миксина: перекрашивает стандартные частицы крита. */
    public static void tint(ParticleOptions options, Particle particle) {
        ParticleThemeModule m = INSTANCE;
        if (m == null || !m.isEnabled() || !m.tintVanilla.get() || !(particle instanceof SingleQuadParticle quad)) {
            return;
        }
        var type = options.getType();
        if (type == ParticleTypes.CRIT || type == ParticleTypes.ENCHANTED_HIT || type == ParticleTypes.DAMAGE_INDICATOR) {
            int c = m.rgb(ThreadLocalRandom.current().nextFloat() * 0.3f);
            float k = 0.75f + ThreadLocalRandom.current().nextFloat() * 0.25f; // лёгкий разброс яркости
            quad.setColor(((c >> 16) & 0xFF) / 255f * k, ((c >> 8) & 0xFF) / 255f * k, (c & 0xFF) / 255f * k);
        }
    }

    private int count(int base) {
        return Math.max(1, Math.round(base * this.amount.get()));
    }

    private DustParticleOptions dust(float offset, float scale) {
        return new DustParticleOptions(this.rgb(offset), Math.max(0.05f, Math.min(4f, scale * this.size.get())));
    }

    private void onAttack(Entity target) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer p = mc.player;
        if (level == null || p == null || target.level() != level || p.isSpectator()) {
            return;
        }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double cx = target.getX();
        double cy = target.getY() + target.getBbHeight() * 0.6;
        double cz = target.getZ();

        if (this.hitBurst.get()) {
            int n = this.count(10);
            for (int i = 0; i < n; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                double up = r.nextDouble() * 0.6 - 0.2;
                double s = 0.25 + r.nextDouble() * 0.35;
                ModParticles.spawn(this.dust(i / (float) n, 0.8f), cx, cy, cz,
                        Math.cos(a) * s, up * s, Math.sin(a) * s);
            }
        }

        boolean crit = p.getAttackStrengthScale(0.5f) > 0.9f && p.fallDistance > 0 && !p.onGround()
                && !p.onClimbable() && !p.isInWater() && !p.isPassenger();
        if (crit && this.critStars.get()) {
            // звезда из 5 лучей, повернутая к игроку
            double fx = cx - p.getX();
            double fz = cz - p.getZ();
            double len = Math.max(0.01, Math.sqrt(fx * fx + fz * fz));
            double rx = -fz / len;
            double rz = fx / len;
            int perRay = this.count(4);
            for (int ray = 0; ray < 5; ray++) {
                double ang = Math.PI / 2 + ray * Math.PI * 2 / 5;
                double ux = Math.cos(ang);
                double uy = Math.sin(ang);
                for (int j = 1; j <= perRay; j++) {
                    double d = 0.12 + j * 0.13;
                    ModParticles.spawn(this.dust(ray / 5f, 1.1f - j * 0.12f),
                            cx + rx * ux * d, cy + uy * d, cz + rz * ux * d, 0, 0, 0);
                }
            }
            for (int i = 0; i < 3; i++) {
                ModParticles.spawn(ParticleTypes.ELECTRIC_SPARK, cx, cy, cz,
                        (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.4);
            }
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null) {
            reset();
            return;
        }
        var position = p.position();
        if (owner != p || world != level || lastPosition == null || position.distanceToSqr(lastPosition) > 64) {
            reset();
            owner = p; world = level;
        }
        lastPosition = position;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        boolean onGround = p.onGround();

        if (this.sprintTrail.get() && p.isSprinting() && onGround && !p.isInWater()
                && p.getDeltaMovement().horizontalDistanceSqr() > 0.01) {
            this.trailTick++;
            int n = this.count(2);
            for (int i = 0; i < n; i++) {
                double ox = (r.nextDouble() - 0.5) * 0.4;
                double oz = (r.nextDouble() - 0.5) * 0.4;
                ModParticles.spawn(this.dust(this.trailTick * 0.03f, 0.7f),
                        p.getX() - p.getDeltaMovement().x * 1.5 + ox, p.getY() + 0.08, p.getZ() - p.getDeltaMovement().z * 1.5 + oz,
                        0, 0.01, 0);
            }
        }

        double fall = landings.sample(p.getY(), onGround, p.isInWater() || p.getAbilities().flying
                || p.isFallFlying() || p.isPassenger() || p.isSpectator());
        if (this.landingRing.get() && fall >= 1.2) {
                int n = this.count(Math.min(40, 14 + (int) (fall * 2)));
                double speed = Math.min(0.5, 0.12 + fall * 0.025);
                for (int i = 0; i < n; i++) {
                    double a = i * Math.PI * 2 / n;
                    double c = Math.cos(a);
                    double s = Math.sin(a);
                    ModParticles.spawn(this.dust(i / (float) n, 1f),
                            p.getX() + c * 0.35, p.getY() + 0.1, p.getZ() + s * 0.35, c * speed, 0.01, s * speed);
                }
        }
    }

    @Override
    protected void onDisable() { reset(); }

    private void reset() {
        landings.reset();
        owner = world = lastPosition = null;
        trailTick = 0;
    }
}
