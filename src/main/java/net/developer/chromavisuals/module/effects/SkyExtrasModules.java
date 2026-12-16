package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.mixin.LevelWeatherAccessor;
import net.developer.chromavisuals.client.render.WorldDraw;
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
        return level.getDefaultClockTime() % 24000L;
    }

    /** Радуга напротив солнца, когда кончается дождь. */
    public static final class RainbowModule extends Module {
        private static final int[] BANDS = {0xFF3030, 0xFF8A20, 0xFFE830, 0x40E040, 0x3090FF, 0x5040E0, 0x9A40D0};
        private static final float RADIUS = 72f;

        private final ModeSetting when = register(new ModeSetting("When", "When the rainbow shows up", new String[]{"After Rain", "Always"}, 0));
        private final NumberSetting duration = register(new NumberSetting("Duration", "How long it stays after the rain", 30, 300, 10, 120, "s"));
        private final NumberSetting brightness = register(new NumberSetting("Brightness", "How bright it is", 10, 100, 5, 45, "%"));

        private boolean wasRaining;
        private long rainEnded = -1;

        public RainbowModule() {
            super("Rainbow", "A rainbow in the sky after the rain, opposite the sun", Category.EFFECTS, false);
            WorldDraw.addSky(this::render);
        }

        @Override
        public void onTick() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            boolean raining = ((LevelWeatherAccessor) level).chromavisuals$rainLevel() > 0.2f;
            if (this.wasRaining && !raining) {
                this.rainEnded = System.currentTimeMillis();
            }
            if (raining) {
                this.rainEnded = -1;
            }
            this.wasRaining = raining;
        }

        private float strength(ClientLevel level) {
            float t = dayTime(level);
            if (t > 12000 && t < 23500) {
                return 0f;
            }
            if (this.when.index() == 1) {
                return 1f;
            }
            float rain = ((LevelWeatherAccessor) level).chromavisuals$rainLevel();
            if (this.rainEnded < 0) {
                // дождь стихает: радуга понемногу проявляется
                return rain < 0.6f && rain > 0f ? (0.6f - rain) / 0.6f : 0f;
            }
            float age = (System.currentTimeMillis() - this.rainEnded) / 1000f;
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
            int segments = 96;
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
        private static final float RADIUS = 70f;

        private final NumberSetting frequency = register(new NumberSetting("Frequency", "How often stars fall", 1, 10, 1, 4, ""));

        private final List<float[]> stars = new ArrayList<>();
        private final Random random = new Random();

        public ShootingStarsModule() {
            super("Shooting Stars", "Shooting stars streak across the night sky", Category.EFFECTS, false);
            WorldDraw.addSky(this::render);
        }

        @Override
        public void onTick() {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || level.dimension() != Level.OVERWORLD) {
                this.stars.clear();
                return;
            }
            float t = dayTime(level);
            boolean night = t > 13000 && t < 23000;
            boolean clear = ((LevelWeatherAccessor) level).chromavisuals$rainLevel() < 0.2f;
            if (night && clear && this.random.nextFloat() < this.frequency.get() * 0.006f) {
                double yaw = this.random.nextDouble() * Math.PI * 2;
                double pitch = Math.toRadians(25 + this.random.nextDouble() * 45);
                double heading = this.random.nextDouble() * Math.PI * 2;
                // x, y, z старта; направление движения; время рождения
                float sx = (float) (Math.cos(yaw) * Math.cos(pitch));
                float sy = (float) Math.sin(pitch);
                float sz = (float) (Math.sin(yaw) * Math.cos(pitch));
                float dx = (float) Math.cos(heading) * 0.8f;
                float dy = -0.45f;
                float dz = (float) Math.sin(heading) * 0.8f;
                this.stars.add(new float[]{sx, sy, sz, dx, dy, dz, System.currentTimeMillis() % 1_000_000L});
            }
        }

        private void render(WorldDraw.Frame f) {
            if (!this.isEnabled() || this.stars.isEmpty()) {
                return;
            }
            VertexConsumer vc = f.glow();
            long now = System.currentTimeMillis() % 1_000_000L;
            this.stars.removeIf(s -> now - (long) s[6] > 1100 || now < s[6]);
            for (float[] s : this.stars) {
                float age = (now - s[6]) / 1000f;
                float head = Math.min(1f, age / 0.7f) * 0.35f;
                float tail = Math.max(0f, head - 0.18f);
                float fade = age < 0.7f ? 1f : Math.max(0f, 1f - (age - 0.7f) / 0.4f);
                Vector3f h = point(s, head);
                Vector3f tl = point(s, tail);
                Vector3f side = new Vector3f(h).sub(tl).cross(h).normalize().mul(0.35f);
                int headCol = (Math.round(240 * fade) << 24) | 0xFFFFFF;
                int tailCol = 0x00A0C8FF;
                vc.addVertex(f.pose, tl.x, tl.y, tl.z).setColor(tailCol);
                vc.addVertex(f.pose, h.x - side.x, h.y - side.y, h.z - side.z).setColor(headCol);
                vc.addVertex(f.pose, h.x + side.x, h.y + side.y, h.z + side.z).setColor(headCol);
                vc.addVertex(f.pose, tl.x, tl.y, tl.z).setColor(tailCol);
            }
        }

        private static Vector3f point(float[] s, float k) {
            return new Vector3f(s[0] + s[3] * k, s[1] + s[4] * k, s[2] + s[5] * k).normalize().mul(RADIUS);
        }
    }
}
