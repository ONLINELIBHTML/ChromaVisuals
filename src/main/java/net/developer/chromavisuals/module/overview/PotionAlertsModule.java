package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.Set;

/** Предупреждает, когда полезный эффект (огнестойкость, ночное зрение...) скоро закончится. */
public class PotionAlertsModule extends Module {

    private final NumberSetting before = register(new NumberSetting("Warn Before", "Seconds before the effect ends", 3, 60, 1, 10, "s"));
    private final BooleanSetting sound = register(new BooleanSetting("Sound", "Play a sound with the warning", true));
    private final BooleanSetting badToo = register(new BooleanSetting("Bad Effects Too", "Also warn about harmful effects ending", false));

    private final Set<Holder<MobEffect>> warned = new HashSet<>();
    private LocalPlayer owner;

    public PotionAlertsModule() {
        super("Potion Alerts", "Warns when an effect is about to end", Category.OVERVIEW, false);
    }

    @Override protected void onDisable() {
        warned.clear();
        owner = null;
    }

    @Override
    public void onTick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (owner != p) {
            warned.clear();
            owner = p;
        }
        if (p == null) {
            this.warned.clear();
            return;
        }
        int limit = Math.round(this.before.get() * 20);
        Set<Holder<MobEffect>> active = new HashSet<>();
        for (MobEffectInstance inst : p.getActiveEffects()) {
            Holder<MobEffect> effect = inst.getEffect();
            active.add(effect);
            if (inst.isInfiniteDuration() || (!this.badToo.get() && !effect.value().isBeneficial())) {
                this.warned.remove(effect);
                continue;
            }
            if (inst.getDuration() > limit + 20) {
                // эффект продлили - можно предупредить снова
                this.warned.remove(effect);
                continue;
            }
            if (inst.getDuration() <= limit && this.warned.add(effect)) {
                NotificationsModule.push("Effect running out", effect.value().getDisplayName().getString(),
                        0xFF000000 | effect.value().getColor(), new ItemStack(Items.POTION));
                if (this.sound.get()) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.2f));
                }
            }
        }
        this.warned.retainAll(active);
    }
}
