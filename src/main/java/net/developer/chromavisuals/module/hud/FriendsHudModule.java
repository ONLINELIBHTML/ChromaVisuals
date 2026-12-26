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

import java.util.List;

/** Compact, paged HUD; the chat editor handles dragging, wheel scale and right-click paging. */
public final class FriendsHudModule extends Module implements HudDraggable {
    public static FriendsHudModule INSTANCE;
    public final BooleanSetting showOffline = register(new BooleanSetting("Show offline", "Include saved friends who are not in the current server list", false));
    // Status colors intentionally do not follow the menu accent or rainbow setting.
    public final ColorSetting onlineColor = register(new ColorSetting("Online color", "Nickname color for friends on this server", 91, 222, 139, 255));
    public final ColorSetting offlineColor = register(new ColorSetting("Offline color", "Nickname color for absent friends", 157, 163, 175, 255));
    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 16384, 1, 12, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 16384, 1, 65, " px"));
    private int page;
    private static final int HEADER = 21, FOOT = 4;
    private record Display(String name, boolean online, String server) {}
    private List<?> cachedSource;
    private boolean cachedOffline, cachedGlobal;
    private int cachedOnline;
    private List<Display> cachedRows = List.of();

    public FriendsHudModule() {
        super("Friends", "A local friends list with live status on the current server", Category.HUD, true);
        x.setVisible(false);
        y.setVisible(false);
        INSTANCE = this;
    }
    @Override public void onTick() {
        if (Friends.book().size() != 0) Friends.sync(false);
    }
    @Override protected void onEnable() { page = 0; }
    @Override protected void onDisable() { page = 0; Friends.resetConnection(); }

    private List<Display> rows() {
        boolean global=SocialClient.enabled(), offline=showOffline.get();
        var state=SocialClient.state();
        List<?> source=global?(state.fresh()?state.friends():List.of()):Friends.book().rows(offline);
        if (source!=cachedSource || offline!=cachedOffline || global!=cachedGlobal) {
            cachedSource=source;cachedOffline=offline;cachedGlobal=global;
            cachedOnline=global ? (int)state.friends().stream().filter(SocialClient.Peer::online).count() : Friends.book().onlineCount();
            cachedRows=global ? (state.fresh()?state.friends().stream().filter(p->offline||p.online())
                    .map(p->new Display(p.name(),p.online(),p.server())).toList():List.of())
                    : Friends.book().rows(offline).stream().map(p->new Display(p.name(),p.online(),null)).toList();
        }
        return cachedRows;
    }
    private static int lineHeight() { return SocialClient.enabled() ? 23 : 13; }
    public int color(boolean online) { return (online ? onlineColor : offlineColor).argb(); }
    private int screenWidth() { return Minecraft.getInstance().getWindow().getGuiScaledWidth(); }
    private int screenHeight() { return Minecraft.getInstance().getWindow().getGuiScaledHeight(); }
    private int perPage() { return Math.min(12, HudViewport.rows(screenHeight(), hudScale(), HEADER + FOOT, lineHeight(), 12)); }
    private int pages() { int n = Math.max(1, perPage()); return Math.max(1, (rows().size()+n-1)/n); }
    public void nextPage() { page = (page + 1) % pages(); }
    private boolean visible() {
        return Minecraft.getInstance().player != null && (SocialClient.enabled() || Friends.book().size() > 0 || Minecraft.getInstance().screen instanceof ChatScreen);
    }
    @Override public String hudLabel() { return Translations.ui("Friends list"); }
    @Override public String hudId() { return "module:Friends"; }
    @Override public int hudWidth() { return visible() ? Math.min(SocialClient.enabled() ? 178 : 150, HudViewport.logical(screenWidth(), hudScale())) : 0; }
    @Override public int hudHeight() {
        if (!visible()) return 0;
        return Math.min(HudViewport.logical(screenHeight(), hudScale()), HEADER + FOOT + lineHeight() * Math.min(perPage(), Math.max(1,rows().size())));
    }
    @Override public int hudX() { return HudViewport.clampPosition(Math.round(x.get()), screenWidth(), hudWidth(), hudScale()); }
    @Override public int hudY() { return HudViewport.clampPosition(Math.round(y.get()), screenHeight(), hudHeight(), hudScale()); }
    @Override public void setHudPosition(int hx, int hy) { x.set(hx); y.set(hy); }

    @Override public void renderHud(GuiGraphicsExtractor g, DeltaTracker dt) {
        var mc = Minecraft.getInstance();
        if (!visible() || mc.options.hideGui || !ModConfig.hudEnabled) return;
        var list = rows();
        int w = hudWidth(), h = hudHeight(), count = perPage();
        if (w < 50 || h < HEADER || count == 0) return;
        int left = hudX(), top = hudY();
        int pages = pages();
        page = Math.min(page, pages-1);
        HudStyle.panel(g, left, top, w, h, 1f);
        String badge = pages > 1 ? (page+1) + "/" + pages : (SocialClient.enabled() ? (SocialClient.state().fresh() ? Integer.toString(cachedOnline) : "…") : Integer.toString(Friends.book().onlineCount()));
        int badgeW = ModFont.width(mc.font, badge) + 9;
        int bx = left+w-badgeW-6;
        UiTheme.rrect(g, bx, top+4, badgeW, 12, 5, 0x443E8B63);
        ModFont.draw(g, mc.font, badge, bx+4, top+6, 0xFFDAF6E6, false);
        ModFont.drawBold(g, mc.font, ModFont.head(mc.font, (SocialClient.enabled() ? "Chroma Social" : Translations.ui("Friends list")), bx-left-10), left+7, top+6, 0xFFF1F5FA, true);
        g.fill(left+6, top+HEADER-3, left+w-6, top+HEADER-2, 0x35FFFFFF);
        if (list.isEmpty()) {
            String key = SocialClient.enabled() ? (!SocialClient.state().fresh() ? (ModConfig.descriptionsRussian?"Нет связи с сервисом":"Service unavailable")
                    : SocialClient.state().friends().isEmpty() ? "No friends added" : (ModConfig.descriptionsRussian?"Нет друзей в сети":"No friends online"))
                    : Friends.book().size() == 0 ? "No friends added" : "No friends online here";
            ModFont.draw(g,mc.font,ModFont.head(mc.font,Translations.ui(key),w-14),left+7,top+HEADER+2,0xFFB3BAC5,true);
        }
        for (int i=page*count, line=0; i<Math.min(list.size(),(page+1)*count); i++, line++) {
            var row = list.get(i);
            int cy = top + HEADER + line*lineHeight() + 2, c = color(row.online());
            if (row.online()) UiTheme.rrect(g,left+7,cy+2,5,5,2,c);
            else UiTheme.rrectBorder(g,left+7,cy+2,5,5,2,c);
            // Literal name, never translate it as a UI/HUD keyword.
            String name = mc.font.plainSubstrByWidth(row.name(), w-22);
            g.text(mc.font, name, left+17, cy, c, true);
            if (SocialClient.enabled()) {
                String sub = row.server()!=null && !net.developer.chromavisuals.module.overview.StreamerModeModule.hideServer() ? row.server()
                      : (row.online() ? (ModConfig.descriptionsRussian?"Онлайн":"Online") : (ModConfig.descriptionsRussian?"Офлайн":"Offline"));
                g.text(mc.font,mc.font.plainSubstrByWidth(sub,w-22),left+17,cy+10,0xFFB0B7CA,true);
            }
        }
    }
}
