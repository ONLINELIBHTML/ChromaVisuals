package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Перезарядка предметов из инвентаря: жемчуг, щит после топора, хорус, заряд ветра... */
public class ItemCooldownsModule extends Module implements HudDraggable {

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 6, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 250, " px"));

    private final net.developer.chromavisuals.api.module.BooleanSetting showReady = register(new net.developer.chromavisuals.api.module.BooleanSetting(
            "Show Ready Items", "Also list pearls, wind charges and others from your inventory that are ready to use", true));
    private final net.developer.chromavisuals.api.module.BooleanSetting seconds = register(new net.developer.chromavisuals.api.module.BooleanSetting(
            "Show Seconds", "Seconds left next to the bar", true));

    private final net.developer.chromavisuals.api.module.ColorSetting barColor = register(new net.developer.chromavisuals.api.module.ColorSetting(
            "Bar Color", "Color of the cooldown bar", 216, 180, 254, 255).hud());
    private final net.developer.chromavisuals.api.module.ColorSetting readyColor = register(new net.developer.chromavisuals.api.module.ColorSetting(
            "Ready Color", "Color of the bar and text when the item is ready", 61, 214, 140, 255));
    private final net.developer.chromavisuals.api.module.ColorSetting textColor = register(new net.developer.chromavisuals.api.module.ColorSetting(
            "Text Color", "Color of the seconds text", 241, 243, 250, 255));

    /** Предметы с перезарядкой, которые показываем даже когда она не идёт. */
    private static final net.minecraft.world.item.Item[] TRACKED = {
            net.minecraft.world.item.Items.ENDER_PEARL, net.minecraft.world.item.Items.WIND_CHARGE,
            net.minecraft.world.item.Items.CHORUS_FRUIT, net.minecraft.world.item.Items.SHIELD,
            net.minecraft.world.item.Items.GOAT_HORN, net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE};

    /**
     * Последний виденный предмет каждой группы. Нужен, чтобы перезарядка не пропадала,
     * когда вы кинули последний жемчуг и его больше нет в инвентаре.
     */
    private final java.util.Map<Identifier, ItemStack> remembered = new java.util.LinkedHashMap<>();
    /** Когда группа ушла на перезарядку (для подсчёта секунд). */
    private final java.util.Map<Identifier, Long> started = new java.util.HashMap<>();

    private int shown = 1;

    public ItemCooldownsModule() {
        super("Item Cooldowns", "Cooldowns of pearls, shields and more", Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    @Override
    protected void onDisable() {
        this.remembered.clear();
        this.started.clear();
    }

    private static boolean tracked(ItemStack s) {
        if (s.has(net.minecraft.core.component.DataComponents.USE_COOLDOWN)) {
            return true;
        }
        for (net.minecraft.world.item.Item item : TRACKED) {
            if (s.is(item)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        var cooldowns = p.getCooldowns();
        Set<Identifier> inInventory = new HashSet<>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.isEmpty() || !(tracked(s) || cooldowns.isOnCooldown(s))) {
                continue;
            }
            Identifier group = cooldowns.getCooldownGroup(s);
            inInventory.add(group);
            this.remembered.put(group, s.copyWithCount(1));
        }

        List<ItemStack> items = new ArrayList<>();
        List<Identifier> ids = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (var it = this.remembered.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            boolean cooling = cooldowns.isOnCooldown(e.getValue());
            if (cooling) {
                this.started.putIfAbsent(e.getKey(), now);
            } else {
                this.started.remove(e.getKey());
            }
            boolean show = cooling || this.showReady.get() && inInventory.contains(e.getKey());
            if (!cooling && !inInventory.contains(e.getKey())) {
                it.remove(); // перезарядка кончилась, а предмета уже нет
                continue;
            }
            if (show) {
                items.add(e.getValue());
                ids.add(e.getKey());
            }
        }

        this.shown = Math.max(1, items.size());
        if (items.isEmpty()) {
            return;
        }
        int px = this.hudX();
        int py = this.hudY();
        int w = this.hudWidth();
        HudStyle.panel(g, px, py, w, items.size() * 20 + 4, 1f);
        for (int i = 0; i < items.size(); i++) {
            ItemStack s = items.get(i);
            int ry = py + 2 + i * 20;
            g.item(s, px + 3, ry + 1);
            boolean cooling = cooldowns.isOnCooldown(s);
            int barX = px + 23;
            int barW = w - 27 - (this.seconds.get() ? 24 : 0);
            if (!cooling) {
                UiTheme.fill(g, barX, ry + 8, barX + barW, ry + 11, this.readyColor.argb());
                if (this.seconds.get()) {
                    net.developer.chromavisuals.client.ModFont.draw(g, mc.font, net.developer.chromavisuals.Translations.ui("ready"), barX + barW + 3, ry + 5, this.readyColor.argb(), true);
                }
                continue;
            }
            float left = cooldowns.getCooldownPercent(s, partial);
            UiTheme.fill(g, barX, ry + 8, barX + barW, ry + 11, 0x60FFFFFF);
            int end = barX + Math.round(barW*left);
            if (end > barX) {
                UiTheme.rrect(g,barX,ry+8,end-barX,3,1,this.barColor.argb());
                UiTheme.rrect(g,end-2,ry+7,4,5,2,0xDFFFFFFF);
            }
            if (this.seconds.get()) {
                long t0 = this.started.getOrDefault(ids.get(i), now);
                float elapsed = (now - t0) / 1000f;
                String text;
                if (elapsed > 0.15f && left < 0.999f) {
                    float remain = elapsed * left / Math.max(0.001f, 1f - left);
                    text = String.format(java.util.Locale.ROOT, "%.1fs", remain);
                } else {
                    text = "...";
                }
                net.developer.chromavisuals.client.ModFont.draw(g, mc.font, text, barX + barW + 3, ry + 5, this.textColor.argb(), true);
            }
        }
    }

    @Override
    public String hudLabel() {
        return "Item Cooldowns";
    }

    @Override
    public int hudX() {
        int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Math.max(0, Math.min(Math.round(this.x.get()), sw - this.hudWidth()));
    }

    @Override
    public int hudY() {
        // на маленьком экране сохранённая позиция могла оказаться за нижним краем
        int sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return Math.max(0, Math.min(Math.round(this.y.get()), sh - this.hudHeight()));
    }

    @Override
    public int hudWidth() {
        return this.seconds.get() ? 104 : 80;
    }

    @Override
    public int hudHeight() {
        return this.shown * 20 + 4;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
