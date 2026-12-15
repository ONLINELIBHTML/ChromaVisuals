package net.developer.chromavisuals.module.effects;

import net.developer.chromavisuals.client.render.ModParticles;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Трейлы: за движущимся игроком остаётся шлейф частиц (радужный, цвета акцента и другие). */
public class TrailsModule extends Module {

    private final ModeSetting type = register(new ModeSetting(
            "Trail Type", "What the trail is made of",
            new String[]{"Rainbow", "Accent Color", "End Rod", "Flame", "Soul Fire", "Enchant", "Cloud"}, 0));
    private final NumberSetting density = register(new NumberSetting(
            "Density", "Particles per tick", 1, 8, 1, 2, ""));
    private final NumberSetting height = register(new NumberSetting(
            "Height", "How high above the feet the trail starts", 0, 2, 0.1f, 0.15f, " bl."));
    private final BooleanSetting others = register(new BooleanSetting(
            "Other Players", "Also draw trails behind other players", false));

    private final Map<UUID, Vec3> lastPositions = new HashMap<>();
    private final Random random = new Random();
    private int ticks;

    public TrailsModule() {
        super("Trails", "A trail of particles behind moving players", Category.EFFECTS, false);
    }

    @Override
    protected void onDisable() {
        this.lastPositions.clear();
    }

    private ParticleOptions particle() {
        return switch (this.type.index()) {
            case 0 -> new DustParticleOptions(Mth.hsvToRgb((this.ticks * 3 % 360) / 360f, 0.85f, 1f), 1.0f);
            case 1 -> new DustParticleOptions(UiTheme.accent() & 0xFFFFFF, 1.0f);
            case 2 -> ParticleTypes.END_ROD;
            case 3 -> ParticleTypes.FLAME;
            case 4 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 5 -> ParticleTypes.ENCHANT;
            default -> ParticleTypes.CLOUD;
        };
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;

        if (level == null || mc.player == null) {
            return;
        }

        this.ticks++;
        int count = Math.max(1, Math.round(this.density.get()));
        double lift = this.height.get();

        for (Player player : level.players()) {
            if (player != mc.player && !this.others.get()) {
                continue;
            }

            Vec3 now = player.position();
            Vec3 last = this.lastPositions.put(player.getUUID(), now);

            // Шлейф только у движущихся: стоящий на месте игрок следов не оставляет
            if (last == null || last.distanceToSqr(now) < 0.0004 || player.isSpectator()) {
                continue;
            }

            for (int i = 0; i < count; i++) {
                double t = i / (double) count; // равномерно по пройденному отрезку
                double x = last.x + (now.x - last.x) * t + (this.random.nextDouble() - 0.5) * 0.25;
                double y = last.y + (now.y - last.y) * t + lift + (this.random.nextDouble() - 0.5) * 0.1;
                double z = last.z + (now.z - last.z) * t + (this.random.nextDouble() - 0.5) * 0.25;
                ModParticles.spawn(this.particle(), x, y, z, 0.0, 0.005, 0.0);
            }
        }

        if (this.ticks % 200 == 0 && this.lastPositions.size() > 64) {
            this.lastPositions.clear(); // забываем ушедших игроков
        }
    }
}
