package net.developer.chromavisuals.api.module;

import java.util.HashMap;
import java.util.Map;

/**
 * Раскладка функций по вкладкам меню в одном месте: так проще держать порядок,
 * когда функций сотни. Чего нет в таблице, остаётся в категории из конструктора.
 */
final class MenuLayout {

    private static final Map<String, Category> PLACE = new HashMap<>();

    private MenuLayout() {
    }

    private static void put(Category category, String... names) {
        for (String name : names) {
            PLACE.put(name, category);
        }
    }

    static {
        // Внешний вид мира и экрана
        put(Category.VISUALS, "Fog", "Clouds & Haze", "Bloom", "Motion Blur", "Shaders Lite", "Rainbow", "Shooting Stars",
                "Vignette");
        // Чат
        put(Category.CHAT, "Chat Calculator", "Chat Emojis", "Chat Filter", "Chat History+", "Chat Mentions", "Chat Tweaks",
                "Clear Chat", "Chat Translator", "Share Coordinates");
        // Удобства
        put(Category.UTILITY, "Better Tooltips", "Break Reminder", "Death Recap", "Ender Chest Memory", "Inventory Search",
                "Last Server Button", "Reconnect Button", "Mute When Unfocused", "Sound Filters", "Heartbeat",
                "Potion Alerts", "Streamer Mode", "Tab Ping Numbers", "Window Title", "Profile Hotkeys", "Shulker Preview",
                "Rarity Slots", "Compost Info", "Fuel Info", "Inventory Total", "Stack Size");
        // Мир
        put(Category.WORLD, "World Alerts", "Biome", "Climate", "Weather", "Weather Forecast", "Time of Day", "World Day",
                "Moon Phase", "Full Moon In", "Day/Night Timer", "Sleep Status", "Phantom Timer", "Slime Chunk",
                "World Border");
        // Музыка, видео, Discord
        put(Category.MEDIA, "Lyrics", "Discord RPC", "Video Recorder", "Spectrum HUD", "Play/Pause", "Next Track",
                "Previous Track", "Mute PC", "Volume Up", "Volume Down", "Music Widget", "Death Screenshot");
        // Экранные виджеты
        put(Category.HUD, "Analog Clock", "Day Progress", "Custom Text", "Paper Doll");
        // Производительность и сеть
        put(Category.PERFORMANCE, "Optimization", "Ping Graph", "Players Online", "Server");
        // Info → Player
        put(Category.PLAYER, "Health HUD", "Hunger HUD", "Saturation HUD", "Air HUD", "Armor HUD", "XP HUD", "XP Info",
                "AFK Timer", "Odometer", "Food Needed", "Potion Effects");
        // Info → Blocks
        put(Category.BLOCKS, "Best Tool", "Crop Growth", "Mining Time", "Redstone Info", "Rangefinder", "Light Level",
                "Mining Stats", "Ore Levels");
        // Info → Items
        put(Category.ITEMS, "Held Item Total");
    }

    static Category place(String name, Category fallback) {
        return PLACE.getOrDefault(name, fallback);
    }
}
