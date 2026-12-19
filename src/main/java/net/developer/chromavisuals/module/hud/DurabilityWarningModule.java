package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Предупреждение о прочности: если броня или предмет в руке почти сломаны, их значок
 * мигает красным, а в уведомлениях появляется предупреждение (один раз на предмет).
 */
public class DurabilityWarningModule extends Module implements HudDraggable {

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 200, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 200, " px"));
    private final NumberSetting threshold = register(new NumberSetting("Threshold", "Warn when durability is below this", 2, 50, 1, 10, "%"));
    private final BooleanSetting notify = register(new BooleanSetting("Notification", "Also show a notification (needs Notifications on)", true));
    private final BooleanSetting center = register(new BooleanSetting("Center Text", "Big blinking text under the crosshair: ARMOR / SWORD ABOUT TO BREAK", true));
    private final BooleanSetting sound = register(new BooleanSetting("Sound", "Play a warning sound when an item gets low", true));
    private final BooleanSetting blink = register(new BooleanSetting("Blink", "The warning blinks to catch your eye", true));

    private final Set<String> warned = new HashSet<>();

    public DurabilityWarningModule() {
        super("Durability Warning", "Warns before armor or tools break", Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    private record Low(ItemStack stack, float frac) {
    }

    private List<Low> low(Minecraft mc) {
        List<Low> out = new ArrayList<>();
        if (mc.player == null) {
            return out;
        }
        float limit = this.threshold.get() / 100f;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
                continue;
            }
            float frac = 1f - stack.getDamageValue() / (float) stack.getMaxDamage();
            if (frac <= limit) {
                out.add(new Low(stack, frac));
            }
        }
        return out;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        Set<String> now = new HashSet<>();
        for (Low l : this.low(mc)) {
            String key = l.stack.getItem().toString();
            now.add(key);
            if (this.notify.get() && !this.warned.contains(key)) {
                int left = l.stack.getMaxDamage() - l.stack.getDamageValue();
                NotificationsModule.push("Almost broken!", l.stack.getHoverName().getString() + ": " + left,
                        0xFFE5484D, l.stack);
            }
            if (this.sound.get() && !this.warned.contains(key) && mc.player != null) {
                mc.player.playSound(net.minecraft.sounds.SoundEvents.ITEM_BREAK.value(), 0.8f, 0.6f);
            }
        }
        this.warned.retainAll(now);
        this.warned.addAll(now);
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        List<Low> list = this.low(mc);
        if (list.isEmpty()) {
            return;
        }

        Font font = mc.font;
        int px = Math.round(this.x.get());
        int py = Math.round(this.y.get());
        float pulse = this.blink.get() ? 0.5f + 0.5f * (float) Math.cos(System.currentTimeMillis() / 180.0) : 1f;

        int cx = px;
        for (Low l : list) {
            String pct = Math.max(0, Math.round(l.frac * 100)) + "%";
            int w = 22 + ModFont.width(font, pct) + 6;
            HudStyle.island(g, cx, py, w, 20, 1f);
            UiTheme.rrectBorder(g, cx, py, w, 20, HudStyle.RADIUS, UiTheme.withAlpha(0xFFE5484D, 0.35f + 0.65f * pulse));
            g.item(l.stack, cx + 2, py + 2);
            ModFont.draw(g, font, pct, cx + 20, py + 6, UiTheme.lerpColor(0xFFFFB3B6, 0xFFE5484D, pulse), false);
            cx += w + 3;
        }

        if (this.center.get()) {
            boolean armor = false;
            boolean weapon = false;
            for (Low l : list) {
                var eq = l.stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
                if (eq != null && eq.slot().isArmor()) {
                    armor = true;
                } else {
                    weapon = true;
                }
            }
            String text = Translations.ui(armor && weapon ? "ARMOR AND WEAPON ABOUT TO BREAK!"
                    : armor ? "ARMOR ABOUT TO BREAK!" : "WEAPON ABOUT TO BREAK!");
            float p2 = 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 140.0);
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            int tw = ModFont.width(font, text);
            ModFont.draw(g, font, text, sw / 2 - tw / 2, sh / 2 + 18, UiTheme.withAlpha(0xFFFF5A5F, p2), true);
        }
    }

    @Override
    public String hudLabel() {
        return this.name();
    }

    @Override
    public int hudX() {
        return Math.round(this.x.get());
    }

    @Override
    public int hudY() {
        return Math.round(this.y.get());
    }

    @Override
    public int hudWidth() {
        return 60;
    }

    @Override
    public int hudHeight() {
        return 20;
    }

    @Override
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
