package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Звук сердцебиения при малом здоровье: чем меньше здоровья, тем чаще. */
public class HeartbeatModule extends Module {

    private final NumberSetting threshold = register(new NumberSetting("Below", "Start beating below this many hearts", 1, 10, 0.5f, 4, " ♥"));
    private final NumberSetting volume = register(new NumberSetting("Volume", "How loud the heartbeat is", 0.1f, 1f, 0.05f, 0.6f, ""));

    private int cooldown;

    public HeartbeatModule() {
        super("Heartbeat", "A heartbeat sound when your health is low, faster as it drops", Category.OVERVIEW, false);
    }

    @Override
    public void onTick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isDeadOrDying() || p.isCreative() || p.isSpectator()) {
            return;
        }
        float hearts = p.getHealth() / 2f;
        if (hearts > this.threshold.get()) {
            this.cooldown = 0;
            return;
        }
        if (--this.cooldown > 0) {
            return;
        }
        float k = hearts / this.threshold.get();
        this.cooldown = Math.round(10 + 14 * k); // 0.5-1.2 с между ударами
        var sounds = Minecraft.getInstance().getSoundManager();
        sounds.play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 1f, this.volume.get()));
    }
}
