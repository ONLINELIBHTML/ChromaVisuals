package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;

/** Ещё HUD-элементы. */
public final class HudPack2Modules {

    private HudPack2Modules() {
    }

    /** Маленькая фигурка вашего персонажа на экране. */
    public static final class PaperDollModule extends HudPackModules.DraggableHud {
        private final NumberSetting size = register(new NumberSetting("Size", "Model size", 16, 60, 1, 30, ""));
        private final BooleanSetting onlyAction = register(new BooleanSetting("Only When Active", "Show only while sprinting, sneaking, swimming or flying", false));

        public PaperDollModule() {
            super("Paper Doll", "A small model of your character on the screen");
        }

        @Override
        int defaultX(int sw) {
            return sw - this.hudWidth() - 6;
        }

        @Override
        int defaultY(int sh) {
            return sh - this.hudHeight() - 30;
        }

        @Override
        public int hudWidth() {
            return Math.round(this.size.get() * 1.4f);
        }

        @Override
        public int hudHeight() {
            return Math.round(this.size.get() * 2.4f);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (this.hidden() || p == null || mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {
                return;
            }
            if (this.onlyAction.get() && !(p.isSprinting() || p.isShiftKeyDown() || p.isSwimming() || p.isFallFlying() || p.getAbilities().flying)) {
                return;
            }
            int x = this.hudX();
            int y = this.hudY();
            int w = this.hudWidth();
            int h = this.hudHeight();
            // смотрит чуть в сторону, как в инвентаре
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x, y, x + w, y + h, Math.round(this.size.get()), 0.0625f,
                    x + w / 2f + 30, y + h / 3f, p);
        }
    }

    /** Свой текст на экране: ник, название стрима, напоминание. */
    public static final class CustomTextModule extends HudPackModules.DraggableHud {
        private final TextSetting text = register(new TextSetting("Text", "What to show", "ChromaVisuals", "your text", 64));
        private final ColorSetting color = register(new ColorSetting("Color", "Text color", 241, 243, 250, 255));
        private final BooleanSetting panel = register(new BooleanSetting("Panel", "Draw a panel behind the text", true));
        private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", "Animated rainbow color", false));

        public CustomTextModule() {
            super("Custom Text", "Your own text on the screen: a name, stream title or a reminder");
        }

        @Override
        int defaultX(int sw) {
            return sw / 2 - this.hudWidth() / 2;
        }

        @Override
        int defaultY(int sh) {
            return 18;
        }

        @Override
        public int hudWidth() {
            return ModFont.width(Minecraft.getInstance().font, this.text.get()) + 10;
        }

        @Override
        public int hudHeight() {
            return 16;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (this.hidden() || this.text.get().isBlank()) {
                return;
            }
            int x = this.hudX();
            int y = this.hudY();
            if (this.panel.get()) {
                HudStyle.panel(g, x, y, this.hudWidth(), this.hudHeight(), 1f);
            }
            int c = this.rainbow.get()
                    ? 0xFF000000 | net.minecraft.util.Mth.hsvToRgb((System.currentTimeMillis() % 4000L) / 4000f, 0.6f, 1f)
                    : this.color.argb();
            ModFont.draw(g, Minecraft.getInstance().font, this.text.get(), x + 5, y + 4, c, true);
        }
    }

    /** График пинга за последнюю минуту. */
    public static final class PingGraphModule extends HudPackModules.DraggableHud {
        private final int[] samples = new int[60];
        private int head;
        private int count;
        private long lastSample;

        public PingGraphModule() {
            super("Ping Graph", "A graph of your ping over the last minute, spikes are easy to see");
        }

        @Override
        int defaultX(int sw) {
            return sw - this.hudWidth() - 4;
        }

        @Override
        int defaultY(int sh) {
            return sh / 2 - this.hudHeight() / 2;
        }

        @Override
        public int hudWidth() {
            return 128;
        }

        @Override
        public int hudHeight() {
            return 44;
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() == null || mc.player == null || mc.isLocalServer()) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - this.lastSample < 1000) {
                return;
            }
            this.lastSample = now;
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info == null) {
                return;
            }
            this.samples[this.head] = info.getLatency();
            this.head = (this.head + 1) % this.samples.length;
            this.count = Math.min(this.samples.length, this.count + 1);
        }

        private static int pingColor(int ping) {
            return ping < 80 ? 0xFF5BDA6A : ping < 160 ? 0xFFF2D14A : ping < 300 ? 0xFFF59E3D : 0xFFE5484D;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (this.hidden() || mc.isLocalServer()) {
                return;
            }
            int x = this.hudX();
            int y = this.hudY();
            int w = this.hudWidth();
            int h = this.hudHeight();
            HudStyle.panel(g, x, y, w, h, 1f);
            int max = 100;
            int last = 0;
            for (int i = 0; i < this.count; i++) {
                int v = this.samples[Math.floorMod(this.head - 1 - i, this.samples.length)];
                max = Math.max(max, v);
                if (i == 0) {
                    last = v;
                }
            }
            ModFont.draw(g, mc.font, "Ping " + (this.count == 0 ? "-" : last + " ms"), x + 5, y + 4, pingColor(last), true);
            ModFont.draw(g, mc.font, "max " + max, x + w - 5 - ModFont.width(mc.font, "max " + max), y + 4, HudStyle.LABEL, false);
            int gx = x + 4;
            int gy = y + 15;
            int gh = h - 19;
            int bw = (w - 8) / this.samples.length;
            for (int i = 0; i < this.count; i++) {
                int v = this.samples[Math.floorMod(this.head - 1 - i, this.samples.length)];
                int bh = Math.max(1, Math.round(v / (float) max * gh));
                int bx = gx + (this.samples.length - 1 - i) * bw;
                g.fill(bx, gy + gh - bh, bx + Math.max(1, bw - 0), gy + gh, UiTheme.withAlpha(pingColor(v), 0.85f));
            }
        }
    }
}
