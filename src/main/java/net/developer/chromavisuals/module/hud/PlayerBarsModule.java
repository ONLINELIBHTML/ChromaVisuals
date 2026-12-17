package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Полоски здоровья над другими игроками (и, по желанию, мобами): имя, здоровье, поглощение, броня.
 * Сервер не передаёт клиенту уровень голода других игроков, поэтому голод показать невозможно -
 * доступно только то, что видно клиенту: здоровье, поглощение и броня.
 */
public class PlayerBarsModule extends Module {

    private static final int MAX_ENTITIES = 24;

    private final NumberSetting maxDistance = register(new NumberSetting(
            "Max Distance", "Players farther than this get no bars", 8, 128, 4, 48, " bl."));
    private final net.developer.chromavisuals.api.module.ModeSetting style = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Style", "Bar, hearts like in vanilla, or both", new String[]{"Bar", "Hearts", "Both"}, 2));
    private final BooleanSetting showNames = register(new BooleanSetting(
            "Show Names", "Show the player name above the bar", true));
    private final BooleanSetting showValue = register(new BooleanSetting(
            "Show Health Value", "Show the health number next to the name", true));
    private final BooleanSetting showArmor = register(new BooleanSetting(
            "Show Armor", "Show a thin armor bar under the health bar", true));
    private final BooleanSetting onlyVisible = register(new BooleanSetting(
            "Only Visible", "Skip players hidden behind blocks", true));
    private final BooleanSetting includeMobs = register(new BooleanSetting(
            "Include Mobs", "Also show bars over mobs", false));

    private final NumberSetting heartSize = register(new NumberSetting(
            "Heart Size", "Size of the hearts row", 0.5f, 3f, 0.1f, 1.3f, "x"));
    private final NumberSetting textSize = register(new NumberSetting(
            "Text Size", "Size of the name and health number", 0.5f, 3f, 0.1f, 1f, "x"));

    public PlayerBarsModule() {
        super("Player Bars", "Health bars above players",
                Category.HUD, false);
    }

    private static int healthColor(float ratio) {
        ratio = Math.max(0f, Math.min(1f, ratio));
        int r;
        int g;

        if (ratio < 0.5f) {
            r = 229;
            g = Math.round(72 + (200 - 72) * (ratio / 0.5f));
        } else {
            r = Math.round(229 - (229 - 61) * ((ratio - 0.5f) / 0.5f));
            g = 200 + Math.round((214 - 200) * ((ratio - 0.5f) / 0.5f));
        }

        return 0xFF000000 | (r << 16) | (g << 8) | 0x4D;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;

        if (self == null || mc.level == null || mc.options.hideGui || !ModConfig.hudEnabled || net.developer.chromavisuals.client.ChromaVisualsClient.screenHidesHud(mc)) {
            return;
        }

        if (!WorldProjector.begin(mc)) {
            return;
        }

        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        double limit = this.maxDistance.get() * this.maxDistance.get();
        List<LivingEntity> targets = new ArrayList<>();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || entity == self || entity instanceof ArmorStand
                    || !living.isAlive() || living.isInvisible()) {
                continue;
            }

            boolean isPlayer = entity instanceof Player;

            if (!isPlayer && !this.includeMobs.get()) {
                continue;
            }

            if (entity instanceof Player player && player.isSpectator()) {
                continue;
            }

            if (entity.distanceToSqr(self) > limit) {
                continue;
            }

            if (this.onlyVisible.get() && !self.hasLineOfSight(entity)) {
                continue;
            }

            targets.add(living);
        }

        targets.sort(Comparator.comparingDouble(e -> -e.distanceToSqr(self))); // дальние рисуем первыми
        int skip = Math.max(0, targets.size() - MAX_ENTITIES);
        Font font = mc.font;
        double[] point = new double[3];

        for (int i = skip; i < targets.size(); i++) {
            LivingEntity entity = targets.get(i);
            Vec3 pos = entity.getPosition(partial);

            if (!WorldProjector.project(pos.x, pos.y + entity.getBbHeight() + 0.35, pos.z, point)) {
                continue;
            }

            this.drawBar(graphics, font, entity, (int) Math.round(point[0]), (int) Math.round(point[1]), point[2]);
        }
    }

    private void drawBar(GuiGraphicsExtractor g, Font font, LivingEntity entity, int cx, int cy, double depth) {
        float max = Math.max(1f, entity.getMaxHealth());
        float health = Math.max(0f, entity.getHealth());
        float absorption = entity.getAbsorptionAmount();

        int barW = (int) Math.max(28, Math.min(70, Math.round(120.0 / Math.sqrt(Math.max(4.0, depth)))));
        int barH = 5;
        int x = cx - barW / 2;
        int y = cy - barH;

        String text = "";

        if (this.showNames.get()) {
            text = entity.getName().getString();
        }

        if (this.showValue.get()) {
            String hp = String.format(Locale.ROOT, "%.1f", health + absorption);
            text = text.isEmpty() ? hp : text + "  " + hp;
        }

        int heartsH = 0;
        if (this.style.index() != 0) {
            float hs = (barW >= 50 ? 1f : 0.75f) * this.heartSize.get();
            int hw = Math.round(net.developer.chromavisuals.client.HeartRow.width(max, absorption) * hs);
            heartsH = Math.round(10 * hs);
            int hy = this.style.index() == 2 ? y - heartsH - 1 : y - 2;
            net.developer.chromavisuals.client.HeartRow.draw(g, cx - hw / 2, hy, health, max, absorption, hs, 1f);
        }

        if (!text.isEmpty()) {
            float ts = this.textSize.get();
            int th = Math.round(10 * ts);
            int ty = this.style.index() == 2 ? y - th - 1 - heartsH - 1 : this.style.index() == 1 ? y - th - 3 : y - th - 1;
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(cx, ty);
            pose.scale(ts, ts);
            ModFont.draw(g, font, text, -ModFont.width(font, text) / 2, 0, 0xFFFFFFFF, true);
            pose.popMatrix();
        }

        if (this.style.index() == 1) {
            return;
        }

        // Полоска здоровья в стиле HUD (в Glass/Minimal - скруглённая "пилюля")
        float frac = Math.min(1f, health / max);
        net.developer.chromavisuals.client.HudStyle.bar(g, x, y, barW, barH, frac, healthColor(frac), 1f);

        if (absorption > 0f) {
            int extra = Math.round(barW * Math.min(1f, absorption / max));
            net.developer.chromavisuals.client.gui.components.UiTheme.rrect(g, x, y - 2, Math.max(2, extra), 2, 1, 0xFFF5B83D);
        }

        if (this.showArmor.get()) {
            int armor = entity.getArmorValue();

            if (armor > 0) {
                int armorFill = Math.round(barW * Math.min(1f, armor / 20f));
                g.fill(x - 1, y + barH + 1, x + barW + 1, y + barH + 4, 0xCC000000);
                g.fill(x, y + barH + 2, x + armorFill, y + barH + 3, 0xFF8FA3FF);
            }
        }
    }
}
