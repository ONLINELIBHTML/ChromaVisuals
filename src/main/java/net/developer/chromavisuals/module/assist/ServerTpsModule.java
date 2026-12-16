package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.Category;
import net.minecraft.client.Minecraft;

import java.util.Locale;

/**
 * Примерный TPS сервера: насколько быстро идёт игровое время по сравнению с реальным.
 * Ниже 20 - сервер не успевает (лагает).
 */
public class ServerTpsModule extends AssistModule {

    private long lastGameTime = -1;
    private long lastNanos;
    private double tps = 20;
    private Object world;

    public ServerTpsModule() {
        super("Server TPS", "Rough server speed: 20 is normal, lower means the server lags", Category.PERFORMANCE, false);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = System.nanoTime();
        long game = mc.level.getGameTime();
        if (mc.level != this.world || this.lastGameTime < 0) {
            this.world = mc.level;
            this.lastGameTime = game;
            this.lastNanos = now;
            this.tps = 20;
            return;
        }
        double seconds = (now - this.lastNanos) / 1.0e9;
        if (seconds >= 2.0) {
            double measured = Math.min(20.0, (game - this.lastGameTime) / seconds);
            this.tps = this.tps * 0.5 + measured * 0.5;
            this.lastGameTime = game;
            this.lastNanos = now;
        }
    }

    @Override
    public String line() {
        if (Minecraft.getInstance().isSingleplayer() && Minecraft.getInstance().isPaused()) {
            return "TPS: paused";
        }
        return String.format(Locale.ROOT, "TPS: %.1f", this.tps);
    }
}
