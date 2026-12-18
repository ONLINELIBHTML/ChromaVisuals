package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.gui.EmojiPicker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Панель эмодзи в чате (Chat Emojis). */
@Mixin(ChatScreen.class)
public abstract class ChatEmojiPickerMixin {

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void chromavisuals$drawEmoji(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        g.nextStratum();
        EmojiPicker.render((ChatScreen) (Object) this, g, mouseX, mouseY);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$clickEmoji(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == 0 && EmojiPicker.click((ChatScreen) (Object) this, event.x(), event.y())) {
            cir.setReturnValue(true);
        }
    }
}
