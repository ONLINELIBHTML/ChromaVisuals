package net.developer.chromavisuals.client.render;

import net.minecraft.client.renderer.GameRenderer;

/** Пост-эффекты после руки (bloom и цветофильтр) - всё делает собственный конвейер {@link WorldFx}. */
public final class PostEffects {

    private PostEffects() {
    }

    public static void apply(GameRenderer renderer) {
        WorldFx.applyPost();
    }

    /** Сброс ошибок (например, после смены настроек), чтобы эффект попробовал включиться снова. */
    public static void retry() {
        WorldFx.retry();
    }
}
