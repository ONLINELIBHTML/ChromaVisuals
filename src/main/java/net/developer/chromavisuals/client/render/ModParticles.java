package net.developer.chromavisuals.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;

/**
 * Частицы функций мода (Trails, Ambient Mist, Winter, Jump/Landing Effect, Hit Color, Particle Theme...).
 * <p>
 * Обычный {@code level.addParticle} у игры выбрасывает частицы, если в настройках стоит
 * "Частицы: минимум/меньше" или частица дальше 32 блоков, а Optimization ещё и прореживает их.
 * Для эффектов мода действует отдельный лимит на тик до преобразования в свечение.
 * Общий предел частиц игры (16384) при этом сохраняется.
 */
public final class ModParticles {

    private static int depth;

    private ModParticles() {
    }

    public static boolean spawning() {
        return depth > 0;
    }

    public static void spawn(ParticleOptions options, double x, double y, double z, double xd, double yd, double zd) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.particleEngine == null || options==null || !Double.isFinite(x+y+z+xd+yd+zd)) {
            return;
        }
        if (!net.developer.chromavisuals.module.effects.OptimizationModule.allowModParticle()) return;
        try {
            if (GlowFx.convert(options, x, y, z, xd, yd, zd)) return;
        } catch (RuntimeException ignored) {
            // A custom particle unsupported by the glow conversion keeps its vanilla rendering.
        }
        depth++;
        try {
            mc.particleEngine.createParticle(options, x, y, z, xd, yd, zd);
        } catch (RuntimeException e) {
            // частица этого типа не создаётся в текущем мире - пропускаем
        } finally {
            depth--;
        }
    }
}
