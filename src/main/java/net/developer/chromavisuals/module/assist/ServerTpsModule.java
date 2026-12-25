package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.api.module.Category;
import net.minecraft.client.Minecraft;

import java.util.Locale;

/** Approximate TPS derived from server time-sync packets; no fabricated 20 TPS while waiting. */
public class ServerTpsModule extends AssistModule {
    private final ServerCadence cadence = new ServerCadence();

    public ServerTpsModule() {
        super("Server TPS", "Server speed (20 is normal)", Category.PERFORMANCE, false);
    }

    @Override
    protected void onEnable() { cadence.reset(); }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        cadence.poll(mc.getConnection(), System.nanoTime(), InfoPackModules.ServerLagModule.lastTimePacket, mc.isPaused());
    }

    @Override
    public String line() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.getConnection() == null) return null;
        if (mc.isPaused()) return "TPS: paused";
        double tps = cadence.estimate(System.nanoTime());
        return Double.isFinite(tps) ? String.format(Locale.ROOT, "TPS: ~%.1f", tps) : "TPS: -";
    }
}
