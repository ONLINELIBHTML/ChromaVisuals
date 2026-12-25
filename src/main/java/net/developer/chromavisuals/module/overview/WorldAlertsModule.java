package net.developer.chromavisuals.module.overview;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.client.mixin.LevelWeatherAccessor;
import net.developer.chromavisuals.module.hud.NotificationsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Уведомления о мире: скоро ночь, рассвет, начался дождь или гроза. */
public class WorldAlertsModule extends Module {

    private final BooleanSetting night = register(new BooleanSetting("Night Soon", "One minute before mobs start spawning", true));
    private final BooleanSetting morning = register(new BooleanSetting("Morning", "When the sun rises", false));
    private final BooleanSetting rain = register(new BooleanSetting("Rain", "When rain starts or stops", true));
    private final BooleanSetting thunder = register(new BooleanSetting("Thunderstorm", "When a thunderstorm starts (mobs can spawn in the day)", true));

    private long lastTime = -1;
    private boolean wasRaining;
    private boolean wasThunder;
    private Object world;

    public WorldAlertsModule() {
        super("World Alerts", "Alerts for night, morning, rain, storms", Category.OVERVIEW, false);
    }

    @Override protected void onDisable() {
        world = null;
        lastTime = -1;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level.dimension() != Level.OVERWORLD) {
            return;
        }
        long t = level.getDefaultClockTime() % 24000L;
        // Настоящая погода, а не та, что выставлена в Weather Changer
        LevelWeatherAccessor weather = (LevelWeatherAccessor) level;
        boolean raining = weather.chromavisuals$rainLevel() > 0.2f;
        boolean storm = raining && weather.chromavisuals$thunderLevel() > 0.9f;
        if (level != this.world) {
            this.world = level;
            this.lastTime = t;
            this.wasRaining = raining;
            this.wasThunder = storm;
            return;
        }
        if (this.night.get() && crossed(this.lastTime, t, 11800)) {
            NotificationsModule.push("Night is coming", "Mobs will spawn in about a minute", 0xFF7C6CFF, new ItemStack(Items.ZOMBIE_HEAD));
        }
        if (this.morning.get() && crossed(this.lastTime, t, 23000)) {
            NotificationsModule.push("Good morning", "The sun is rising", 0xFFF2D14A, new ItemStack(Items.SUNFLOWER));
        }
        if (this.rain.get() && raining != this.wasRaining) {
            NotificationsModule.push(raining ? "Rain started" : "Rain stopped", raining ? "Take an umbrella" : "The sky is clear again",
                    0xFF4FA3FF, new ItemStack(Items.WATER_BUCKET));
        }
        if (this.thunder.get() && storm && !this.wasThunder) {
            NotificationsModule.push("Thunderstorm", "Mobs can spawn even in the day", 0xFFE5484D, new ItemStack(Items.LIGHTNING_ROD));
        }
        this.lastTime = t;
        this.wasRaining = raining;
        this.wasThunder = storm;
    }

    private static boolean crossed(long from, long to, long mark) {
        return from < mark && to >= mark && to - from < 1000;
    }
}
