package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.gui.components.*;
import net.developer.chromavisuals.config.ModuleConfigStore;
import net.developer.chromavisuals.friends.*;
import net.developer.chromavisuals.module.hud.FriendsHudModule;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import java.util.List;

/** A private address book, usable even while its HUD is disabled. */
public final class FriendsScreen extends FriendsWindowScreen {
    private final Screen parent;
    private final FriendsHudModule hud = FriendsHudModule.INSTANCE;
    private TextField input;
    private String draft = "", status = "";
    private int statusColor;
    private List<FriendBook.Row> displayed;

    public FriendsScreen(Screen parent) { super(Translations.ui("Friends list")); this.parent = parent; }
    @Override protected int preferredWidth() { return 430; }
    @Override protected int preferredHeight() { return 320; }
    @Override protected void onEscape() { minecraft.setScreen(parent); }

    @Override protected void buildWindow() {
        Friends.sync(true);
        int x = winX+14, w = winW-28;
        addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, this::onEscape),winX+9,winY+6,21,21);
        addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose),winX+winW-31,winY+6,21,21);
        int y = addModeTabs(parent,false)+4, bw = Math.min(82,w/3);
        input = new TextField("Minecraft username").maxLength(64)
                .onChange(s -> {draft = s; input.setInvalid(false);}).onEnter(this::addFriend);
        addField(input,x,y,w-bw-6,24);
        input.setValue(draft);
        addFixed(new Widgets.Button("Save nickname",Widgets.Button.PRIMARY,this::addFriend),x+w-bw,y,bw,24);
        addFixed(new Widgets.ToggleRow("Show names missing from TAB","",hud.showOffline::get,v -> {
            hud.showOffline.set(v);
            status = ""; // A previous add hint described the old filter.
            ModuleConfigStore.save();
            scroll.resetScroll();
            fill();
        },w),x,y+28,w,22);
        int listTop = y+54;
        scroll.setBounds(x,listTop,w-6,Math.max(18,winY+winH-24-listTop));
        fill();
    }

    @Override protected void frameUpdate() {
        Friends.sync(false);
        if (displayed != Friends.book().rows(hud.showOffline.get())) fill();
    }
    private void fill() {
        displayed = Friends.book().rows(hud.showOffline.get());
        scroll.clear();
        int width = Math.max(28,scroll.w-2);
        if (displayed.isEmpty()) {
            String hint = Friends.book().size() == 0
                    ? "Save a Minecraft nickname above. No invitation is sent."
                    : "None of your saved names are in TAB. Turn on the filter above to see them.";
            scroll.add(new Widgets.TextBlock(font,Translations.ui(hint),width,UiTheme.TEXT_DIM),0,3);
            return;
        }
        int y = 0;
        for (var row : displayed) {
            scroll.add(new FriendRow(row,width),0,y);
            y += 30;
        }
    }
    private void addFriend() {
        Friends.sync(true);
        var result = Friends.book().add(draft);
        boolean hidden = result == FriendBook.Result.ADDED && !hud.showOffline.get()
                && Friends.book().rows(false).stream().noneMatch(row -> row.name().equalsIgnoreCase(draft.strip()));
        if (result == FriendBook.Result.ADDED) { draft = ""; input.setValue(""); scroll.resetScroll(); }
        if (result == FriendBook.Result.INVALID) input.setInvalid(true);
        report(result);
        if (hidden) status = "Saved locally. Hidden until the nickname appears in TAB.";
        fill();
    }
    private void report(FriendBook.Result r) {
        status = switch (r) {
            case ADDED -> "Nickname saved on this device";
            case REMOVED -> "Nickname removed from this device";
            case INVALID -> "Use 1-16 letters A-Z, digits or underscores";
            case DUPLICATE -> "Already in your friends list";
            case FULL -> "Friends list is full (512)";
            case NOT_FOUND -> "Friend is no longer in the list";
            case SAVE_FAILED -> "Could not save friends file";
        };
        statusColor = r == FriendBook.Result.ADDED || r == FriendBook.Result.REMOVED ? UiTheme.TEXT_DIM : UiTheme.WARNING;
    }

    @Override protected void drawChrome(GuiGraphicsExtractor g,int mx,int my,float dt) {
        UiTheme.textBold(g,font,Translations.ui("Friends list"),winX+38,winY+12,UiTheme.TEXT);
        String counter = "TAB  " + Friends.book().onlineCount() + " / " + Friends.book().size();
        UiTheme.textFit(g,font,counter,winX+winW-120,winY+12,80,UiTheme.TEXT_DIM);
        g.fill(winX+1,winY+HEADER_H,winX+winW-1,winY+HEADER_H+1,UiTheme.BORDER);
        String hint = status.isEmpty() ? "Only this server's TAB · Names stay on this device" : status;
        UiTheme.textFit(g,font,Translations.ui(hint),winX+14,winY+winH-17,winW-28,status.isEmpty()?UiTheme.TEXT_DIM:statusColor);
    }

    private final class FriendRow extends UiElement {
        private final FriendBook.Row row;
        FriendRow(FriendBook.Row row,int w) { this.row = row; size(w,27); }
        @Override public void render(GuiGraphicsExtractor g,Font f,float dt) {
            UiTheme.rrect(g,x,y,w,h,5,hovered?UiTheme.CARD_HOVER:UiTheme.CARD);
            int c = hud.color(row.online());
            if (row.online()) UiTheme.rrect(g,x+7,y+7,5,5,2,c);
            else UiTheme.rrectBorder(g,x+7,y+7,5,5,2,c);
            g.text(f,f.plainSubstrByWidth(rosterLabel(row.name()),Math.max(0,w-86)),x+17,y+4,c,false);
            UiTheme.textFit(g,f,Translations.ui(row.online()?"Visible in TAB":"Not visible in TAB"),x+17,y+15,w-89,UiTheme.TEXT_DIM);
            int bx = x+w-62;
            UiTheme.rrect(g,bx,y+4,58,19,5,UiTheme.withAlpha(UiTheme.DANGER,0.13f));
            String label = UiTheme.fit(f,Translations.ui("Remove"),50);
            UiTheme.textCenteredRaw(g,f,label,bx+29,y+10,UiTheme.DANGER);
        }
        @Override public boolean mouseClicked(double mx,double my,int button) {
            if (button!=0 || mx<x+w-62 || mx>=x+w-4 || my<y+4 || my>=y+23) return false;
            playClick();
            report(Friends.book().remove(row));
            // Rebuild before the next draw, never mutate ScrollView during input dispatch.
            return true;
        }
    }
}
