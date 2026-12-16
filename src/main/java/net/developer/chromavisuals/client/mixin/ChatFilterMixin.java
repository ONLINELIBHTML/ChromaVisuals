package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.ChatFilterModule;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChatComponent.class, priority = 800)
public abstract class ChatFilterMixin {

    @Inject(method = "addMessage", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$filter(Component contents, MessageSignature signature, GuiMessageSource source, GuiMessageTag tag, CallbackInfo ci) {
        if (source != GuiMessageSource.SYSTEM_CLIENT && ChatFilterModule.hide(contents.getString(), source == GuiMessageSource.PLAYER)) {
            ci.cancel();
        }
    }
}
