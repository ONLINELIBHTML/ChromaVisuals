package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Уведомления: аккуратные всплывающие карточки сбоку экрана. Сами события - низкое здоровье,
 * голод, полный инвентарь, вход/выход игроков, наступление ночи; другие функции
 * (например, Durability Warning) тоже присылают сюда свои уведомления через {@link #push}.
 */
public class NotificationsModule extends Module {

    public static NotificationsModule INSTANCE;

    private final ModeSetting position = register(new ModeSetting("Position", "Screen corner for the notifications",
            new String[]{"Top Right", "Top Left", "Bottom Right", "Bottom Left"}, 0));
    private final NumberSetting duration = register(new NumberSetting("Duration", "How long a notification stays", 2, 12, 0.5f, 4.5f, " s"));
    private final BooleanSetting sound = register(new BooleanSetting("Sound", "A soft sound when a notification appears", true));
    private final BooleanSetting lowHealth = register(new BooleanSetting("Low Health", "When your health falls below 30%", true));
    private final BooleanSetting lowFood = register(new BooleanSetting("Low Food", "When the hunger bar is low and you will stop healing", true));
    private final BooleanSetting inventoryFull = register(new BooleanSetting("Inventory Full", "When there is no free slot left", true));
    private final BooleanSetting players = register(new BooleanSetting("Players Join/Leave", "When a player joins or leaves the server", true));
    private final BooleanSetting night = register(new BooleanSetting("Night Falls", "When it gets dark and you can sleep", true));

    private record Toast(String title, String text, int color, ItemStack icon, long born, long life) {
    }

    private final List<Toast> toasts = new ArrayList<>();
    private boolean wasLowHealth;
    private boolean wasLowFood;
    private boolean wasFull;
    private boolean wasNight;
    private Set<UUID> knownPlayers;
    private int joinGrace;
    private Object connection, world,owner;

    public NotificationsModule() {
        super("Notifications", "Pop-up alerts: health, hunger, players",
                Category.HUD, false);
        INSTANCE = this;
    }

    /** Показывает уведомление (если функция включена). Тексты - на английском, переводятся как описания. */
    public static void push(String title, String text, int color, ItemStack icon) {
        NotificationsModule m = INSTANCE;
        if (m == null || !m.isEnabled()) {
            return;
        }
        m.add(Translations.description(title), Translations.description(text), color, icon);
    }

    private void add(String title, String text, int color, ItemStack icon) {
        // Remove expired toasts even when HUD is hidden, so they cannot suppress future events.
        long now=System.nanoTime()/1_000_000L;
        this.toasts.removeIf(t->now-t.born>t.life+400);
        for (Toast t : this.toasts) {
            if (t.title.equals(title) && t.text.equals(text)) {
                return;
            }
        }
        Toast toast=new Toast(title,text,color,icon,now,Math.round(this.duration.get()*1000));
        this.toasts.add(toast);
        DynamicIslandModule.notify(toast,title,text,color,toast.life);
        if (this.toasts.size() > 5) {
            this.toasts.remove(0);
        }
        if (this.sound.get()) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, 0.35f));
        }
    }

    @Override
    protected void onEnable() {
        reset();
    }
    @Override protected void onDisable(){reset();}
    private void reset(){
        connection=world=owner=null;
        knownPlayers=null;names.clear();toasts.clear();
        wasLowHealth=wasLowFood=wasFull=wasNight=false;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if(mc.player==null||mc.level==null){reset();return;}
        if(connection!=mc.getConnection()||world!=mc.level||owner!=mc.player) {
            reset();connection=mc.getConnection();world=mc.level;owner=mc.player;
        }

        float hp = mc.player.getHealth() / Math.max(1f, mc.player.getMaxHealth());
        boolean lowHp = hp < 0.3f && !mc.player.isCreative() && !mc.player.isSpectator();
        if (this.lowHealth.get() && lowHp && !this.wasLowHealth) {
            this.add(Translations.description("Low health"), Math.round(mc.player.getHealth()) + " / " + Math.round(mc.player.getMaxHealth()),
                    0xFFFF5A69, new ItemStack(Items.GOLDEN_APPLE));
        }
        this.wasLowHealth = lowHp;

        int food = mc.player.getFoodData().getFoodLevel();
        boolean lowF = food <= 6 && !mc.player.isCreative() && !mc.player.isSpectator();
        if (this.lowFood.get() && lowF && !this.wasLowFood) {
            this.add(Translations.description("You are hungry"), Translations.description("Eat something to keep healing"),
                    0xFFE0913C, new ItemStack(Items.COOKED_BEEF));
        }
        this.wasLowFood = lowF;

        boolean full = mc.player.getInventory().getFreeSlot() < 0;
        if (this.inventoryFull.get() && full && !this.wasFull && !mc.player.isCreative()) {
            this.add(Translations.description("Inventory full"), Translations.description("New items will not be picked up"),
                    0xFFF5B83D, new ItemStack(Items.CHEST));
        }
        this.wasFull = full;

        if (mc.level.dimension() == Level.OVERWORLD) {
            long t = mc.level.getDefaultClockTime() % 24000L;
            boolean isNight = t >= 12542 && t <= 23460;
            if (this.night.get() && isNight && !this.wasNight && this.knownPlayers != null) {
                this.add(Translations.description("Night falls"), Translations.description("Mobs will spawn. You can sleep now"),
                        0xFF8C7BFF, new ItemStack(Items.RED_BED));
            }
            this.wasNight = isNight;
        }

        this.trackPlayers(mc);
    }

    private void trackPlayers(Minecraft mc) {
        if(mc.getConnection()==null){knownPlayers=null;names.clear();return;}
        Set<UUID> now = new HashSet<>();
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            now.add(info.getProfile().id());
        }

        // Keep names for the initial/grace snapshots too, so an initial player leaving has a name.
        for(PlayerInfo info:mc.getConnection().getOnlinePlayers())names.put(info.getProfile().id(),info.getProfile().name());
        if (this.knownPlayers == null) {
            this.knownPlayers = now;
            this.joinGrace = 60; // первые 3 секунды после входа - список игроков ещё догружается
            return;
        }
        if (this.joinGrace > 0) {
            this.joinGrace--;
            this.knownPlayers = now;
            names.keySet().retainAll(now);
            return;
        }

        if (this.players.get()) {
            for (UUID id : now) {
                if (!this.knownPlayers.contains(id)) {
                    PlayerInfo info = mc.getConnection().getPlayerInfo(id);
                    String name = info != null ? info.getProfile().name() : "?";
                    this.add(Translations.description("Player joined"), name, 0xFF3DD68C, new ItemStack(Items.PLAYER_HEAD));
                }
            }
            for (UUID id : this.knownPlayers) {
                if (!now.contains(id)) {
                    this.add(Translations.description("Player left"), this.lastName(id), 0xFFA4A9C0, new ItemStack(Items.SKELETON_SKULL));
                }
            }
        }
        names.keySet().retainAll(now);
        this.knownPlayers = now;
    }

    private final java.util.Map<UUID, String> names = new java.util.HashMap<>();

    private String lastName(UUID id) {
        return this.names.getOrDefault(id, "?");
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.toasts.isEmpty() || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int corner = this.position.index();
        boolean right = corner == 0 || corner == 2;
        boolean bottom = corner >= 2;
        long now=System.nanoTime()/1_000_000L;

        int h = 30;
        if(screenW<90||screenH<46)return;
        int gap = 5;
        int y = bottom ? screenH - 8 - h : 8;

        for (Iterator<Toast> it = this.toasts.iterator(); it.hasNext(); ) {
            Toast t = it.next();
            if (now - t.born > t.life + 400) {
                it.remove();
            }
        }

        for (int i = this.toasts.size() - 1; i >= 0; i--) {
            if(y<0||y+h>screenH)break;
            Toast t = this.toasts.get(i);
            // The island owns only the exact card it actually drew this frame.
            // Other queued cards, and every card when the island is disabled, remain visible.
            if(DynamicIslandModule.draws(t)) continue;
            long age = now - t.born;
            float in = Math.min(1f, age / 260f);
            float out = age > t.life ? Math.max(0f, 1f - (age - t.life) / 400f) : 1f;
            float ease = 1f - (1f - in) * (1f - in) * (1f - in);
            float alpha = Math.min(ease, out);

            int textW = Math.max(ModFont.widthBold(font, t.title), ModFont.width(font, t.text));
            int w=Math.min(screenW-16,Math.min(Math.max(74,screenW/2),Math.max(130,textW+42)));
            int slide = Math.round((1f - ease) * (w + 12)) + Math.round((1f - out) * 20);
            int x = right ? screenW - 8 - w + slide : 8 - slide;

            if(!bottom) {
                y=Math.max(y,HudNoticeLanes.vanillaFloor(x,w,screenW));
                var mark=HudPack2Modules.WatermarkModule.instance;
                int markY=0, markH=0;
                if(mark!=null && mark.isEnabled() && HudNoticeLanes.intersects(x,w,mark.hudDrawX(),HudNoticeLanes.extent(mark.hudWidth(),mark.hudScale()))) {
                    markY=mark.hudDrawY(); markH=HudNoticeLanes.extent(mark.hudHeight(),mark.hudScale());
                }
                // The corner stack grows downwards. Resolve both obstacles even for a manually moved watermark.
                for(int pass=0;pass<2;pass++) {
                    if(markH>0 && HudNoticeLanes.intersects(y,h,markY,markH)) y=markY+markH+HudNoticeLanes.GAP;
                    y=DynamicIslandModule.belowIfOverlapping(x,w,y,h);
                }
                if(y+h>screenH) break;
            }
            HudStyle.island(g, x, y, w, h, alpha);
            // цветная полоска слева и время до исчезновения снизу
            UiTheme.rrect(g, x + 1, y + 5, 2, h - 10, 1, UiTheme.withAlpha(t.color, alpha));
            float left = 1f - Math.min(1f, (float) age / t.life);
            UiTheme.fill(g, x + 5, y + h - 2, x + 5 + Math.round((w - 10) * left), y + h - 1, UiTheme.withAlpha(t.color, alpha * 0.6f));

            if (alpha > 0.6f) {
                g.item(t.icon, x + 8, y + (h - 16) / 2);
            }
            ModFont.drawBold(g, font, UiTheme.fit(font, t.title, w - 36), x + 30, y + 6, UiTheme.withAlpha(t.color, alpha), false);
            ModFont.draw(g, font, UiTheme.fit(font, t.text, w - 36), x + 30, y + 17, UiTheme.withAlpha(UiTheme.TEXT_DIM, alpha), false);

            y += bottom ? -(h + gap) : (h + gap);
        }
    }
}
