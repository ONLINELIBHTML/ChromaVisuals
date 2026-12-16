package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.qol.QolPackModules;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Chat History+: длинная история чата. */
@Mixin(ChatComponent.class)
public abstract class ChatHistoryMixin {

    @ModifyConstant(method = {"addMessageToQueue", "addMessageToDisplayQueue"}, constant = @Constant(intValue = 100), require = 0)
    private int chromavisuals$historySize(int vanilla) {
        return QolPackModules.ChatHistoryModule.limit(vanilla);
    }
}
