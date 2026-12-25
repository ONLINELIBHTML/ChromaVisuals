package net.developer.chromavisuals.client;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.media.player.MusicPlayer;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.IdentityHashMap;
import java.util.Map;

public final class ChromaEngine {
    private ChromaEngine() {}
    public static final FrameMeter meter = new FrameMeter();
    private static final Map<Module,Double> costs = new IdentityHashMap<>();
    private static long previous, nextLabel;
    private static float beat;
    private static String stats = "";
    private static String lastResult = "";
    private static long showUntil;
    public static float beat() { return beat; }
    public static String stats() { return stats; }
    public static boolean lowMemory() { return Runtime.getRuntime().maxMemory() <= 2304L*1024*1024; }

    public static void benchmark() {
        costs.clear();
        lastResult="";
        showUntil=0;
        meter.start();
    }

    public static void record(Module m,long start) {
        if (start == 0) return;
        double micros = (System.nanoTime()-start)/1000.0;
        costs.merge(m,micros,(a,b)->0.9*a+0.1*b);
    }

    public static String cost(Module m) {
        Double value = costs.get(m);
        if (value == null) return "";
        return "  ·  " + Math.round(value) + " µs CPU";
    }

    public static void frame(Minecraft mc, GuiGraphicsExtractor g) {
        long now = System.nanoTime();
        boolean active = mc.player != null && mc.screen == null && mc.isWindowActive() && !mc.isPaused();
        float dt = previous==0 ? 0.016f : Math.min(0.12f,(now-previous)/1e9f);
        previous = now;
        float input = ModConfig.musicPulse && MusicPlayer.isPlaying() ? Math.min(1,MusicPlayer.level()*1.6f) : 0;
        beat += (input-beat)*Math.min(1,dt*(input>beat?22:6));
        meter.frame(now,active);
        if (now>=nextLabel) {
            var rt = Runtime.getRuntime();
            stats = mc.getFps()+" FPS   ·   "+(rt.totalMemory()-rt.freeMemory())/1048576+" / "+rt.maxMemory()/1048576+" MB";
            nextLabel = now + 500_000_000L;
        }
        if (!meter.result().equals(lastResult)) {
            lastResult=meter.result();
            showUntil=now+6_000_000_000L;
        }
        if (!active || mc.options.hideGui || !ModConfig.hudEnabled) return;
        String label = meter.running() ? "Benchmark  ·  "+meter.seconds()+" s  ·  "+stats
                : now<showUntil ? lastResult : "";
        if (label.isEmpty()) return;
        int w = ModFont.width(mc.font,label);
        int x = (g.guiWidth()-w)/2;
        g.fill(x-6,34,x+w+6,50,0xDB0C1022);
        ModFont.draw(g,mc.font,label,x,38,0xFF93F9ED,false);
    }
}
