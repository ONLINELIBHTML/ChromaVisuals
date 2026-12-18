package net.developer.chromavisuals.api.module;

import java.util.HashMap;
import java.util.Map;

/**
 * Какие функции объединены в одну карточку меню. Части остаются отдельными
 * функциями в конфиге, поэтому старые настройки игроков не теряются.
 * Части, которых нет в сборке, просто пропускаются.
 */
public final class FeatureGroups {

    private FeatureGroups() {
    }

    private static Map<String, Module> byName;

    private static void group(String name, Category category, String description, String... parts) {
        ModuleGroup g = new ModuleGroup(name, description, category);
        int added = 0;
        for (String part : parts) {
            Module m = byName.get(part);
            if (m != null && m.menuGroup() == null && !m.isHidden()) {
                g.addPart(m);
                added++;
            }
        }
        if (added > 1) {
            ModuleManager.register(g);
        } else if (added == 1) {
            // одна часть: группа не нужна, функция остаётся сама по себе
            g.parts().get(0).setGroup(null);
        }
    }

    /** Вызывается один раз после регистрации всех функций и до загрузки конфига. */
    public static void install() {
        byName = new HashMap<>();
        for (Module m : ModuleManager.all()) {
            byName.put(m.name(), m);
        }

        // ---- Эффекты ----
        group("Auras", Category.EFFECTS, "Particle aura, glowing circles at your feet, floating halos and a hat",
                "Aura", "Ground Aura", "Ambient Mist", "China Hat");
        group("Trails+", Category.EFFECTS, "Glowing ribbons behind you, your elytra and projectiles",
                "Trails", "Elytra Trail", "Projectile Trails", "Glow Effects");
        group("Player Effects", Category.EFFECTS, "Particles for jumps, landings, splashes, healing, level ups and breath",
                "Jump Effect", "Landing Effect", "Big Splash", "Wet Drips", "Breath Bubbles", "Cold Breath",
                "Heal Hearts", "Level Up Effect", "Speed Lines");
        group("Block Effects", Category.EFFECTS, "Particles when you break or place blocks",
                "Break Effects", "Place Effects");
        group("Ambient Particles", Category.EFFECTS, "Living world: dust, leaves, fireflies, pollen, embers, sparks, ripples",
                "Cave Dust", "Desert Wind", "Falling Leaves", "Fireflies", "Pollen", "Lava Embers", "Torch Sparks",
                "Rain Ripples", "Enchanted Sparkles");
        group("Sky & Weather", Category.EFFECTS, "Sky, clouds, fog, rainbow, shooting stars, winter and weather",
                "Custom Sky", "Clouds & Haze", "Fog", "Rainbow", "Shooting Stars", "Weather Changer", "Winter",
                "Lightning Flash", "Rain on Screen");
        group("Screen Effects", Category.EFFECTS, "Bloom, motion blur, light shaders and screen filters",
                "Shaders Lite", "Bloom", "Motion Blur", "Vignette", "Film Grain", "Scanlines", "Cinematic Bars",
                "Lens Flare");

        // ---- Внешний вид ----
        group("Hand & Items", Category.VISUALS, "Hand position and swing, hand shader, item labels",
                "Custom Hand", "Hand Shader", "Item Labels");
        group("Inventory Look", Category.VISUALS, "Hotbar and inventory colors, background picture, slot rarity",
                "Custom Hotbar", "Inventory Theme", "Rarity Slots", "Hotbar Numbers", "Hotbar Durability");
        group("Combat Visuals", Category.VISUALS, "Hit marker, damage numbers, kill effects, hit color and hurt flash",
                "Hit Marker", "Damage Numbers", "Kill Effects", "Hit Color", "Crit Stars", "Particle Theme", "Hurt Flash");
        group("Health Bars", Category.VISUALS, "Health bars above players and mobs, TNT countdown",
                "Player Bars", "Mob Health Bars", "TNT Timer");
        group("Brightness", Category.VISUALS, "Fullbright and no night vision flashing",
                "Fullbright", "Night Vision Fix");
        group("Screen Tweaks", Category.VISUALS, "Lower fire, clear water, scoreboard size and other overlays",
                "Overlay Tweaks", "Scoreboard Tweaks");

        // ---- HUD ----
        group("Status Bars", Category.HUD, "Health, hunger, saturation, air, armor and XP bars",
                "Health HUD", "Hunger HUD", "Saturation HUD", "Air HUD", "Armor HUD", "XP HUD");
        group("Warnings", Category.HUD, "Danger, durability, height limit and damage direction warnings",
                "Danger Warnings", "Durability Warning", "Damage Direction", "Build Limit");
        group("Item HUD", Category.HUD, "Inventory on screen, picked up items, item cooldowns and counters",
                "Inventory HUD", "Item Pickup Feed", "Item Cooldowns", "Item Counters", "Held Item", "Free Slots",
                "Held Item Total");
        group("Potions", Category.HUD, "Active effects as a list or rings and alerts before they end",
                "Potion Effects", "Potion Rings", "Potion Alerts");
        group("Text & Clocks", Category.HUD, "Notes, your own text, clocks, date and stopwatch",
                "Notes", "Custom Text", "Analog Clock", "Clock", "Date", "Stopwatch", "Watermark");
        group("Crosshair Extras", Category.HUD, "Bow charge, third person crosshair, break progress, biome title",
                "Bow Charge", "F5 Crosshair", "Break Progress", "Biome Title");

        // ---- Инфо ----
        group("Position Info", Category.PLAYER, "Coordinates, direction, dimension, biome, chunk and distances",
                "Coordinates", "Direction", "Dimension", "Biome", "Rotation", "Chunk Coordinates", "Region Coordinates",
                "Distance to Spawn", "Death Coordinates", "Distance to Death", "Portal Coords", "World Border");
        group("Movement Info", Category.PLAYER, "Speed, falling, state, distance walked and AFK time",
                "Speed", "Vertical Speed", "Fall Distance", "Player State", "Odometer", "AFK Timer", "Elytra Info");
        group("Player Info", Category.PLAYER, "XP, food, session time and session stats",
                "XP Info", "Food Needed", "Session Time", "Session Stats", "Paper Doll");
        group("Block Info+", Category.BLOCKS, "Aimed block, best tool, crops, mining, redstone, light and ores",
                "Block Info", "Best Tool", "Crop Growth", "Mining Time", "Redstone Info", "Rangefinder", "Light Level",
                "Mining Stats", "Ore Levels");
        group("Entity Info+", Category.ENTITIES, "Aimed entity, horse stats and nearby players",
                "Entity Info", "Horse Stats", "Nearby Players");

        // ---- PvP ----
        group("Armor", Category.PVP, "Your armor durability and stats, enemy armor above players",
                "Armor Durability", "Armor Stats", "Armor Points", "Enemy Armor");
        group("Combat Info", Category.PVP, "Attack cooldown, damage, reach, combo, combat timer and totems",
                "Attack Cooldown", "Attack Damage", "Last Hit Damage", "Reach Display", "Combo Counter", "Combat Timer",
                "Totem Counter", "Target HUD");
        group("Keystrokes & CPS", Category.PVP, "Pressed keys and clicks per second",
                "Keystrokes", "CPS Counter");

        // ---- Камера ----
        group("Camera+", Category.OVERVIEW, "Zoom, free look, third person distance, no bobbing",
                "Zoom", "Free Look", "Third Person Camera", "Skip Front View", "Camera");

        // ---- Чат ----
        group("Chat+", Category.CHAT, "Timestamps, longer history, filter, mentions, emojis, calculator, translator",
                "Chat Tweaks", "Chat History+", "Chat Mentions", "Chat Filter", "Chat Emojis", "Chat Calculator",
                "Chat Translator", "Clear Chat");
        group("Share Coordinates+", Category.CHAT, "Send or copy your coordinates with a key",
                "Share Coordinates", "Copy Coordinates");

        // ---- Мир ----
        group("World Info", Category.WORLD, "Time, day, weather, moon, sleep, phantoms and slime chunks",
                "Time of Day", "World Day", "Day Progress", "Weather", "Climate", "Weather Forecast", "Moon Phase",
                "Full Moon In", "Day/Night Timer", "Sleep Status", "Phantom Timer", "Slime Chunk");
        group("World Alerts+", Category.WORLD, "Alerts for night, morning, weather and a new day",
                "World Alerts", "New Day Toast");
        group("Waypoints+", Category.WORLD, "Waypoints with beams and a waypoint at your bed",
                "Waypoints", "Bed Waypoint");
        group("World Overlays", Category.WORLD, "Chunk borders and mob spawn spots",
                "Chunk Borders", "Spawn Overlay");

        // ---- Удобства ----
        group("Tooltips", Category.UTILITY, "More info in tooltips, shulker contents, fuel, compost, totals",
                "Better Tooltips", "Shulker Preview", "Fuel Info", "Compost Info", "Inventory Total", "Stack Size");
        group("Inventory Tools", Category.UTILITY, "Search in containers and ender chest memory",
                "Inventory Search", "Ender Chest Memory");
        group("Menu Buttons", Category.UTILITY, "Rejoin and reconnect buttons, window title",
                "Last Server Button", "Reconnect Button", "Window Title");
        group("Sounds", Category.UTILITY, "Mute annoying sounds, quieter in background, heartbeat",
                "Sound Filters", "Mute When Unfocused", "Heartbeat");
        group("Death Tools", Category.UTILITY, "Where and how you died, screenshot on death",
                "Death Recap", "Death Screenshot");
        group("Reminders", Category.UTILITY, "Rest reminder and pop-up notifications",
                "Break Reminder", "Notifications");

        // ---- Медиа ----
        group("Media Keys", Category.MEDIA, "Keys for music and PC volume (Windows)",
                "Play/Pause", "Next Track", "Previous Track", "Mute PC", "Volume Up", "Volume Down", "Share Track");
        group("Music Extras", Category.MEDIA, "Now playing widget, equalizer, visualizer, lyrics and song toasts",
                "Music Widget", "Spectrum HUD", "Music Visualizer", "Lyrics", "Track Change Toast");

        // ---- Стройка ----
        group("Build Tools", Category.BUILD, "Ruler, shape guides, placement preview and facing, placed blocks",
                "Ruler", "Shape Guide", "Placement Preview", "Placement Facing", "Placed Blocks");

        // ---- Производительность ----
        group("Performance Info", Category.PERFORMANCE, "FPS, frame time, memory, CPU, entities and particles",
                "FPS", "Frame Time", "FPS Graph", "Memory", "CPU Usage", "Entity Count", "Particle Count");
        group("Network Info", Category.PERFORMANCE, "Ping, packets, server TPS, lag and players online",
                "Ping", "Ping Graph", "Ping Alert", "Packets", "Server TPS", "Server Lag", "Players Online", "Server");
        group("Window & FPS", Category.PERFORMANCE, "Lower FPS while AFK and borderless window",
                "AFK FPS Limit", "Borderless Window");

        byName = null;
    }
}
