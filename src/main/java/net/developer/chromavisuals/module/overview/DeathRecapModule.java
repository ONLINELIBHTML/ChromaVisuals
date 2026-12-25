package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** После смерти - короткая сводка в чате: где, от чего, сколько прожили и сколько вещей выпало. */
public class DeathRecapModule extends Module {

    private boolean wasDead;
    private int lastStacks;
    private long aliveSince = System.currentTimeMillis();
    private Object connection;

    public DeathRecapModule() {
        super("Death Recap", "Where and how you died", Category.OVERVIEW, false);
    }

    @Override protected void onDisable() {
        connection = null;
        wasDead = false;
        lastStacks = 0;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            return;
        }
        boolean dead = p.isDeadOrDying();
        if (connection != mc.getConnection() || connection == null) {
            connection = mc.getConnection();
            wasDead = dead;
            lastStacks = 0;
            aliveSince = System.currentTimeMillis();
        }
        if (!dead) {
            // к моменту смерти инвентарь уже пуст, поэтому считаем заранее
            this.lastStacks = countStacks(p);
        }
        if (dead && !this.wasDead) {
            this.report(mc, p);
        }
        if (!dead && this.wasDead) {
            this.aliveSince = System.currentTimeMillis();
        }
        this.wasDead = dead;
    }

    private static int countStacks(LocalPlayer p) {
        int stacks = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.isEmpty()) {
                stacks++;
            }
        }
        return stacks;
    }

    private void report(Minecraft mc, LocalPlayer p) {
        long alive = Math.max(0, (System.currentTimeMillis() - this.aliveSince) / 1000);
        int stacks = this.lastStacks;
        DamageSource source = p.getLastDamageSource();
        Entity killer = source == null ? null : source.getEntity();
        String cause = killer != null ? killer.getName().getString()
                : source != null ? source.getMsgId().replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ').toLowerCase(java.util.Locale.ROOT) : "unknown";

        Component msg = Component.literal("☠ Death Recap").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                .append(Component.literal("\n  Where: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(StreamerModeModule.hideCoords() ? "*** *** ***" : p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ()
                        + " (" + mc.level.dimension().identifier().getPath() + ")").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("\n  Cause: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(cause).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("\n  Lived: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(alive / 60 + " min " + alive % 60 + " s").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("\n  Items on you: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(stacks + " stacks").withStyle(ChatFormatting.WHITE));
        mc.gui.getChat().addClientSystemMessage(msg);
    }
}
