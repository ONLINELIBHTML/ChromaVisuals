package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Атмосфера вокруг игрока: светящиеся квадратные ореолы (как в современных визуалах),
 * ромбы или мягкие огоньки. Старые варианты из частиц (дымка, облака, пепел, споры) тоже остались.
 */
public class AmbientMistModule extends Module {

    private final ModeSetting type = register(new ModeSetting(
            "Mist Type", "Squares, diamonds and soft glows are smooth glowing shapes. The rest are particles",
            new String[]{"Squares", "Diamonds", "Soft Glow", "Mist", "Cloud", "Ash", "Spores"}, 0));
    private final ModeSetting colors = register(new ModeSetting(
            "Colors", "Color of the glowing shapes", new String[]{"Accent Color", "Custom", "Rainbow", "Gradient"}, 0));
    private final NumberSetting radius = register(new NumberSetting(
            "Radius", "How far from you the shapes appear", 3, 16, 1, 9, " bl."));
    private final NumberSetting density = register(new NumberSetting(
            "Density", "How many shapes float around", 1, 12, 1, 4, ""));
    private final NumberSetting spread = register(new NumberSetting(
            "Height", "How high above the ground they float", 1, 6, 0.5f, 3, " bl."));
    private final NumberSetting size = register(new NumberSetting(
            "Size", "Size of the glowing shapes", 0.05f, 0.6f, 0.01f, 0.2f, " bl."));
    private final ColorSetting color = register(new ColorSetting(
            "Mist Color", "Custom color, or the start of the gradient", 200, 212, 232, 255));
    private final ColorSetting color2 = register(new ColorSetting(
            "Color 2", "End of the gradient", 120, 90, 255, 255));

    /** Одна фигура: позиция, скорость, жизнь, фаза мерцания. */
    private static final class Halo {
        double x;
        double y;
        double z;
        double vx;
        double vy;
        double vz;
        float age;
        float life;
        float phase;
        float spin;
        float scale;
        float hue;
    }

    private final List<Halo> halos = new ArrayList<>();
    private final Random random = new Random();
    private long lastNanos;

    public AmbientMistModule() {
        super("Ambient Mist", "Glowing square halos, diamonds or soft lights floating around you (or classic mist particles)",
                Category.EFFECTS, false);
        WorldDraw.add(this::render);
    }

    @Override
    protected void onDisable() {
        this.halos.clear();
    }

    private boolean shapes() {
        return this.type.index() <= 2;
    }

    private void respawn(Halo h, Player player, boolean anywhere) {
        double reach = this.radius.get();
        double angle = this.random.nextDouble() * Math.PI * 2.0;
        double dist = (anywhere ? Math.sqrt(this.random.nextDouble()) : 0.5 + 0.5 * this.random.nextDouble()) * reach;
        h.x = player.getX() + Math.cos(angle) * dist;
        h.z = player.getZ() + Math.sin(angle) * dist;
        h.y = player.getY() + 0.2 + this.random.nextDouble() * this.spread.get();
        h.vx = (this.random.nextDouble() - 0.5) * 0.25;
        h.vy = (this.random.nextDouble() - 0.3) * 0.12;
        h.vz = (this.random.nextDouble() - 0.5) * 0.25;
        h.age = 0f;
        h.life = 4f + this.random.nextFloat() * 5f;
        h.phase = this.random.nextFloat() * Mth.TWO_PI;
        h.spin = (this.random.nextFloat() - 0.5f) * 0.8f;
        h.scale = 0.6f + this.random.nextFloat() * 0.8f;
        h.hue = this.random.nextFloat();
    }

    private int colorOf(Halo h, long now) {
        return switch (this.colors.index()) {
            case 1 -> this.color.argb();
            case 2 -> 0xFF000000 | Mth.hsvToRgb((h.hue + (now % 8000L) / 8000f) % 1f, 0.6f, 1f);
            case 3 -> UiTheme.lerpColor(this.color.argb(), this.color2.argb(), h.hue);
            default -> UiTheme.accent();
        };
    }

    private void render(WorldDraw.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        long nowNanos = System.nanoTime();
        float dt = this.lastNanos == 0 ? 0.016f : Math.min(0.1f, (nowNanos - this.lastNanos) / 1e9f);
        this.lastNanos = nowNanos;
        if (!this.isEnabled() || !this.shapes() || level == null || player == null) {
            return;
        }
        int want = Math.round(this.density.get()) * 8;
        while (this.halos.size() < want) {
            Halo h = new Halo();
            this.respawn(h, player, true);
            h.age = this.random.nextFloat() * h.life;
            this.halos.add(h);
        }
        while (this.halos.size() > want) {
            this.halos.remove(this.halos.size() - 1);
        }

        Camera camera = mc.gameRenderer.getMainCamera();
        Vector3fc up = camera.upVector();
        Vector3fc left = camera.leftVector();
        float ux = up.x();
        float uy = up.y();
        float uz = up.z();
        float rx = -left.x();
        float ry = -left.y();
        float rz = -left.z();
        PoseStack.Pose pose = f.pose;
        long now = System.currentTimeMillis();
        double reach = this.radius.get() + 2;
        float base = this.size.get();
        int shape = this.type.index();

        for (Halo h : this.halos) {
            h.age += dt;
            h.x += h.vx * dt;
            h.y += h.vy * dt;
            h.z += h.vz * dt;
            double dx = h.x - player.getX();
            double dz = h.z - player.getZ();
            if (h.age > h.life || dx * dx + dz * dz > reach * reach) {
                this.respawn(h, player, false);
            }
        }
        // два прохода: сначала обычная заливка, потом свечение (буферы разных типов нельзя чередовать)
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer out = pass == 0 ? f.quads() : f.glow();
            VertexConsumer solid = pass == 0 ? out : null;
            VertexConsumer vc = pass == 1 ? out : null;
            for (Halo h : this.halos) {
                this.drawHalo(h, solid, vc, pose, f, now, base, shape, rx, ry, rz, ux, uy, uz);
            }
        }
    }

    private void drawHalo(Halo h, VertexConsumer solid, VertexConsumer vc, PoseStack.Pose pose, WorldDraw.Frame f, long now,
                          float base, int shape, float rx, float ry, float rz, float ux, float uy, float uz) {
        // плавное появление и исчезновение + мерцание
        float lifeT = h.age / h.life;
        float fade = Math.min(1f, Math.min(lifeT * 4f, (1f - lifeT) * 4f));
        float twinkle = 0.75f + 0.25f * Mth.sin(h.phase + now / 400f);
        float alpha = fade * twinkle;
        // у самой камеры фигуры гаснут, чтобы не закрывать обзор
        double camDist = Math.sqrt((h.x - f.cam.x) * (h.x - f.cam.x) + (h.y - f.cam.y) * (h.y - f.cam.y)
                + (h.z - f.cam.z) * (h.z - f.cam.z));
        alpha *= (float) Math.max(0.0, Math.min(1.0, (camDist - 1.5) / 2.0));
        if (alpha <= 0.01f) {
            return;
        }
        int rgb = this.colorOf(h, now) & 0xFFFFFF;
        float cx = (float) (h.x - f.cam.x);
        float cy = (float) (h.y - f.cam.y);
        float cz = (float) (h.z - f.cam.z);
        float s = base * h.scale;
        float angle = shape == 1 ? Mth.PI / 4f : h.phase + now / 1000f * h.spin;
        if (shape == 2) {
            // мягкий огонёк: несколько слоёв с убывающей яркостью
            for (int layer = 3; layer >= 1; layer--) {
                VertexConsumer target = layer == 1 ? solid : vc;
                if (target != null) {
                    square(target, pose, cx, cy, cz, s * layer * 0.8f, angle, rgb, alpha * (layer == 1 ? 0.35f : 0.22f / layer),
                            rx, ry, rz, ux, uy, uz);
                }
            }
            return;
        }
        if (vc != null) {
            // внешний ореол
            square(vc, pose, cx, cy, cz, s * 2.2f, angle, rgb, alpha * 0.08f, rx, ry, rz, ux, uy, uz);
            square(vc, pose, cx, cy, cz, s * 1.5f, angle, rgb, alpha * 0.12f, rx, ry, rz, ux, uy, uz);
        } else {
            // заливка и яркая рамка
            square(solid, pose, cx, cy, cz, s, angle, rgb, alpha * 0.22f, rx, ry, rz, ux, uy, uz);
            frame(solid, pose, cx, cy, cz, s, s * 0.14f, angle, rgb, alpha * 0.85f, rx, ry, rz, ux, uy, uz);
        }
    }

    /** Квадрат, повёрнутый к камере (billboard) и на угол angle вокруг оси взгляда. */
    private static void square(VertexConsumer vc, PoseStack.Pose pose, float cx, float cy, float cz, float half, float angle,
                               int rgb, float alpha, float rx, float ry, float rz, float ux, float uy, float uz) {
        float c = Mth.cos(angle) * half;
        float sn = Mth.sin(angle) * half;
        // оси квадрата в плоскости экрана
        float ax = rx * c + ux * sn;
        float ay = ry * c + uy * sn;
        float az = rz * c + uz * sn;
        float bx = -rx * sn + ux * c;
        float by = -ry * sn + uy * c;
        float bz = -rz * sn + uz * c;
        int col = (Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24) | rgb;
        vc.addVertex(pose, cx - ax - bx, cy - ay - by, cz - az - bz).setColor(col);
        vc.addVertex(pose, cx + ax - bx, cy + ay - by, cz + az - bz).setColor(col);
        vc.addVertex(pose, cx + ax + bx, cy + ay + by, cz + az + bz).setColor(col);
        vc.addVertex(pose, cx - ax + bx, cy - ay + by, cz - az + bz).setColor(col);
    }

    /** Рамка квадрата: четыре тонких полосы. */
    private static void frame(VertexConsumer vc, PoseStack.Pose pose, float cx, float cy, float cz, float half, float t, float angle,
                              int rgb, float alpha, float rx, float ry, float rz, float ux, float uy, float uz) {
        float c = Mth.cos(angle);
        float sn = Mth.sin(angle);
        float ax = rx * c + ux * sn;
        float ay = ry * c + uy * sn;
        float az = rz * c + uz * sn;
        float bx = -rx * sn + ux * c;
        float by = -ry * sn + uy * c;
        float bz = -rz * sn + uz * c;
        int col = (Math.max(0, Math.min(255, Math.round(alpha * 255))) << 24) | rgb;
        // полосы: верх, низ, лево, право (в локальных осях a, b)
        float[][] bars = {{-half, half - t, half, half}, {-half, -half, half, -half + t},
                {-half, -half + t, -half + t, half - t}, {half - t, -half + t, half, half - t}};
        for (float[] r : bars) {
            vc.addVertex(pose, cx + ax * r[0] + bx * r[1], cy + ay * r[0] + by * r[1], cz + az * r[0] + bz * r[1]).setColor(col);
            vc.addVertex(pose, cx + ax * r[2] + bx * r[1], cy + ay * r[2] + by * r[1], cz + az * r[2] + bz * r[1]).setColor(col);
            vc.addVertex(pose, cx + ax * r[2] + bx * r[3], cy + ay * r[2] + by * r[3], cz + az * r[2] + bz * r[3]).setColor(col);
            vc.addVertex(pose, cx + ax * r[0] + bx * r[3], cy + ay * r[0] + by * r[3], cz + az * r[0] + bz * r[3]).setColor(col);
        }
    }

    // ---------------------------------------------------------------- частицы (старые варианты)

    private ParticleOptions particle() {
        return switch (this.type.index()) {
            case 3 -> new DustParticleOptions(this.color.rgbHex(), 3.0f);
            case 4 -> ParticleTypes.CLOUD;
            case 5 -> ParticleTypes.ASH;
            default -> ParticleTypes.WARPED_SPORE;
        };
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;

        if (level == null || player == null || this.shapes()) {
            return;
        }

        int count = Math.max(1, Math.round(this.density.get()));
        double reach = this.radius.get();
        double top = this.spread.get();

        for (int i = 0; i < count; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(this.random.nextDouble()) * reach;
            double x = player.getX() + Math.cos(angle) * dist;
            double z = player.getZ() + Math.sin(angle) * dist;
            double y = player.getY() - 0.5 + this.random.nextDouble() * top;

            ModParticles.spawn(this.particle(), x, y, z,
                    (this.random.nextDouble() - 0.5) * 0.01, (this.random.nextDouble() - 0.5) * 0.004,
                    (this.random.nextDouble() - 0.5) * 0.01);
        }
    }
}
