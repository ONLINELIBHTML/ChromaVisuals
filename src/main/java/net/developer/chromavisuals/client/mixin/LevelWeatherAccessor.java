package net.developer.chromavisuals.client.mixin;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// Weather Changer подменяет геттеры погоды, поэтому настоящие значения читаем из полей
@Mixin(Level.class)
public interface LevelWeatherAccessor {

    @Accessor("rainLevel")
    float chromavisuals$rainLevel();

    @Accessor("thunderLevel")
    float chromavisuals$thunderLevel();
}
