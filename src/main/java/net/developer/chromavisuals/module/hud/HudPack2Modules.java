package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.BuildInfo;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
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
        private final BooleanSetting followHead = register(new BooleanSetting("Follow Head", "The model turns and tilts its head the way you look", true));
        private final NumberSetting bodyAngle = register(new NumberSetting("Body Angle", "Turn the model to the side", -60, 60, 5, 20, "°"));
        private float lastYaw;
        private float headTurn;

        public PaperDollModule() {
            super("Paper Doll", "Your character model on screen");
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
            if (this.hidden() || p == null || net.developer.chromavisuals.client.ChromaVisualsClient.screenHidesHud(mc) && !(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) {
                return;
            }
            if (this.onlyAction.get() && !(p.isSprinting() || p.isShiftKeyDown() || p.isSwimming() || p.isFallFlying() || p.getAbilities().flying)) {
                return;
            }
            int x = this.hudX();
            int y = this.hudY();
            int w = this.hudWidth();
            int h = this.hudHeight();
            // тело стоит чуть боком, а голова поворачивается и наклоняется так же, как у вас в игре
            float partial = delta.getGameTimeDeltaPartialTick(false);
            float body = this.bodyAngle.get();
            float head = 0f;
            if (this.followHead.get()) {
                float yaw = net.minecraft.util.Mth.wrapDegrees(p.getYHeadRot() - this.lastYaw);
                // голова плавно возвращается к телу, когда вы перестаёте поворачиваться
                this.headTurn = net.minecraft.util.Mth.clamp(this.headTurn * 0.9f + yaw * 3f, -70f, 70f);
                this.lastYaw = p.getYHeadRot();
                head = net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(p.getYHeadRot() - p.yBodyRot) + this.headTurn, -75f, 75f);
            }
            float pitch = this.followHead.get() ? p.getXRot(partial) : 0f;
            net.developer.chromavisuals.client.render.EntityPreview.draw(g, x, y, x + w, y + h, Math.round(this.size.get()),
                    p, body, head, pitch, partial);
        }
    }

    /** Логотип и название мода в углу экрана, рядом можно показать FPS, пинг и время. */
    public static final class WatermarkModule extends HudPackModules.DraggableHud {
        static WatermarkModule instance;
        private static final net.minecraft.resources.Identifier LOGO =
                net.minecraft.resources.Identifier.fromNamespaceAndPath("chromavisuals", "textures/gui/logo.png");
        private final BooleanSetting showName = register(new BooleanSetting("Show Name", "Write ChromaVisuals next to the logo", true));
        private final BooleanSetting showVersion = register(new BooleanSetting("Show Version", "Version of the mod", false));
        private final BooleanSetting showFps = register(new BooleanSetting("Show FPS", "Frames per second", true));
        private final BooleanSetting showPing = register(new BooleanSetting("Show Ping", "Ping to the server", false));
        private final BooleanSetting showTime = register(new BooleanSetting("Show Time", "Real time on your computer", false));
        private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow Name", "Animated rainbow name", false));

        public WatermarkModule() {
            super("Watermark", "Mod logo with FPS in the corner", true);
            instance=this;
        }

        @Override
        int defaultX(int sw) {
            return sw / 2 - this.hudWidth() / 2;
        }

        @Override
        int defaultY(int sh) {
            int sw=Minecraft.getInstance().getWindow().getGuiScaledWidth();
            int w=HudNoticeLanes.extent(hudWidth(),hudScale());
            int floor=HudNoticeLanes.vanillaFloor(hudX(),w,sw);
            return floor+HudNoticeLanes.extent(hudHeight(),hudScale())<=sh ? Math.max(2,floor) : 2;
        }

        private String text() {
            Minecraft mc = Minecraft.getInstance();
            StringBuilder b = new StringBuilder();
            if (this.showName.get()) {
                b.append("ChromaVisuals");
                if (this.showVersion.get()) {
                    b.append(' ').append(BuildInfo.VERSION);
                }
            }
            if (this.showFps.get()) {
                b.append(b.length() > 0 ? "  |  " : "").append(mc.getFps()).append(" FPS");
            }
            if (this.showPing.get() && mc.getConnection() != null && mc.player != null) {
                var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                if (info != null) {
                    b.append(b.length() > 0 ? "  |  " : "").append(info.getLatency()).append(" ms");
                }
            }
            if (this.showTime.get()) {
                b.append(b.length() > 0 ? "  |  " : "").append(java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
            }
            return b.toString();
        }

        @Override
        public int hudWidth() {
            String t = this.text();
            return 20 + (t.isEmpty() ? 0 : ModFont.width(Minecraft.getInstance().font, t) + 6);
        }

        @Override
        public int hudHeight() {
            return 18;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (this.hidden()) {
                return;
            }
            int x = this.hudX();
            int y = this.hudY();
            HudStyle.panel(g, x, y, this.hudWidth(), this.hudHeight(), 1f);
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, LOGO, x + 3, y + 2, 0f, 0f, 14, 14, 64, 64, 64, 64, 0xFFFFFFFF);
            String t = this.text();
            if (t.isEmpty()) {
                return;
            }
            Font font = Minecraft.getInstance().font;
            int tx = x + 20;
            if (this.showName.get()) {
                String name = this.showVersion.get() ? "ChromaVisuals " + BuildInfo.VERSION : "ChromaVisuals";
                int c = this.rainbow.get()
                        ? 0xFF000000 | net.minecraft.util.Mth.hsvToRgb((System.currentTimeMillis() % 4000L) / 4000f, 0.6f, 1f)
                        : UiTheme.hudAccent();
                ModFont.drawBold(g, font, name, tx, y + 5, c, true);
                tx += ModFont.width(font, name);
                t = t.substring(name.length());
            }
            ModFont.draw(g, font, t, tx, y + 5, 0xFFF1F3FA, true);
        }
    }

    /** Свой текст на экране: ник, название стрима, напоминание. */
    public static final class CustomTextModule extends HudPackModules.DraggableHud {
        private final TextSetting text = register(new TextSetting("Text", "What to show", "ChromaVisuals", "your text", 64));
        private final ColorSetting color = register(new ColorSetting("Color", "Text color", 241, 243, 250, 255));
        private final BooleanSetting panel = register(new BooleanSetting("Panel", "Draw a panel behind the text", true));
        private final BooleanSetting rainbow = register(new BooleanSetting("Rainbow", "Animated rainbow color", false));

        public CustomTextModule() {
            super("Custom Text", "Your own text on the screen");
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
            Minecraft mc=Minecraft.getInstance();
            return Math.min(HudViewport.logical(mc.getWindow().getGuiScaledWidth(),hudScale()),ModFont.width(mc.font,this.text.get())+10);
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
            if(hudWidth()>10) ModFont.draw(g, Minecraft.getInstance().font, ModFont.head(Minecraft.getInstance().font,text.get(),hudWidth()-10), x + 5, y + 4, c, true);
        }
    }

    /** График пинга за последнюю минуту. */
    public static final class PingGraphModule extends HudPackModules.DraggableHud {
        private final int[] samples = new int[60];
        private int head;
        private int count;
        private long lastSample;
        private Object session;

        @Override protected void onDisable(){session=null;head=count=0;lastSample=0;}

        public PingGraphModule() {
            super("Ping Graph", "Ping graph for the last minute");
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
            if (session!=mc.getConnection()) { onDisable();session=mc.getConnection(); }
            if (session == null || mc.player == null || mc.isLocalServer()) {
                return;
            }
            long now = System.nanoTime()/1_000_000;
            if (now - this.lastSample < 1000) {
                return;
            }
            this.lastSample = now;
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info == null) {
                return;
            }
            this.samples[this.head] = Math.max(0,info.getLatency());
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
            int max = 0;
            int last = 0;
            for (int i = 0; i < this.count; i++) {
                int v = this.samples[Math.floorMod(this.head - 1 - i, this.samples.length)];
                max = Math.max(max, v);
                if (i == 0) {
                    last = v;
                }
            }
            ModFont.draw(g, mc.font, "Ping " + (this.count == 0 ? "-" : last + " ms"), x + 5, y + 4, pingColor(last), true);
            String maxLabel="max "+(count==0?"-":Integer.toString(max));
            ModFont.draw(g, mc.font, maxLabel, x+w-5-ModFont.width(mc.font,maxLabel), y+4, HudStyle.LABEL,false);
            int gx = x + 4;
            int gy = y + 15;
            int gh = h - 19;
            int bw = (w - 8) / this.samples.length;
            for (int i = 0; i < this.count; i++) {
                int v = this.samples[Math.floorMod(this.head - 1 - i, this.samples.length)];
                int bh = Math.max(1, Math.round(v / (float)Math.max(100,max) * gh));
                int bx = gx + (this.samples.length - 1 - i) * bw;
                g.fill(bx, gy + gh - bh, bx + Math.max(1, bw - 0), gy + gh, UiTheme.withAlpha(pingColor(v), 0.85f));
            }
        }
    }
}
