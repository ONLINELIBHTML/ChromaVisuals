package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Трейлы: за игроком тянется светящаяся лента с плавным затуханием (как в современных визуалах).
 * Старый вариант из частиц остался отдельным стилем.
 */
public class TrailsModule extends Module {

    private final ModeSetting style = register(new ModeSetting(
            "Style", "Ribbon: a smooth glowing band behind you. Particles: the old particle trail",
            new String[]{"Ribbon", "Particles"}, 0));
    private final ModeSetting colors = register(new ModeSetting(
            "Colors", "Color of the trail",
            new String[]{"Rainbow", "Accent Color", "Custom", "Gradient"}, 0));
    private final ColorSetting color1 = register(new ColorSetting("Color 1", "Custom color, or the start of the gradient", 150, 90, 255, 255));
    private final ColorSetting color2 = register(new ColorSetting("Color 2", "End of the gradient", 60, 200, 255, 255));
    private final NumberSetting length = register(new NumberSetting(
            "Length", "How long the trail stays, in seconds", 0.3f, 3f, 0.1f, 1.2f, " s"));
    private final NumberSetting width = register(new NumberSetting(
            "Trail Height", "How tall the ribbon is", 0.1f, 3f, 0.05f, 2f, " bl."));
    private final NumberSetting brightness = register(new NumberSetting(
            "Brightness", "How bright the ribbon glows", 0.1f, 1f, 0.05f, 0.85f, ""));
    private final ModeSetting particleType = register(new ModeSetting(
            "Trail Type", "What the particle trail is made of",
            new String[]{"Rainbow", "Accent Color", "End Rod", "Flame", "Soul Fire", "Enchant", "Cloud"}, 0));
    private final NumberSetting density = register(new NumberSetting(
            "Density", "Particles per tick", 1, 8, 1, 2, ""));
    private final NumberSetting height = register(new NumberSetting(
            "Start Height", "How high above the feet the trail starts", 0, 2, 0.05f, 0f, " bl."));
    private final BooleanSetting others = register(new BooleanSetting(
            "Other Players", "Also draw trails behind other players", false));

    /** Точка ленты: место и время появления. */
    private record Point(double x, double y, double z, long at) {
    }

    private final Map<UUID, ArrayDeque<Point>> ribbons = new HashMap<>();
    private final Map<UUID, Vec3> lastPositions = new HashMap<>();
    private final Random random = new Random();
    private int ticks;

    public TrailsModule() {
        super("Trails", "Glowing ribbon behind you", Category.EFFECTS, false);
        WorldDraw.add(this::renderRibbons);
    }

    @Override
    protected void onDisable() {
        this.lastPositions.clear();
        this.ribbons.clear();
    }

    // ---------------------------------------------------------------- лента

    private int colorAt(float t, long now) {
        return switch (this.colors.index()) {
            case 1 -> UiTheme.accent();
            case 2 -> this.color1.argb();
            case 3 -> UiTheme.lerpColor(this.color1.argb(), this.color2.argb(), t);
            default -> 0xFF000000 | Mth.hsvToRgb(((now % 4000L) / 4000f + t * 0.6f) % 1f, 0.8f, 1f);
        };
    }

    private void renderRibbons(WorldDraw.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!this.isEnabled() || this.style.index() != 0 || level == null || mc.player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long life = Math.round(this.length.get() * 1000);
        java.util.List<ArrayDeque<Point>> visible = new java.util.ArrayList<>();
        for (Player player : level.players()) {
            if (player != mc.player && !this.others.get() || player.isSpectator() || player.isInvisible()) {
                continue;
            }
            ArrayDeque<Point> points = this.ribbons.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
            Vec3 pos = player.getPosition(f.partial);
            Point last = points.peekLast();
            double dx = last == null ? 1 : pos.x - last.x;
            double dy = last == null ? 1 : pos.y - last.y;
            double dz = last == null ? 1 : pos.z - last.z;
            if (dx * dx + dy * dy + dz * dz > 0.0025) {
                points.addLast(new Point(pos.x, pos.y, pos.z, now));
            }
            while (!points.isEmpty() && now - points.peekFirst().at() > life) {
                points.removeFirst();
            }
            if (points.size() > 400) {
                points.removeFirst();
            }
            visible.add(points);
        }
        // сначала все обычные полосы, потом всё свечение: буферы разных типов нельзя чередовать
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = pass == 0 ? f.quads() : f.glow();
            for (ArrayDeque<Point> points : visible) {
                this.drawRibbon(f, vc, pass, points, now, life);
            }
        }
        if (this.ribbons.size() > 32) {
            this.ribbons.entrySet().removeIf(e -> e.getValue().isEmpty());
        }
    }

    private void drawRibbon(WorldDraw.Frame f, VertexConsumer vc, int pass, ArrayDeque<Point> points, long now, long life) {
        if (points.size() < 2) {
            return;
        }
        PoseStack.Pose pose = f.pose;
        float h = this.width.get();
        float lift = this.height.get();
        float bright = this.brightness.get();
        int n = points.size();
        Iterator<Point> it = points.iterator();
        Point prev = it.next();
        int i = 1;
        while (it.hasNext()) {
            Point p = it.next();
            float t0 = (i - 1) / (float) (n - 1);
            float t1 = i / (float) (n - 1);
            // старые точки (хвост) прозрачнее; плюс общее затухание по возрасту
            float a0 = t0 * Math.max(0f, 1f - (now - prev.at()) / (float) life) * bright;
            float a1 = t1 * Math.max(0f, 1f - (now - p.at()) / (float) life) * bright;
            int c0 = this.colorAt(1f - t0, now);
            int c1 = this.colorAt(1f - t1, now);
            float x0 = (float) (prev.x() - f.cam.x);
            float y0 = (float) (prev.y() + lift - f.cam.y);
            float z0 = (float) (prev.z() - f.cam.z);
            float x1 = (float) (p.x() - f.cam.x);
            float y1 = (float) (p.y() + lift - f.cam.y);
            float z1 = (float) (p.z() - f.cam.z);
            if (pass == 1) {
                // свечение поверх
                vertex(vc, pose, x0, y0, z0, c0, a0 * 0.6f);
                vertex(vc, pose, x1, y1, z1, c1, a1 * 0.6f);
                vertex(vc, pose, x1, y1 + h * 0.8f, z1, c1, 0f);
                vertex(vc, pose, x0, y0 + h * 0.8f, z0, c0, 0f);
                prev = p;
                i++;
                continue;
            }
            // тело ленты: низ плотный, к верху плавно гаснет (обычная прозрачность, видно и на снегу)
            // нижние две трети почти ровные, верхняя треть плавно гаснет
            float hm = h * 0.65f;
            vertex(vc, pose, x0, y0, z0, c0, a0 * 0.55f);
            vertex(vc, pose, x1, y1, z1, c1, a1 * 0.55f);
            vertex(vc, pose, x1, y1 + hm, z1, c1, a1 * 0.32f);
            vertex(vc, pose, x0, y0 + hm, z0, c0, a0 * 0.32f);
            vertex(vc, pose, x0, y0 + hm, z0, c0, a0 * 0.32f);
            vertex(vc, pose, x1, y1 + hm, z1, c1, a1 * 0.32f);
            vertex(vc, pose, x1, y1 + h, z1, c1, 0f);
            vertex(vc, pose, x0, y0 + h, z0, c0, 0f);
            // яркая кромка снизу
            vertex(vc, pose, x0, y0 - 0.025f, z0, c0, a0);
            vertex(vc, pose, x1, y1 - 0.025f, z1, c1, a1);
            vertex(vc, pose, x1, y1 + 0.035f, z1, c1, a1);
            vertex(vc, pose, x0, y0 + 0.035f, z0, c0, a0);
            prev = p;
            i++;
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        vc.addVertex(pose, x, y, z).setColor((a << 24) | (rgb & 0xFFFFFF));
    }

    // ---------------------------------------------------------------- частицы

    private ParticleOptions particle() {
        return switch (this.particleType.index()) {
            case 0 -> new DustParticleOptions(Mth.hsvToRgb((this.ticks * 3 % 360) / 360f, 0.85f, 1f), 1.0f);
            case 1 -> new DustParticleOptions(UiTheme.accent() & 0xFFFFFF, 1.0f);
            case 2 -> ParticleTypes.END_ROD;
            case 3 -> ParticleTypes.FLAME;
            case 4 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 5 -> ParticleTypes.ENCHANT;
            default -> ParticleTypes.CLOUD;
        };
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;

        if (level == null || mc.player == null || this.style.index() != 1) {
            return;
        }

        this.ticks++;
        int count = Math.max(1, Math.round(this.density.get()));
        double lift = this.height.get();

        for (Player player : level.players()) {
            if (player != mc.player && !this.others.get()) {
                continue;
            }

            Vec3 now = player.position();
            Vec3 last = this.lastPositions.put(player.getUUID(), now);

            // Шлейф только у движущихся: стоящий на месте игрок следов не оставляет
            if (last == null || last.distanceToSqr(now) < 0.0004 || player.isSpectator() || player.isInvisibleTo(mc.player)) {
                continue;
            }

            for (int i = 0; i < count; i++) {
                double t = i / (double) count; // равномерно по пройденному отрезку
                double x = last.x + (now.x - last.x) * t + (this.random.nextDouble() - 0.5) * 0.25;
                double y = last.y + (now.y - last.y) * t + lift + (this.random.nextDouble() - 0.5) * 0.1;
                double z = last.z + (now.z - last.z) * t + (this.random.nextDouble() - 0.5) * 0.25;
                ModParticles.spawn(this.particle(), x, y, z, 0.0, 0.005, 0.0);
            }
        }

        if (this.ticks % 200 == 0 && this.lastPositions.size() > 64) {
            this.lastPositions.clear(); // забываем ушедших игроков
        }
    }
}
