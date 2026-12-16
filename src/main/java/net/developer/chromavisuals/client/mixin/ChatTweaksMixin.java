package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.overview.ChatTweaksModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatTweaksMixin {

    @Shadow
    @Final
    private List<GuiMessage> allMessages;

    @Shadow
    @Final
    private List<GuiMessage.Line> trimmedMessages;

    @Unique
    private String chromavisuals$lastText;

    @Unique
    private int chromavisuals$repeats;

    @Unique
    private GuiMessage chromavisuals$lastMessage;

    @ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Component chromavisuals$tweak(Component contents) {
        if (!ChatTweaksModule.active()) {
            this.chromavisuals$lastText = null;
            return contents;
        }
        String text = contents.getString();
        MutableComponent result = contents.copy();

        if (ChatTweaksModule.stacking()) {
            GuiMessage last = this.allMessages.isEmpty() ? null : this.allMessages.get(0);
            if (text.equals(this.chromavisuals$lastText) && last != null && last == this.chromavisuals$lastMessage) {
                this.chromavisuals$repeats++;
                this.allMessages.remove(0);
                this.trimmedMessages.removeIf(line -> line.parent() == last);
                result.append(Component.literal(" (x" + this.chromavisuals$repeats + ")").withStyle(ChatFormatting.GRAY));
            } else {
                this.chromavisuals$repeats = 1;
            }
            this.chromavisuals$lastText = text;
        }

        if (ChatTweaksModule.timestamps()) {
            result = Component.literal("[" + ChatTweaksModule.time() + "] ").withStyle(ChatFormatting.DARK_GRAY).append(result);
        }
        return result;
    }

    @ModifyVariable(method = "addMessageToQueue", at = @At("HEAD"), argsOnly = true)
    private GuiMessage chromavisuals$remember(GuiMessage message) {
        this.chromavisuals$lastMessage = message;
        return message;
    }
}
