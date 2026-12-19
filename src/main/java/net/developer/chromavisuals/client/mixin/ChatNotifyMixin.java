package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.ChatNotifyModule;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = ChatComponent.class, priority = 900)
public abstract class ChatNotifyMixin {

    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component chromavisuals$mention(Component contents) {
        return ChatNotifyModule.process(contents);
    }
}
