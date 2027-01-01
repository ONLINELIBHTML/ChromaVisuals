package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.friends.*;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

import net.developer.chromavisuals.friends.FriendsHudRoster.Row;
import net.developer.chromavisuals.friends.FriendsHudRoster.View;

/** Compact, paged HUD; the chat editor handles dragging, wheel scale and right-click paging. */
public final class FriendsHudModule extends Module implements HudDraggable {
    public static FriendsHudModule INSTANCE;
    // Default index 0 preserves behaviour for existing profiles that do not have this setting.
    public final ModeSetting hudSource = register(new ModeSetting("HUD source",
            "Choose which list the HUD shows; does not connect or disconnect chat",
            new String[]{"Auto", "Local TAB", "Chroma Social"}, FriendsHudRoster.AUTO));
    public final BooleanSetting showOffline = register(new BooleanSetting("Show offline", "Include offline friends in the active friends list", false));
    // Status colors intentionally do not follow the menu accent or rainbow setting.
    public final ColorSetting onlineColor = register(new ColorSetting("Online color", "Nickname color for online friends", 91, 222, 139, 255));
    public final ColorSetting offlineColor = register(new ColorSetting("Offline color", "Nickname color for absent friends", 157, 163, 175, 255));
    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 16384, 1, 12, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 16384, 1, 65, " px"));
    private int page;
    private static final int HEADER = 21, FOOT = 4;
    private final FriendsHudRoster roster = new FriendsHudRoster();
    private long pageScope = -1;

    public FriendsHudModule() {
        super("Friends", "Friend status from Chroma Social or the local player list", Category.HUD, true);
        x.setVisible(false);
        y.setVisible(false);
        INSTANCE = this;
    }
    @Override public void onTick() {
        if (Friends.book().size() != 0) Friends.sync(false);
        if (Minecraft.getInstance().player == null) roster.clear();
    }
    @Override protected void onEnable() { page = 0; }
    @Override protected void onDisable() { page = 0; roster.clear(); Friends.resetConnection(); }

    private View view() {
        int setting = hudSource.index();
        boolean enabled = false;
        SocialClient.Snapshot snapshot = null;
        // Consent and published generation are sampled together. Explicit TAB never reads a Social account.
        if (setting != FriendsHudRoster.LOCAL) {
            synchronized (SocialClient.class) {
                enabled = SocialClient.enabled();
                if (!FriendsHudRoster.usesTab(setting, enabled)) snapshot = SocialClient.state();
            }
        }
        View next;
        if (snapshot == null) {
            Friends.invalidateChangedConnection();
            next = roster.tab(Friends.book().rows(true), showOffline.get(),
                    p -> new Row(p.name(), p.online(), null));
        } else {
            next = roster.social(enabled, snapshot.self() == null ? null : snapshot.self().id(),
                    snapshot.fresh(), snapshot.friends(), showOffline.get(),
                    p -> new Row(p.name(), p.online(), p.server()));
        }
        if (pageScope != next.scope()) { page = 0; pageScope = next.scope(); }
        return next;
    }
    private static int lineHeight(View view) { return view.cloud() ? 23 : 13; }
    public int color(boolean online) { return (online ? onlineColor : offlineColor).argb(); }
    private int screenWidth() { return Minecraft.getInstance().getWindow().getGuiScaledWidth(); }
    private int screenHeight() { return Minecraft.getInstance().getWindow().getGuiScaledHeight(); }
    private int perPage(View view) { return Math.min(12, HudViewport.rows(screenHeight(), hudScale(), HEADER + FOOT, lineHeight(view), 12)); }
    private static int pages(View view, int perPage) {
        int n = Math.max(1, perPage); return Math.max(1, (view.rows().size()+n-1)/n);
    }
    public void nextPage() {
        var v = view(); page = (page + 1) % pages(v, perPage(v));
    }
    private boolean visible(View v) {
        var mc = Minecraft.getInstance();
        return mc.player != null && (v.cloud() || v.total() != 0 || hudSource.index() == FriendsHudRoster.LOCAL || mc.screen instanceof ChatScreen);
    }
    @Override public String hudLabel() { return Translations.ui("Friends list"); }
    @Override public String hudId() { return "module:Friends"; }
    private int width(View v) { return visible(v) ? Math.min(v.cloud() ? 178 : 150, HudViewport.logical(screenWidth(), hudScale())) : 0; }
    private int height(View v) {
        if (!visible(v)) return 0;
        return Math.min(HudViewport.logical(screenHeight(), hudScale()), HEADER + FOOT + lineHeight(v) * Math.min(perPage(v), Math.max(1,v.rows().size())));
    }
    @Override public int hudWidth() { return width(view()); }
    @Override public int hudHeight() { return height(view()); }
    @Override public int hudX() { return HudViewport.clampPosition(Math.round(x.get()), screenWidth(), hudWidth(), hudScale()); }
    @Override public int hudY() { return HudViewport.clampPosition(Math.round(y.get()), screenHeight(), hudHeight(), hudScale()); }
    @Override public void setHudPosition(int hx, int hy) { x.set(hx); y.set(hy); }

    @Override public void renderHud(GuiGraphicsExtractor g, DeltaTracker dt) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled) return;
        // The badge, dimensions, status and all rows in this frame use the very same immutable view.
        var v = view();
        if (!visible(v)) return;
        var list = v.rows();
        int w = width(v), h = height(v), count = perPage(v);
        if (w < 50 || h < HEADER || count == 0) return;
        int left = HudViewport.clampPosition(Math.round(x.get()), screenWidth(), w, hudScale());
        int top = HudViewport.clampPosition(Math.round(y.get()), screenHeight(), h, hudScale());
        int pages = pages(v, count);
        page = Math.min(page, pages-1);
        HudStyle.panel(g, left, top, w, h, 1f);
        String badge = pages > 1 ? (page+1) + "/" + pages : v.available() ? Integer.toString(v.online()) : "…";
        int badgeW = ModFont.width(mc.font, badge) + 9;
        int bx = left+w-badgeW-6;
        UiTheme.rrect(g, bx, top+4, badgeW, 12, 5, 0x443E8B63);
        ModFont.draw(g, mc.font, badge, bx+4, top+6, 0xFFDAF6E6, false);
        ModFont.drawBold(g, mc.font, ModFont.head(mc.font, (v.cloud() ? "Chroma Social" : Translations.ui("Local TAB")), bx-left-10), left+7, top+6, 0xFFF1F5FA, true);
        g.fill(left+6, top+HEADER-3, left+w-6, top+HEADER-2, 0x35FFFFFF);
        if (list.isEmpty()) {
            String key = v.emptyLabel();
            ModFont.draw(g,mc.font,ModFont.head(mc.font,Translations.ui(key),w-14),left+7,top+HEADER+2,0xFFB3BAC5,true);
        }
        for (int i=page*count, line=0; i<Math.min(list.size(),(page+1)*count); i++, line++) {
            var row = list.get(i);
            int cy = top + HEADER + line*lineHeight(v) + 2, c = color(row.online());
            if (row.online()) UiTheme.rrect(g,left+7,cy+2,5,5,2,c);
            else UiTheme.rrectBorder(g,left+7,cy+2,5,5,2,c);
            // Literal name, never translate it as a UI/HUD keyword.
            String name = mc.font.plainSubstrByWidth(row.name(), w-22);
            g.text(mc.font, name, left+17, cy, c, true);
            if (v.cloud()) {
                String address=SocialClient.visibleServer(row.server());
                String sub = address!=null ? address
                      : (row.online() ? (ModConfig.descriptionsRussian?"Онлайн":"Online") : (ModConfig.descriptionsRussian?"Офлайн":"Offline"));
                g.text(mc.font,mc.font.plainSubstrByWidth(sub,w-22),left+17,cy+10,0xFFB0B7CA,true);
            }
        }
    }
}
