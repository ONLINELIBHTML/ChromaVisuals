package net.developer.chromavisuals.module.pvp;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ChromaVisualsClient;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Броня и предметы в руках над другими игроками: шлем, нагрудник,
 * штаны, ботинки, основная и вторая рука, у каждого прочность.
 * Видно только то, что и так рисует игра на модели игрока.
 */
public class EnemyArmorModule extends Module {

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final NumberSetting range = register(new NumberSetting(
            "Range", "Show only for players this close", 4, 64, 1, 24, " bl."));
    private final BooleanSetting hands = register(new BooleanSetting(
            "Held Items", "Also show what the player holds in both hands", true));
    private final ModeSetting durability = register(new ModeSetting(
            "Durability", "How to show the durability of each piece", new String[]{"Percent", "Bar", "Both", "Off"}, 0));
    private final BooleanSetting background = register(new BooleanSetting(
            "Background", "Dark plate behind the icons", true));
    private final BooleanSetting onlyVisible = register(new BooleanSetting(
            "Only Visible", "Skip players hidden behind blocks", true));
    private final BooleanSetting skipEmpty = register(new BooleanSetting(
            "Hide Empty Slots", "Do not leave gaps for missing armor", true));
    private final BooleanSetting mobs = register(new BooleanSetting(
            "Include Mobs", "Also show for mobs in armor (zombies, skeletons, piglins)", false));
    private final NumberSetting size = register(new NumberSetting(
            "Size", "Size of the icons", 0.5f, 2.5f, 0.1f, 1f, "x"));
    private final NumberSetting height = register(new NumberSetting(
            "Height", "How high above the head, so it does not cover the name tag", 0f, 2f, 0.05f, 0.6f, " bl."));

    private final List<LivingEntity> targets = new ArrayList<>();
    private final double[] proj = new double[3];
    private final List<ItemStack> row = new ArrayList<>();

    public EnemyArmorModule() {
        super("Enemy Armor", "Armor and held items above other players", Category.PVP, false);
    }

    @Override
    protected void onDisable() {
        this.targets.clear();
    }

    @Override
    public void onTick() {
        this.targets.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        double r = this.range.get();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Player || (this.mobs.get() && e instanceof Mob)) || !(e instanceof LivingEntity p)) {
                continue;
            }
            if (p == mc.player || p.isInvisible() || !p.isAlive() || p.isSpectator()
                    || p.distanceToSqr(mc.player) > r * r) {
                continue;
            }
            if (this.onlyVisible.get() && !mc.player.hasLineOfSight(p)) {
                continue;
            }
            this.targets.add(p);
        }
        // ближние рисуем последними, чтобы были поверх дальних
        this.targets.sort((a, b) -> Double.compare(b.distanceToSqr(mc.player), a.distanceToSqr(mc.player)));
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.targets.isEmpty() || mc.options.hideGui || !ModConfig.hudEnabled
                || ChromaVisualsClient.screenHidesHud(mc) || !WorldProjector.begin(mc)) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        int mode = this.durability.index();
        for (LivingEntity p : this.targets) {
            if (p.isRemoved()) {
                continue;
            }
            collect(p);
            if (this.row.isEmpty()) {
                continue;
            }
            Entity e = p;
            double x = e.xo + (e.getX() - e.xo) * partial;
            double y = e.yo + (e.getY() - e.yo) * partial + e.getBbHeight() + 0.35 + this.height.get();
            double z = e.zo + (e.getZ() - e.zo) * partial;
            if (!WorldProjector.project(x, y, z, this.proj)) {
                continue;
            }
            float scale = (float) Math.max(0.45, Math.min(1.3, WorldProjector.pixelsPerBlock(this.proj[2]) / 50.0)) * this.size.get();
            int cell = 18;
            int textH = (mode == 0 || mode == 2) ? 8 : 0;
            int w = this.row.size() * cell;
            int h = 17 + textH;

            g.pose().pushMatrix();
            g.pose().translate((float) this.proj[0], (float) this.proj[1]);
            g.pose().scale(scale, scale);
            int x0 = -w / 2;
            int y0 = -h;
            if (this.background.get()) {
                UiTheme.fill(g, x0 - 2, y0 - 2, x0 + w + 2, y0 + h + 1, 0x90101018);
            }
            for (int i = 0; i < this.row.size(); i++) {
                ItemStack stack = this.row.get(i);
                if (stack.isEmpty()) {
                    continue;
                }
                int ix = x0 + i * cell + 1;
                g.item(stack, ix, y0);
                if (mode == 1 || mode == 2) {
                    g.itemDecorations(mc.font, stack, ix, y0);
                } else if (stack.getCount() > 1) {
                    g.itemDecorations(mc.font, stack, ix, y0, String.valueOf(stack.getCount()));
                }
                if ((mode == 0 || mode == 2) && stack.isDamageableItem()) {
                    int max = Math.max(1, stack.getMaxDamage());
                    float left = 1f - stack.getDamageValue() / (float) max;
                    String txt = Math.round(left * 100) + "";
                    int color = left > 0.5f ? UiTheme.lerpColor(0xFFF2D14A, 0xFF5BDA6A, (left - 0.5f) * 2f)
                            : UiTheme.lerpColor(0xFFE5484D, 0xFFF2D14A, left * 2f);
                    g.pose().pushMatrix();
                    g.pose().translate(ix + 8, y0 + 17);
                    g.pose().scale(0.75f, 0.75f);
                    ModFont.draw(g, mc.font, txt, -mc.font.width(txt) / 2, 0, color, true);
                    g.pose().popMatrix();
                }
            }
            g.pose().popMatrix();
        }
    }

    private void collect(LivingEntity p) {
        this.row.clear();
        if (this.hands.get()) {
            add(p.getItemBySlot(EquipmentSlot.MAINHAND));
        }
        for (EquipmentSlot slot : ARMOR) {
            add(p.getItemBySlot(slot));
        }
        if (this.hands.get()) {
            add(p.getItemBySlot(EquipmentSlot.OFFHAND));
        }
        // одни пустые слоты (без брони и с пустыми руками) не показываем
        boolean any = false;
        for (ItemStack s : this.row) {
            if (!s.isEmpty()) {
                any = true;
                break;
            }
        }
        if (!any) {
            this.row.clear();
        }
    }

    private void add(ItemStack stack) {
        if (stack.isEmpty() && this.skipEmpty.get()) {
            return;
        }
        this.row.add(stack);
    }
}
