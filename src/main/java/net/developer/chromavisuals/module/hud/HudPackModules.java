package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.media.AudioMeter;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.time.LocalTime;

/** Небольшие HUD-элементы. */
public final class HudPackModules {

    private HudPackModules() {
    }

    /** Общая логика перетаскиваемого элемента: X/Y = -1 значит позиция по умолчанию. */
    abstract static class DraggableHud extends Module implements HudDraggable {
        private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", -1, 4000, 1, -1, " px"));
        private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", -1, 4000, 1, -1, " px"));

        DraggableHud(String name, String desc) {
            this(name, desc, false);
        }

        DraggableHud(String name, String desc, boolean defaultEnabled) {
            super(name, desc, Category.HUD, defaultEnabled);
            this.x.setVisible(false);
            this.y.setVisible(false);
        }

        abstract int defaultX(int sw);

        abstract int defaultY(int sh);

        @Override
        public String hudLabel() {
            return this.name();
        }

        @Override
        public int hudX() {
            int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth();
            int v = Math.round(this.x.get());
            return HudViewport.clampPosition(v<0?defaultX(sw):v,sw,hudWidth(),hudScale());
        }

        @Override
        public int hudY() {
            int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
            int v = Math.round(this.y.get());
            return HudViewport.clampPosition(v<0?defaultY(sh):v,sh,hudHeight(),hudScale());
        }

        @Override
        public void setHudPosition(int hx, int hy) {
            this.x.set(hx);
            this.y.set(hy);
        }

        boolean hidden() {
            Minecraft mc = Minecraft.getInstance();
            return mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled;
        }
    }

    /** Эквалайзер музыки, которая играет на компьютере. */
    public static final class SpectrumHudModule extends DraggableHud {
        private final NumberSetting bars = register(new NumberSetting("Bars", "Number of bars", 8, 48, 1, 24, ""));
        private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", "Color bars by frequency", true));
        private float[] smooth = new float[0];
        private long sampled;

        public SpectrumHudModule() {
            super("Spectrum HUD", "Small music equalizer (Windows)");
        }

        @Override
        protected void onEnable() {
            AudioMeter.acquire();
        }

        @Override
        protected void onDisable() {
            AudioMeter.release();
            java.util.Arrays.fill(smooth,0f);sampled=0;
        }

        @Override
        int defaultX(int sw) {
            return 4;
        }

        @Override
        int defaultY(int sh) {
            return sh - this.hudHeight() - 4;
        }

        @Override
        public int hudWidth() {
            return Math.round(this.bars.get()) * 4 + 8;
        }

        @Override
        public int hudHeight() {
            return 34;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (this.hidden()) {
                return;
            }
            int n = Math.round(this.bars.get());
            if (this.smooth.length != n) {
                this.smooth = new float[n];
            }
            int px = this.hudX();
            int py = this.hudY();
            HudStyle.panel(g, px, py, this.hudWidth(), this.hudHeight(), 1f);
            boolean spec = AudioMeter.spectrumAvailable();
            boolean local=net.developer.chromavisuals.media.player.MusicPlayer.isPlaying()
                    && net.developer.chromavisuals.media.player.MusicPlayer.current()!=null;
            float peak=local?net.developer.chromavisuals.media.player.MusicPlayer.level():AudioMeter.peak();
            if(local)spec=false; // local decoder exposes amplitude, not frequency bands
            long now=System.nanoTime();
            float dt=sampled==0?0.016f:Math.max(0,Math.min(0.25f,(now-sampled)/1e9f));
            sampled=now;
            for (int i = 0; i < n; i++) {
                float x = n == 1 ? 0 : i / (float) (n - 1);
                float v=CooldownClock.unit(spec?AudioMeter.band(x):peak);
                float k=(float)-Math.expm1(-dt/(v>smooth[i]?0.07:0.25));
                smooth[i]+=(v-smooth[i])*k;
                int h = Math.max(1, Math.round(this.smooth[i] * 26));
                int color = this.rainbow.get() ? 0xFF000000 | Mth.hsvToRgb(0.62f - x * 0.62f, 0.7f, 1f) : UiTheme.hudAccent();
                int bx = px + 4 + i * 4;
                g.fill(bx, py + 30 - h, bx + 3, py + 30, color);
            }
        }
    }

    /** Круглые часы со стрелками: игровое или реальное время. */
    public static final class AnalogClockModule extends DraggableHud {
        private final ModeSetting source = register(new ModeSetting("Time", "Which time to show", new String[]{"Game", "Real"}, 0));
        private final NumberSetting size = register(new NumberSetting("Size", "Clock diameter", 24, 96, 2, 44, " px"));

        public AnalogClockModule() {
            super("Analog Clock", "Round clock with hands");
        }

        @Override
        int defaultX(int sw) {
            return sw - this.hudWidth() - 4;
        }

        @Override
        int defaultY(int sh) {
            return 4;
        }

        @Override
        public int hudWidth() {
            return Math.round(this.size.get());
        }

        @Override
        public int hudHeight() {
            return this.hudWidth();
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (this.hidden() || mc.level == null) {
                return;
            }
            double hours;
            double minutes;
            if (this.source.index() == 1) {
                LocalTime t = LocalTime.now();
                minutes = t.getMinute() + t.getSecond() / 60.0;
                hours = t.getHour() % 12 + minutes / 60.0;
            } else {
                // игровое время: 0 тиков = 6:00
                double total = ((mc.level.getDefaultClockTime() + 6000) % 24000L) / 1000.0;
                hours = total % 12;
                minutes = (total % 1) * 60;
            }
            int d = this.hudWidth();
            int px = this.hudX();
            int py = this.hudY();
            float cx = px + d / 2f;
            float cy = py + d / 2f;
            UiTheme.rrect(g, px, py, d, d, d / 2, 0xC0101320);
            UiTheme.rrectBorder(g, px, py, d, d, d / 2, 0x40FFFFFF);
            float r = d / 2f - 3;
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                float len = i % 3 == 0 ? 4 : 2;
                UiTheme.line(g, cx + (float) Math.sin(a) * (r - len), cy - (float) Math.cos(a) * (r - len),
                        cx + (float) Math.sin(a) * r, cy - (float) Math.cos(a) * r, 1f, 0xA0FFFFFF);
            }
            double ha = hours / 12 * Math.PI * 2;
            double ma = minutes / 60 * Math.PI * 2;
            UiTheme.line(g, cx, cy, cx + (float) Math.sin(ha) * r * 0.5f, cy - (float) Math.cos(ha) * r * 0.5f, 2f, 0xFFF1F3FA);
            UiTheme.line(g, cx, cy, cx + (float) Math.sin(ma) * r * 0.8f, cy - (float) Math.cos(ma) * r * 0.8f, 1.2f, UiTheme.hudAccent());
            g.fill(Math.round(cx) - 1, Math.round(cy) - 1, Math.round(cx) + 1, Math.round(cy) + 1, 0xFFFFFFFF);
        }
    }

    /** Номера слотов над хотбаром. */
    public static final class HotbarNumbersModule extends Module {
        private final BooleanSetting selectedOnly = register(new BooleanSetting("Selected Only", "Show only the number of the selected slot", false));

        public HotbarNumbersModule() {
            super("Hotbar Numbers", "Key numbers on hotbar slots", Category.HUD, false);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            // в инвентаре и других окнах номера не нужны, они только лезут поверх
            if (net.developer.chromavisuals.client.ChromaVisualsClient.screenHidesHud(mc)
                    && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {
                return;
            }
            if (p == null || mc.options.hideGui || p.isSpectator()) {
                return;
            }
            int sel = p.getInventory().getSelectedSlot();
            int left = g.guiWidth() / 2 - 91;
            int top = g.guiHeight() - 22;
            g.nextStratum();
            for (int i = 0; i < 9; i++) {
                if (this.selectedOnly.get() && i != sel) {
                    continue;
                }
                int color = i == sel ? 0xFFFFE066 : 0xB0FFFFFF;
                ModFont.draw(g, mc.font, Integer.toString(i + 1), left + i * 20 + 3, top + 3, color, true);
            }
        }
    }

    /** Полоса прогресса игрового дня с солнцем и луной. */
    public static final class DayProgressModule extends DraggableHud {
        public DayProgressModule() {
            super("Day Progress", "Day and night progress bar");
        }

        @Override
        int defaultX(int sw) {
            return sw / 2 - this.hudWidth() / 2;
        }

        @Override
        int defaultY(int sh) {
            return 4;
        }

        @Override
        public int hudWidth() {
            return 120;
        }

        @Override
        public int hudHeight() {
            return 10;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (this.hidden() || mc.level == null) {
                return;
            }
            int px = this.hudX();
            int py = this.hudY();
            int w = this.hudWidth();
            long t = mc.level.getDefaultClockTime() % 24000L;
            // день 0..12000, ночь 12000..24000; на полосе слева день, справа ночь
            float f = t / 24000f;
            UiTheme.rrect(g, px, py + 3, w / 2, 4, 2, 0xC0F2C14E);
            UiTheme.rrect(g, px + w / 2, py + 3, w - w / 2, 4, 2, 0xC03A4A8C);
            int mx = px + Math.round(f * w);
            boolean day = t < 12000;
            UiTheme.rrect(g, mx - 4, py + 1, 8, 8, 4, day ? 0xFFFFE27A : 0xFFDDE4FF);
            UiTheme.rrectBorder(g, mx - 4, py + 1, 8, 8, 4, 0x80000000);
        }
    }

    /** Прицел в виде от третьего лица: показывает, куда вы на самом деле смотрите. */
    public static final class ThirdPersonCrosshairModule extends Module {
        private final double[] proj = new double[3];

        public ThirdPersonCrosshairModule() {
            super("F5 Crosshair", "Crosshair in third person", Category.HUD, false);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.options.hideGui || mc.options.getCameraType().isFirstPerson() || !WorldProjector.begin(mc)) {
                return;
            }
            float partial = delta.getGameTimeDeltaPartialTick(true);
            HitResult hit = mc.hitResult;
            Vec3 target = hit != null && hit.getType() != HitResult.Type.MISS
                    ? hit.getLocation()
                    : p.getEyePosition(partial).add(p.getViewVector(partial).scale(24));
            if (!WorldProjector.project(target.x, target.y, target.z, this.proj)) {
                return;
            }
            int x = (int) Math.round(this.proj[0]);
            int y = (int) Math.round(this.proj[1]);
            int color = hit != null && hit.getType() == HitResult.Type.ENTITY ? 0xFFFF5A5A : 0xE0FFFFFF;
            g.fill(x - 4, y, x - 1, y + 1, color);
            g.fill(x + 2, y, x + 5, y + 1, color);
            g.fill(x, y - 4, x + 1, y - 1, color);
            g.fill(x, y + 2, x + 1, y + 5, color);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }
}
