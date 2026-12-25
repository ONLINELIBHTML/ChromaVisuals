package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.mixin.LevelWeatherAccessor;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Радуга после дождя и падающие звёзды. Только у вас на экране. */
public final class SkyExtrasModules {

    private SkyExtrasModules() {
    }

    private static float dayTime(ClientLevel level) {
        return Math.floorMod(level.getDefaultClockTime(), 24000L);
    }

    /** Радуга напротив солнца, когда кончается дождь. */
    public static final class RainbowModule extends Module {
        private static final int[] BANDS = {0xFF3030, 0xFF8A20, 0xFFE830, 0x40E040, 0x3090FF, 0x5040E0, 0x9A40D0};
        private static final float RADIUS = 72f;

        private final ModeSetting when = register(new ModeSetting("When", "When the rainbow shows up", new String[]{"After Rain", "Always"}, 0));
        private final NumberSetting duration = register(new NumberSetting("Duration", "How long it stays after the rain", 30, 300, 10, 120, "s"));
        private final NumberSetting brightness = register(new NumberSetting("Brightness", "How bright it is", 10, 100, 5, 45, "%"));

        private boolean wasRaining, ended;
        private long rainEnded;
        private ClientLevel world;

        public RainbowModule() {
            super("Rainbow", "Rainbow after the rain", Category.EFFECTS, false);
            WorldDraw.addSky(this::render);
        }

        @Override
        public void onTick() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || level.dimension() != Level.OVERWORLD) { reset(); return; }
            boolean raining = ((LevelWeatherAccessor) level).chromavisuals$rainLevel() > 0.2f;
            if (world != level) {
                reset(); world = level; wasRaining = raining;
                return;
            }
            if (wasRaining && !raining) {
                rainEnded = System.nanoTime();
                ended = true;
            }
            if (raining) ended = false;
            wasRaining = raining;
        }

        @Override
        protected void onDisable() { reset(); }

        private void reset() { world = null; wasRaining = ended = false; }

        private float strength(ClientLevel level) {
            float t = dayTime(level);
            if (t > 12000 && t < 23500) {
                return 0f;
            }
            if (this.when.index() == 1) {
                return 1f;
            }
            float rain = ((LevelWeatherAccessor) level).chromavisuals$rainLevel();
            if (!ended || world != level) {
                // дождь стихает: радуга понемногу проявляется
                return rain < 0.6f && rain > 0f ? (0.6f - rain) / 0.6f : 0f;
            }
            float age = Math.max(0f, (System.nanoTime() - rainEnded) / 1e9f);
            float life = this.duration.get();
            if (age > life) {
                return 0f;
            }
            return Math.min(1f, (life - age) / 15f);
        }

        private void render(WorldDraw.Frame f) {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            if (!this.isEnabled() || level == null || level.dimension() != Level.OVERWORLD) {
                return;
            }
            float s = this.strength(level) * this.brightness.get() / 100f;
            if (s <= 0.01f) {
                return;
            }
            // солнце: восход на востоке (+X) в 0, зенит в 6000
            double sunAngle = dayTime(level) / 24000.0 * Math.PI * 2;
            Vector3f anti = new Vector3f((float) -Math.cos(sunAngle), (float) -Math.sin(sunAngle), 0f).normalize();
            Vector3f u = new Vector3f(0, 0, 1);
            Vector3f v = new Vector3f(anti).cross(u).normalize();
            VertexConsumer vc = f.glow();
            PoseStack.Pose pose = f.pose;
            int segments = switch (NeonStudioModule.detailLevel()) { case 0 -> 32; case 1 -> 64; default -> 96; };
            float bandWidth = (float) Math.toRadians(1.6);
            float inner = (float) Math.toRadians(42) - bandWidth * BANDS.length;
            for (int b = 0; b < BANDS.length; b++) {
                float r0 = inner + bandWidth * (BANDS.length - 1 - b);
                float r1 = r0 + bandWidth;
                int alpha = Math.round(255 * s);
                int col = (alpha << 24) | BANDS[b];
                for (int i = 0; i < segments; i++) {
                    double p0 = Math.PI * 2 * i / segments;
                    double p1 = Math.PI * 2 * (i + 1) / segments;
                    Vector3f a0 = dir(anti, u, v, r0, p0);
                    Vector3f a1 = dir(anti, u, v, r0, p1);
                    Vector3f b1 = dir(anti, u, v, r1, p1);
                    Vector3f b0 = dir(anti, u, v, r1, p0);
                    if (a0.y < -0.02f && a1.y < -0.02f) {
                        continue;
                    }
                    vc.addVertex(pose, a0.x, a0.y, a0.z).setColor(col);
                    vc.addVertex(pose, a1.x, a1.y, a1.z).setColor(col);
                    vc.addVertex(pose, b1.x, b1.y, b1.z).setColor(col);
                    vc.addVertex(pose, b0.x, b0.y, b0.z).setColor(col);
                }
            }
        }

        private static Vector3f dir(Vector3f c, Vector3f u, Vector3f v, float radius, double phi) {
            float cr = (float) Math.cos(radius);
            float sr = (float) Math.sin(radius);
            float cp = (float) Math.cos(phi);
            float sp = (float) Math.sin(phi);
            return new Vector3f(
                    c.x * cr + (u.x * cp + v.x * sp) * sr,
                    c.y * cr + (u.y * cp + v.y * sp) * sr,
                    c.z * cr + (u.z * cp + v.z * sp) * sr).mul(RADIUS);
        }
    }

    /** Падающие звёзды ночью при ясном небе. */
    public static final class ShootingStarsModule extends Module {
        private final NumberSetting frequency = register(new NumberSetting("Frequency", "How often stars fall", 1, 10, 1, 4, ""));

        private record Star(float sx, float sy, float sz, float dx, float dy, float dz, long born) {}
        private final List<Star> stars = new ArrayList<>();
        private final Random random = new Random();
        private ClientLevel world;

        public ShootingStarsModule() {
            super("Shooting Stars", "Shooting stars at night", Category.EFFECTS, false);
            WorldDraw.addSky(this::render);
        }

        @Override
        protected void onDisable() { stars.clear(); world = null; }

        @Override
        public void onTick() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != world) {
                stars.clear(); world = level;
            }
            if (level == null || level.dimension() != Level.OVERWORLD) {
                stars.clear();
                return;
            }
            long now = System.nanoTime();
            stars.removeIf(s -> now - s.born >= 1_100_000_000L || now - s.born < 0);
            int cap = 2 + 2 * NeonStudioModule.detailLevel();
            while (stars.size() > cap) stars.remove(0);
            if (stars.size() >= cap) return;
            float t = dayTime(level);
            boolean night = t > 13000 && t < 23000;
            boolean clear = ((LevelWeatherAccessor) level).chromavisuals$rainLevel() < 0.2f;
            if (night && clear && random.nextFloat() < frequency.get() * 0.006f) {
                double yaw = random.nextDouble() * Math.PI * 2;
                double pitch = Math.toRadians(25 + random.nextDouble() * 45);
                double heading = random.nextDouble() * Math.PI * 2;
                float sx = (float)(Math.cos(yaw) * Math.cos(pitch));
                float sy = (float)Math.sin(pitch);
                float sz = (float)(Math.sin(yaw) * Math.cos(pitch));
                float dx = (float)Math.cos(heading) * 0.8f;
                float dz = (float)Math.sin(heading) * 0.8f;
                stars.add(new Star(sx, sy, sz, dx, -0.45f, dz, now));
            }
        }

        private void render(WorldDraw.Frame f) {
            Minecraft mc = Minecraft.getInstance();
            if (!isEnabled() || world == null || mc.level != world || stars.isEmpty()) return;
            long now = System.nanoTime();
            VertexConsumer vc = null;
            int limit = Math.min(stars.size(), 2 + 2 * NeonStudioModule.detailLevel());
            for (int i = stars.size() - 1; i >= stars.size() - limit; i--) {
                Star s = stars.get(i);
                float age = (now - s.born) / 1e9f;
                var trail = ShootingStarPath.sample(s.sx, s.sy, s.sz, s.dx, s.dy, s.dz, age);
                if (trail == null) continue;
                if (vc == null) vc = f.glow();
                var h = trail.head(); var tl = trail.tail(); var side = trail.side();
                int headCol = (Math.round(240 * trail.fade()) << 24) | 0xFFFFFF;
                int tailCol = 0x00A0C8FF;
                vc.addVertex(f.pose, tl.x(), tl.y(), tl.z()).setColor(tailCol);
                vc.addVertex(f.pose, h.x() - side.x(), h.y() - side.y(), h.z() - side.z()).setColor(headCol);
                vc.addVertex(f.pose, h.x() + side.x(), h.y() + side.y(), h.z() + side.z()).setColor(headCol);
                vc.addVertex(f.pose, tl.x(), tl.y(), tl.z()).setColor(tailCol);
            }
        }
    }
}
