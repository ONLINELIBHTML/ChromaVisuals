package net.developer.chromavisuals.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Готовые звуки уведомлений из ванильных звуков игры (своих файлов нет).
 * Используется упоминаниями в чате и другими уведомлениями.
 */
public final class NotifySounds {

    public static final String[] NAMES = {
            "XP Orb", "Level Up", "Pling", "Bell", "Chime", "Amethyst", "Bit", "Harp Ding",
            "Firework Twinkle", "Firework Blast", "Firework Launch", "Arrow Ding", "Villager Yes",
            "Trader Yes", "Allay", "Bubble Pop", "Egg Pop", "Bottle", "Toast", "Challenge Complete",
            "Copper Bulb", "Crafter", "Lodestone", "Beacon", "Teleport", "Trident Return", "Sniffer"
    };

    private NotifySounds() {
    }

    private static Object event(int index) {
        return switch (index) {
            case 1 -> SoundEvents.PLAYER_LEVELUP;
            case 2 -> SoundEvents.NOTE_BLOCK_PLING;
            case 3 -> SoundEvents.NOTE_BLOCK_BELL;
            case 4 -> SoundEvents.NOTE_BLOCK_CHIME;
            case 5 -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case 6 -> SoundEvents.NOTE_BLOCK_BIT;
            case 7 -> SoundEvents.NOTE_BLOCK_HARP;
            case 8 -> SoundEvents.FIREWORK_ROCKET_TWINKLE;
            case 9 -> SoundEvents.FIREWORK_ROCKET_LARGE_BLAST;
            case 10 -> SoundEvents.FIREWORK_ROCKET_LAUNCH;
            case 11 -> SoundEvents.ARROW_HIT_PLAYER;
            case 12 -> SoundEvents.VILLAGER_YES;
            case 13 -> SoundEvents.WANDERING_TRADER_YES;
            case 14 -> SoundEvents.ALLAY_ITEM_TAKEN;
            case 15 -> SoundEvents.BUBBLE_POP;
            case 16 -> SoundEvents.CHICKEN_EGG;
            case 17 -> SoundEvents.BOTTLE_FILL;
            case 18 -> SoundEvents.UI_TOAST_IN;
            case 19 -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
            case 20 -> SoundEvents.COPPER_BULB_TURN_ON;
            case 21 -> SoundEvents.CRAFTER_CRAFT;
            case 22 -> SoundEvents.LODESTONE_COMPASS_LOCK;
            case 23 -> SoundEvents.BEACON_ACTIVATE;
            case 24 -> SoundEvents.ENDERMAN_TELEPORT;
            case 25 -> SoundEvents.TRIDENT_RETURN;
            case 26 -> SoundEvents.SNIFFER_HAPPY;
            default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
        };
    }

    /** Проиграть звук как звук интерфейса (слышно всегда, не зависит от позиции). */
    @SuppressWarnings("unchecked")
    public static void play(int index, float volume, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) {
            return;
        }
        Object e = event(index);
        SoundEvent sound = e instanceof Holder<?> holder ? ((Holder<SoundEvent>) holder).value() : (SoundEvent) e;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, Math.max(0.05f, Math.min(1f, volume))));
    }
}
