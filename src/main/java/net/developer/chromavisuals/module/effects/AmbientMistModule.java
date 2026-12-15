package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

import java.util.Random;

/** Туман: вокруг игрока медленно плывут частицы дымки, облаков, пепла или спор. */
public class AmbientMistModule extends Module {

    private final ModeSetting type = register(new ModeSetting(
            "Mist Type", "Look of the floating haze", new String[]{"Mist", "Cloud", "Ash", "Spores"}, 0));
    private final NumberSetting radius = register(new NumberSetting(
            "Radius", "How far from you the mist appears", 3, 16, 1, 9, " bl."));
    private final NumberSetting density = register(new NumberSetting(
            "Density", "How many particles appear per tick", 1, 12, 1, 3, ""));
    private final NumberSetting spread = register(new NumberSetting(
            "Height", "How high above the ground the mist floats", 1, 6, 0.5f, 3, " bl."));
    private final ColorSetting color = register(new ColorSetting(
            "Mist Color", "Color of the Mist type", 200, 212, 232, 255));

    private final Random random = new Random();

    public AmbientMistModule() {
        super("Ambient Mist", "Floating mist, clouds, ash or spores drifting around you", Category.EFFECTS, false);
    }

    private ParticleOptions particle() {
        return switch (this.type.index()) {
            case 0 -> new DustParticleOptions(this.color.rgbHex(), 3.0f);
            case 1 -> ParticleTypes.CLOUD;
            case 2 -> ParticleTypes.ASH;
            default -> ParticleTypes.WARPED_SPORE;
        };
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;

        if (level == null || player == null) {
            return;
        }

        int count = Math.max(1, Math.round(this.density.get()));
        double reach = this.radius.get();
        double top = this.spread.get();

        for (int i = 0; i < count; i++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0;
            double dist = Math.sqrt(this.random.nextDouble()) * reach;
            double x = player.getX() + Math.cos(angle) * dist;
            double z = player.getZ() + Math.sin(angle) * dist;
            double y = player.getY() - 0.5 + this.random.nextDouble() * top;

            ModParticles.spawn(this.particle(), x, y, z,
                    (this.random.nextDouble() - 0.5) * 0.01, (this.random.nextDouble() - 0.5) * 0.004,
                    (this.random.nextDouble() - 0.5) * 0.01);
        }
    }
}
