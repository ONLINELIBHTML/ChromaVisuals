package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Трейлы: за игроком тянется светящаяся лента с плавным затуханием (как в современных визуалах).
 * Старый вариант из частиц остался отдельным стилем.
 */
public class TrailsModule extends Module {

    private final ModeSetting style = register(new ModeSetting(
            "Style", "Ribbon: glowing band; Electric: energy filaments; Prism: a holographic braid",
            new String[]{"Ribbon", "Particles", "Twin Flow", "Electric", "Liquid", "Prism"}, 2));
    private final ModeSetting colors = register(new ModeSetting(
            "Colors", "Color of the trail",
            new String[]{"Rainbow", "Accent Color", "Custom", "Gradient", "Studio"}, 4));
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

    private static final class Ribbon {
        final TrailHistory history = new TrailHistory();
        final TrailHistory.Point[] points = new TrailHistory.Point[TrailHistory.MAX_POINTS];
        final PrismTrailMesh mesh = new PrismTrailMesh();
        int count;
    }

    private final Map<UUID, Ribbon> ribbons = new HashMap<>();
    private final Map<UUID, Vec3> lastPositions = new HashMap<>();
    private final Random random = new Random();
    private int ticks;
    private final List<Ribbon> visible = new ArrayList<>();
    private final Set<UUID> retained = new HashSet<>();
    private int lastStyle = -1;
    private ClientLevel historyLevel;
    private Player historyPlayer;


    public TrailsModule() {
        super("Trails", "Glowing ribbon behind you", Category.EFFECTS, false);
        WorldDraw.add(this::renderRibbons);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> resetSession());
    }

    @Override
    protected void onDisable() {
        resetSession();
    }

    private void resetSession() {
        clearHistory();
        historyLevel = null;
        historyPlayer = null;
        lastStyle = -1;
    }

    private void clearHistory() {
        this.lastPositions.clear();
        this.ribbons.clear();
        this.visible.clear();
        this.retained.clear();
    }

    private void syncHistory(ClientLevel level, Player local) {
        if (historyLevel != level || historyPlayer != local || lastStyle != style.index()) {
            clearHistory();
            historyLevel = level;
            historyPlayer = local;
            lastStyle = style.index();
        }
    }

    private boolean eligible(Player player, Player local, int radius) {
        return player != null && !player.isSpectator() && !player.isInvisibleTo(local)
                && (player == local || player.distanceToSqr(local) <= radius * radius
                && net.developer.chromavisuals.client.LegitVisibility.canSee(player));
    }

    private boolean prismStyle() {
        return style.index() == 3 || style.index() == 5;
    }

    // ---------------------------------------------------------------- лента

    private int colorAt(float t, long now) {
        return switch (this.colors.index()) {
            case 1 -> UiTheme.accent();
            case 2 -> this.color1.argb();
            case 4 -> NeonStudioModule.spectrum(t);
            case 3 -> UiTheme.lerpColor(this.color1.argb(), this.color2.argb(), t);
            default -> 0xFF000000 | Mth.hsvToRgb((Math.floorMod(now, 4000) / 4000f + t * 0.6f) % 1f, 0.8f, 1f);
        };
    }

    private void renderRibbons(WorldDraw.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!this.isEnabled()) return;
        syncHistory(level, mc.player);
        if (this.style.index() == 1 || level == null || mc.player == null) return;
        if (mc.options.hideGui) {
            clearHistory();
            return;
        }

        long now = System.nanoTime() / 1_000_000L;
        long life = Math.round(this.length.get() * 1000);
        int tier = NeonStudioModule.detailLevel();
        int radius = 24 + 12 * tier;
        boolean prism = prismStyle();
        visible.clear();
        retained.clear();

        // Local player always gets the first (larger) budget, regardless of level iteration order.
        if (eligible(mc.player, mc.player, radius)) collect(mc.player, true, f, tier, now, life, prism);
        if (others.get()) {
            int slots = TrailHistory.otherSlots(tier);
            for (Player player : level.players()) {
                if (slots <= 0) break;
                if (player == mc.player || !eligible(player, mc.player, radius)) continue;
                collect(player, false, f, tier, now, life, prism);
                slots--;
            }
        }
        // No stale entries for departed, invisible or over-budget players.
        ribbons.keySet().retainAll(retained);
        if (visible.isEmpty()) return;

        // Prepare once above; emit all ordinary quads, then the additive halo. Don't mix RenderTypes mid-layer.
        for (int pass = 0; pass < 2; pass++) {
            VertexConsumer vc = pass == 0 ? f.quads() : f.glow();
            for (Ribbon ribbon : visible) {
                if (prism) drawPrism(f, vc, pass, ribbon.mesh, tier);
                else drawRibbon(f, vc, pass, ribbon, now, life);
            }
        }
    }

    private void collect(Player player, boolean local, WorldDraw.Frame f, int tier, long now, long life, boolean prism) {
        UUID id = player.getUUID();
        retained.add(id);
        Ribbon ribbon = ribbons.computeIfAbsent(id, k -> new Ribbon());
        Vec3 pos = player.getPosition(f.partial);
        ribbon.history.sample(pos.x, pos.y, pos.z, now, life, TrailHistory.pointLimit(tier, local), 0.12 / (tier + 1));
        int previousCount = ribbon.count;
        ribbon.count = ribbon.history.snapshot(ribbon.points);
        if (previousCount > ribbon.count) Arrays.fill(ribbon.points, ribbon.count, previousCount, null);
        if (ribbon.count < 2) return;
        if (prism) {
            float bright = Math.min(1f, this.brightness.get() * (1f + 0.3f * net.developer.chromavisuals.client.ChromaEngine.beat()));
            PrismTrailMesh mesh = ribbon.mesh;
            mesh.prepare(ribbon.points, ribbon.count, now, life, f.cam.x, f.cam.y, f.cam.z,
                    this.width.get(), this.height.get(), bright, style.index() == 5);
            for (int i = 0; i < mesh.size; i++) {
                float t = i / (float)(mesh.size - 1);
                mesh.colors[i] = colorAt(1f - t, now);
                mesh.accents[i] = colorAt(t, now);
            }
        }
        visible.add(ribbon);
    }

    private void drawPrism(WorldDraw.Frame frame, VertexConsumer vc, int pass, PrismTrailMesh m, int tier) {
        PoseStack.Pose pose = frame.pose;
        boolean prism = style.index() == 5;
        for (int i = 1; i < m.size; i++) {
            int p = i - 1, c = i;
            if (pass == 0) {
                int c0 = UiTheme.lerpColor(m.colors[p], 0xFFFFFFFF, prism ? 0.24f : 0.66f);
                int c1 = UiTheme.lerpColor(m.colors[c], 0xFFFFFFFF, prism ? 0.24f : 0.66f);
                strip(vc, pose, m, p, c, 0, m.core, c0, c1, 0.94f);
                if (tier > 0) {
                    strip(vc, pose, m, p, c, -1, m.strand, m.accents[p], m.accents[c], 0.88f);
                    strip(vc, pose, m, p, c, 1, m.strand, m.colors[p], m.colors[c], 0.88f);
                }
            } else {
                // Bright center with a genuine per-vertex fade to the transparent outside edges.
                for (int side = -1; side <= 1; side += 2) {
                    vertex(vc, pose, m.x[p], m.y[p], m.z[p], m.colors[p], m.alpha[p] * 0.36f);
                    vertex(vc, pose, m.x[c], m.y[c], m.z[c], m.colors[c], m.alpha[c] * 0.36f);
                    edge(vc, pose, m, c, 0, side*m.glow[c], m.accents[c], 0f);
                    edge(vc, pose, m, p, 0, side*m.glow[p], m.accents[p], 0f);
                }
            }
        }
    }

    private static void strip(VertexConsumer vc, PoseStack.Pose pose, PrismTrailMesh m, int p, int c,
                              int side, float[] half, int from, int to, float intensity) {
        edge(vc, pose, m, p, side, -half[p], from, m.alpha[p]*intensity);
        edge(vc, pose, m, c, side, -half[c], to, m.alpha[c]*intensity);
        edge(vc, pose, m, c, side, half[c], to, m.alpha[c]*intensity);
        edge(vc, pose, m, p, side, half[p], from, m.alpha[p]*intensity);
    }

    private static void edge(VertexConsumer vc, PoseStack.Pose pose, PrismTrailMesh m, int i,
                             int side, float offset, int color, float alpha) {
        vertex(vc, pose, m.x[i] + side*m.ax[i] + offset*m.ux[i],
                m.y[i] + side*m.ay[i] + offset*m.uy[i], m.z[i] + side*m.az[i] + offset*m.uz[i],
                color, alpha);
    }

    private float wave(long at,int side,long now) {
        return switch (style.index()) {
            case 4 -> (float)Math.sin(at*0.007-now*0.004)+side*(0.55f+0.23f*(float)Math.sin(at*0.015));
            default -> (float)Math.sin(at*0.011)*side;
        };
    }

    private void drawRibbon(WorldDraw.Frame f, VertexConsumer vc, int pass, Ribbon ribbon, long now, long life) {
        TrailHistory.Point[] points = ribbon.points;
        if (ribbon.count < 2) {
            return;
        }
        PoseStack.Pose pose = f.pose;
        float h = this.width.get();
        float lift = this.height.get();
        float bright = Math.min(1f,this.brightness.get()*(1f+0.3f*net.developer.chromavisuals.client.ChromaEngine.beat()));
        int n = ribbon.count;
        for (int i = 1; i < n; i++) {
            TrailHistory.Point prev = points[i - 1], p = points[i];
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
            if (style.index() >= 2) {
                for (int side = -1; side <= 1; side += 2) {
                    float wave0 = wave(prev.at(),side,now);
                    float wave1 = wave(p.at(),side,now);
                    float cy0 = y0 + h*(0.38f + wave0*0.19f), cy1 = y1 + h*(0.38f + wave1*0.19f);
                    float width = pass == 0 ? 0.035f : 0.15f;
                    float intensity = pass == 0 ? 0.95f : 0.24f;
                    int left = side == 1 ? c0 : colorAt(t0, now);
                    int right = side == 1 ? c1 : colorAt(t1, now);
                    vertex(vc,pose,x0,cy0-width*t0,z0,left,a0*intensity);
                    vertex(vc,pose,x1,cy1-width*t1,z1,right,a1*intensity);
                    vertex(vc,pose,x1,cy1+width*t1,z1,right,a1*intensity);
                    vertex(vc,pose,x0,cy0+width*t0,z0,left,a0*intensity);
                }
                continue;
            }
            if (pass == 1) {
                // свечение поверх
                vertex(vc, pose, x0, y0, z0, c0, a0 * 0.6f);
                vertex(vc, pose, x1, y1, z1, c1, a1 * 0.6f);
                vertex(vc, pose, x1, y1 + h * 0.8f, z1, c1, 0f);
                vertex(vc, pose, x0, y0 + h * 0.8f, z0, c0, 0f);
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
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * (rgb >>> 24))));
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
        syncHistory(level, mc.player);
        if (level == null || mc.player == null || this.style.index() != 1) return;
        this.ticks++;
        int tier = NeonStudioModule.detailLevel();
        int radius = 24 + 12*tier;
        int count = Math.max(1, Math.round(this.density.get()));
        double lift = this.height.get();
        retained.clear();
        if (eligible(mc.player, mc.player, radius)) emitParticles(mc.player, count, lift);
        if (others.get()) {
            int slots = TrailHistory.otherSlots(tier);
            for (Player player : level.players()) {
                if (slots <= 0) break;
                if (player == mc.player || !eligible(player, mc.player, radius)) continue;
                emitParticles(player, count, lift);
                slots--;
            }
        }
        lastPositions.keySet().retainAll(retained);
    }

    private void emitParticles(Player player, int count, double lift) {
        Vec3 now = player.position();
        UUID id = player.getUUID();
        if (!Double.isFinite(now.x) || !Double.isFinite(now.y) || !Double.isFinite(now.z)) return;
        retained.add(id);
        Vec3 last = this.lastPositions.put(id, now);
        if (last == null || last.distanceToSqr(now) > 36 || last.distanceToSqr(now) < 0.0004) return;
        for (int i = 0; i < count; i++) {
            double t = i / (double) count;
            double x = last.x + (now.x - last.x) * t + (this.random.nextDouble() - 0.5) * 0.25;
            double y = last.y + (now.y - last.y) * t + lift + (this.random.nextDouble() - 0.5) * 0.1;
            double z = last.z + (now.z - last.z) * t + (this.random.nextDouble() - 0.5) * 0.25;
            ModParticles.spawn(this.particle(), x, y, z, 0.0, 0.005, 0.0);
        }
    }
}
