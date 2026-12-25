package net.developer.chromavisuals.module.world;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.developer.chromavisuals.waypoint.Waypoint;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;

/** Когда вы ложитесь в кровать, на ней появляется точка маршрута «Bed» (старая переносится). */
public class BedWaypointModule extends Module {

    private boolean wasSleeping;
    private Object world;

    public BedWaypointModule() {
        super("Bed Waypoint", "Waypoint at your bed", Category.WORLD, false);
    }

    @Override protected void onDisable() {
        world = null;
        wasSleeping = false;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (world != mc.level) {
            world = mc.level;
            wasSleeping = false;
        }
        if (p == null || mc.level == null) {
            return;
        }
        boolean sleeping = p.isSleeping();
        if (sleeping && !this.wasSleeping) {
            p.getSleepingPos().ifPresent(pos -> this.place(mc, pos));
        }
        this.wasSleeping = sleeping;
    }

    private void place(Minecraft mc, BlockPos pos) {
        String dim = mc.level.dimension().identifier().toString();
        for (Waypoint w : new ArrayList<>(WaypointManager.all())) {
            if ("Bed".equals(w.name) && dim.equals(w.dimension)) {
                WaypointManager.remove(w);
            }
        }
        WaypointManager.add("Bed", pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, dim, 255, 90, 120);
        WaypointManager.save();
        NotificationsModule.push("Bed Waypoint", "Waypoint set on your bed", 0xFFFF5A78, new ItemStack(Items.RED_BED));
    }
}
