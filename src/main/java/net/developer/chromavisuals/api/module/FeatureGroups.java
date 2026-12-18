package net.developer.chromavisuals.api.module;

import java.util.HashMap;
import java.util.Map;

/**
 * Какие функции объединены в одну карточку меню. Объединяются только почти
 * одинаковые функции (одно и то же в разном виде), разные остаются отдельными. Части остаются отдельными
 * функциями в конфиге, поэтому старые настройки игроков не теряются.
 * Части, которых нет в сборке, просто пропускаются.
 */
public final class FeatureGroups {

    private FeatureGroups() {
    }

    private static Map<String, Module> byName;

    private static void group(String name, String description, String... parts) {
        Module first = byName.get(parts[0]);
        ModuleGroup g = new ModuleGroup(name, description, first != null ? first.category() : Category.HUD);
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

        group("Auras", "Auras around you: particles, glowing circles at your feet, floating halos",
                "Aura", "Ground Aura", "Ambient Mist");
        group("Jump & Landing", "Particles when you jump and when you land",
                "Jump Effect", "Landing Effect");
        group("Block Effects", "Particles when you break or place blocks",
                "Break Effects", "Place Effects");
        group("Health Bars", "Health bars above players and mobs",
                "Player Bars", "Mob Health Bars");
        group("Status Bars", "Health, hunger, saturation, air, armor and XP bars",
                "Health HUD", "Hunger HUD", "Saturation HUD", "Air HUD", "Armor HUD", "XP HUD");
        group("Potions", "Active effects as a list or as rings",
                "Potion Effects", "Potion Rings");
        group("Clocks", "Real time as digital or analog clock and the date",
                "Clock", "Analog Clock", "Date");
        group("Coordinates+", "Your coordinates, chunk, region file and matching portal coordinates",
                "Coordinates", "Chunk Coordinates", "Region Coordinates", "Portal Coords");
        group("Distances", "Distance to spawn, to your last death and to the world border",
                "Distance to Spawn", "Distance to Death", "World Border");
        group("Direction+", "Which way you face and exact yaw and pitch",
                "Direction", "Rotation");
        group("Speed+", "Horizontal and vertical speed",
                "Speed", "Vertical Speed");
        group("Armor", "Your armor durability, armor points and protection stats",
                "Armor Durability", "Armor Points", "Armor Stats");
        group("Damage Info", "Damage of your weapon and of your last hit",
                "Attack Damage", "Last Hit Damage");
        group("Keystrokes & CPS", "Pressed keys and clicks per second",
                "Keystrokes", "CPS Counter");
        group("F5 Camera", "Third person camera distance and skipping the front view",
                "Third Person Camera", "Skip Front View");
        group("Chat+", "Timestamps, longer history, filter, mentions, emojis, calculator, clear chat",
                "Chat Tweaks", "Chat History+", "Chat Mentions", "Chat Filter", "Chat Emojis", "Chat Calculator",
                "Clear Chat");
        group("Share Coordinates+", "Send or copy your coordinates with a key",
                "Share Coordinates", "Copy Coordinates");
        group("Time Info", "In-game time, day number, day progress and real time until night",
                "Time of Day", "World Day", "Day Progress", "Day/Night Timer");
        group("Weather Info", "Current weather, climate and forecast",
                "Weather", "Climate", "Weather Forecast");
        group("Moon Info", "Moon phase and days until full moon",
                "Moon Phase", "Full Moon In");
        group("World Alerts+", "Alerts for night, morning, weather and a new day",
                "World Alerts", "New Day Toast");
        group("Waypoints+", "Waypoints with beams and a waypoint at your bed",
                "Waypoints", "Bed Waypoint");
        group("Tooltips", "More info in item tooltips: durability, fuel, compost, totals, stack size",
                "Better Tooltips", "Fuel Info", "Compost Info", "Inventory Total", "Stack Size");
        group("Menu Buttons", "Buttons to rejoin the last server and to reconnect after a kick",
                "Last Server Button", "Reconnect Button");
        group("Media Keys", "Keys for music and PC volume (Windows)",
                "Play/Pause", "Next Track", "Previous Track", "Mute PC", "Volume Up", "Volume Down");
        group("Placement", "Ghost of the block you place and which way it will face",
                "Placement Preview", "Placement Facing");
        group("FPS+", "Frame rate, frame time and FPS graph",
                "FPS", "Frame Time", "FPS Graph");
        group("System Usage", "Game memory and CPU load",
                "Memory", "CPU Usage");
        group("Entity & Particle Count", "Loaded entities and live particles",
                "Entity Count", "Particle Count");
        group("Ping+", "Ping, ping graph and alert on ping spikes",
                "Ping", "Ping Graph", "Ping Alert");
        group("Server Health", "Server TPS and freeze warnings",
                "Server TPS", "Server Lag");

        byName = null;
    }
}
