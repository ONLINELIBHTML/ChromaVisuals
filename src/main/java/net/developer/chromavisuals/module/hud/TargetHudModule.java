package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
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
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Locale;

/**
 * Target HUD: панель с информацией о цели - на кого вы смотрите или кого недавно ударили.
 * Имя, расстояние, здоровье (с плавной анимацией), поглощение, броня и сравнение с вашим здоровьем.
 */
public class TargetHudModule extends Module implements HudDraggable {

    private final net.developer.chromavisuals.api.module.ModeSetting style = register(
            new net.developer.chromavisuals.api.module.ModeSetting("Style","Target health display",
                    new String[]{"Classic","Spectrum","Segments"},1));
    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 10, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 120, " px"));
    private final NumberSetting width = register(new NumberSetting("Width", "Panel width", 120, 260, 2, 160, " px"));
    private final BooleanSetting showDistance = register(new BooleanSetting("Show Distance", "Distance to the target", true));
    private final BooleanSetting showArmor = register(new BooleanSetting("Show Armor", "Armor points of the target", true));
    private final BooleanSetting showCompare = register(new BooleanSetting(
            "Show Comparison", "Whether you are ahead or behind in health", true));
    private final BooleanSetting mobModel = register(new BooleanSetting("Mob Avatar", "Show the mob model as the avatar instead of a letter", true));
    private final BooleanSetting hearts = register(new BooleanSetting("Hearts", "A row of hearts like in vanilla under the health bar", true));
    private final NumberSetting holdSeconds = register(new NumberSetting(
            "Hold Time", "How long to keep showing the target after you look away or stop hitting it", 0, 10, 1, 3, " s"));

    private LivingEntity lastTarget;
    private int lastSeenTick;
    private float shownHealth = -1f;
    private LivingEntity shownFor;

    public TargetHudModule() {
        super("Target HUD", "Info panel about your target",
                Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    private LivingEntity resolveTarget(Minecraft mc, LocalPlayer player) {
        int hold = Math.round(this.holdSeconds.get()) * 20;

        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living && living != player) {
            this.lastTarget = living;
            this.lastSeenTick = player.tickCount;
            return living;
        }

        if (this.lastTarget != null && this.lastTarget.isAlive() && !this.lastTarget.isRemoved()
                && player.tickCount - this.lastSeenTick <= hold) {
            return this.lastTarget;
        }

        this.lastTarget = null;
        LivingEntity hurt = player.getLastHurtMob();

        if (hurt != null && hurt.isAlive() && player.tickCount - player.getLastHurtMobTimestamp() <= hold) {
            return hurt;
        }

        return null;
    }

    private static int healthColor(float ratio) {
        ratio = Math.max(0f, Math.min(1f, ratio));
        int r = ratio < 0.5f ? 229 : Math.round(229 - (229 - 61) * ((ratio - 0.5f) / 0.5f));
        int g = ratio < 0.5f ? Math.round(72 + (200 - 72) * (ratio / 0.5f)) : 200 + Math.round(14 * ((ratio - 0.5f) / 0.5f));
        return 0xFF000000 | (r << 16) | (g << 8) | 0x4D;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;

        if (player == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        LivingEntity target = this.resolveTarget(mc, player);
        boolean editing = mc.screen instanceof ChatScreen;

        if (target == null && !editing) {
            this.shownHealth = -1f;
            return;
        }

        Font font = mc.font;
        int px = Math.round(this.x.get());
        int py = Math.round(this.y.get());
        int w = Math.round(this.width.get());
        int h = this.hudHeight();

        String name = target == null ? "Target name" : target.getName().getString();
        float max = target == null ? 20f : Math.max(1f, target.getMaxHealth());
        float health = target == null ? 14f : Math.max(0f, target.getHealth());
        float absorption = target == null ? 0f : target.getAbsorptionAmount();

        if (this.shownFor != target || this.shownHealth < 0f) {
            this.shownFor = target;
            this.shownHealth = health;
        } else {
            this.shownHealth += (health - this.shownHealth) * 0.2f; // плавная анимация полоски
        }

        float appear = HudStyle.appear("target_hud", true);
        HudStyle.panel(g, px, py, w, h, appear);

        // Аватар: лицо скина для игроков, буква в круге для мобов
        int face = 24;
        int fx = px + 6;
        int fy = py + 6;
        if (target instanceof AbstractClientPlayer other) {
            PlayerFaceExtractor.extractRenderState(g, other.getSkin(), fx, fy, face);
        } else if (target != null && this.mobModel.get()) {
            // у мобов в рамке их модель, смотрит на зрителя
            UiTheme.rrect(g, fx, fy, face, face, 6, UiTheme.withAlpha(UiTheme.hudAccent(), 0.25f));
            net.developer.chromavisuals.client.render.EntityPreview.draw(g, fx, fy, fx + face, fy + face,
                    net.developer.chromavisuals.client.render.EntityPreview.fitSize(target, face, face), target, 25f, 0f, 0f, 1f);
        } else {
            UiTheme.rrect(g, fx, fy, face, face, 6, UiTheme.withAlpha(UiTheme.hudAccent(), 0.35f));
            String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            ModFont.drawBold(g, font, letter, fx + (face - ModFont.widthBold(font, letter)) / 2, fy + (face - font.lineHeight) / 2 + 1,
                    0xFFFFFFFF, false);
        }

        int tx = fx + face + 7;
        int right = px + w - 7;

        String distance = this.showDistance.get() && target != null
                ? String.format(Locale.ROOT, "%.1fm", Math.sqrt(player.distanceToSqr(target))) : null;
        int distW = distance != null ? ModFont.width(font, distance) + 6 : 0;
        ModFont.drawBold(g, font, ModFont.head(font, name, right - tx - distW), tx, py + 6, 0xFFFFFFFF, false);
        if (distance != null) {
            ModFont.draw(g, font, distance, right - ModFont.width(font, distance), py + 6, HudStyle.LABEL, false);
        }

        // Здоровье: пилюля + поглощение поверх тонкой линией
        int barX = tx;
        int barW = right - tx;
        int barY = py + 18;
        float frac = Math.min(1f, this.shownHealth / max);
        if (style.index() == 0) {
            HudStyle.bar(g,barX,barY,barW,5,frac,healthColor(frac),appear);
        } else {
            int steps = style.index()==1 ? 24 : 10;
            int end = barX+Math.round(barW*frac);
            UiTheme.rrect(g,barX,barY,barW,5,2,UiTheme.withAlpha(0x44FFFFFF,appear));
            for (int i=0;i<steps;i++) {
                int left=barX+barW*i/steps;
                int segmentEnd=Math.min(end,barX+barW*(i+1)/steps-(style.index()==2?1:0));
                int c=net.developer.chromavisuals.module.visuals.NeonStudioModule.spectrum(i/(float)(steps-1));
                if (segmentEnd>left) UiTheme.fill(g,left,barY,segmentEnd,barY+5,UiTheme.withAlpha(c,appear));
            }
        }
        if (absorption > 0f) {
            UiTheme.rrect(g, barX, barY - 2, Math.max(2, Math.round(barW * Math.min(1f, absorption / max))), 2, 1, 0xFFF5B83D);
        }

        String hp = String.format(Locale.ROOT, "%.1f HP", health);
        HudStyle.text(g, font, hp, tx, py + 26, 0xFFE8E8F4, 1f);

        if (this.showArmor.get() && target != null) {
            String armor = "Armor " + target.getArmorValue();
            HudStyle.text(g, font, armor, right - ModFont.width(font, armor), py + 26, 0xFF8FA3FF, 1f);
        }

        int extra = 0;
        if (this.hearts.get()) {
            int hw = net.developer.chromavisuals.client.HeartRow.width(max, absorption);
            float hs = Math.min(1f, (px + w - 7 - (px + 7)) / (float) hw);
            net.developer.chromavisuals.client.HeartRow.draw(g, px + 7, py + 38, health, max, absorption, hs, appear);
            extra = 12;
        }

        if (this.showCompare.get() && target != null) {
            float mine = player.getHealth() + player.getAbsorptionAmount();
            float theirs = health + absorption;
            boolean ahead = mine >= theirs;
            String text = ahead ? "You are ahead" : "You are behind";
            HudStyle.text(g, font, text, px + 7, py + 40 + extra, ahead ? 0xFF3DD68C : 0xFFE5484D, 1f);
        }
    }

    // ---- HudDraggable ----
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
        return Math.round(this.width.get());
    }

    @Override
    public int hudHeight() {
        return (this.showCompare.get() ? 52 : 38) + (this.hearts.get() ? 12 : 0);
    }

    @Override
    public void setHudPosition(int newX, int newY) {
        this.x.set(newX);
        this.y.set(newY);
    }
}
