package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Лента подобранных предметов: «+12 Булыжник». Перекладывание из сундуков не считается. */
public class ItemPickupFeedModule extends Module implements HudDraggable {

    private static final int WIDTH = 130;
    private static final int ROW = 18;
    private static final int MAX_ROWS = 6;

    private final NumberSetting duration = register(new NumberSetting("Duration", "How long each line stays", 1, 10, 0.5f, 3, "s"));
    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", -1, 4000, 1, -1, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", -1, 4000, 1, -1, " px"));

    private final Map<Item, Integer> counts = new HashMap<>();
    private final List<Entry> entries = new ArrayList<>();
    private boolean primed;
    private Object world,owner;

    private static final class Entry {
        final ItemStack icon;
        int amount;
        long time;

        Entry(ItemStack icon, int amount) {
            this.icon = icon;
            this.amount = amount;
            this.time = System.nanoTime()/1_000_000L;
        }
    }

    public ItemPickupFeedModule() {
        super("Item Pickup Feed", "List of picked up items", Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override
    protected void onEnable() {
        clear();
    }

    @Override protected void onDisable(){clear();}
    private void clear(){primed=false;entries.clear();counts.clear();world=owner=null;}

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if(p==null||mc.level==null){clear();return;}
        if(world!=mc.level||owner!=p){clear();world=mc.level;owner=p;}
        Map<Item, Integer> now = new HashMap<>();
        Map<Item, ItemStack> icons = new HashMap<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty()) {
                now.merge(s.getItem(), s.getCount(), Integer::sum);
                icons.putIfAbsent(s.getItem(), s);
            }
        }
        // в открытом контейнере предметы просто перекладывают, это не подбор
        boolean report = this.primed && !(mc.screen instanceof AbstractContainerScreen<?>) && p.isAlive() && !p.isCreative();
        if (report) {
            for (Map.Entry<Item, Integer> e : now.entrySet()) {
                int diff = e.getValue() - this.counts.getOrDefault(e.getKey(), 0);
                if (diff > 0) {
                    this.add(icons.get(e.getKey()), diff);
                }
            }
        }
        this.counts.clear();
        this.counts.putAll(now);
        this.primed = true;
    }

    private void add(ItemStack icon, int amount) {
        for (Entry e : this.entries) {
            if (e.icon.getItem() == icon.getItem()) {
                e.amount += amount;
                e.time = System.nanoTime()/1_000_000L;
                return;
            }
        }
        this.entries.add(0, new Entry(icon.copyWithCount(1), amount));
        while (this.entries.size() > MAX_ROWS) {
            this.entries.remove(this.entries.size() - 1);
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player==null || mc.player!=owner || mc.level!=world || mc.options.hideGui || !ModConfig.hudEnabled || this.entries.isEmpty()) {
            return;
        }
        long life = Math.round(this.duration.get() * 1000);
        long now = System.nanoTime()/1_000_000L;
        Iterator<Entry> it = this.entries.iterator();
        while (it.hasNext()) {
            if (now - it.next().time > life) {
                it.remove();
            }
        }
        int px = this.hudX();
        int py = this.hudY();
        int row = 0;
        for (Entry e : this.entries) {
            long age = now - e.time;
            float alpha = age > life - 400 ? Math.max(0f, (life - age) / 400f) : 1f;
            if (age < 150) {
                alpha = Math.min(alpha, age / 150f);
            }
            String text = "+" + e.amount + " " + e.icon.getHoverName().getString();
            if(row>=HudViewport.rows(g.guiHeight(),hudScale(),0,ROW,MAX_ROWS))break;
            int cap=hudWidth();
            if(cap<27)break;
            int w=Math.min(cap,ModFont.width(mc.font,text)+26);
            int rx=px+cap-w;
            int ry = py + row * ROW;
            HudStyle.panel(g, rx, ry, w, ROW - 2, alpha);
            g.item(e.icon, rx + 2, ry);
            int a = Math.round(alpha * 255) << 24;
            ModFont.draw(g,mc.font,ModFont.head(mc.font,text,w-25),rx+21,ry+4,a|0xF4F5FA,false);
            row++;
        }
    }

    @Override
    public String hudLabel() {
        return "Item Pickup Feed";
    }

    @Override
    public int hudX() {
        int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int v = Math.round(this.x.get());
        return HudViewport.clampPosition(v<0?sw-(int)Math.ceil(hudWidth()*hudScale())-4:v,sw,hudWidth(),hudScale());
    }

    @Override
    public int hudY() {
        int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int v = Math.round(this.y.get());
        return HudViewport.clampPosition(v<0?sh/2-20:v,sh,hudHeight(),hudScale());
    }

    @Override
    public int hudWidth() {
        return Math.min(WIDTH,HudViewport.logical(Minecraft.getInstance().getWindow().getGuiScaledWidth(),hudScale()));
    }

    @Override
    public int hudHeight() {
        return HudViewport.rows(Minecraft.getInstance().getWindow().getGuiScaledHeight(),hudScale(),0,ROW,MAX_ROWS)*ROW;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
