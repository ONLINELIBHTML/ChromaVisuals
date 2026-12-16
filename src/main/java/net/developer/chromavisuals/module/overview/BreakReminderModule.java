package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Мягкое напоминание сделать перерыв после долгой игры без пауз. */
public class BreakReminderModule extends Module {

    private final NumberSetting every = register(new NumberSetting("Every", "Remind after this much play time", 15, 180, 5, 60, " min"));

    private long playedTicks;

    public BreakReminderModule() {
        super("Break Reminder", "Reminds you to rest your eyes after a long session", Category.OVERVIEW, false);
    }

    @Override
    protected void onEnable() {
        this.playedTicks = 0;
    }

    @Override
    public void onTick() {
        this.playedTicks++;
        long limit = Math.round(this.every.get() * 60 * 20);
        if (this.playedTicks >= limit) {
            this.playedTicks = 0;
            NotificationsModule.push("Time for a break", "You have been playing for a while. Rest your eyes for a bit",
                    0xFF5BDA6A, new ItemStack(Items.CLOCK));
        }
    }
}
