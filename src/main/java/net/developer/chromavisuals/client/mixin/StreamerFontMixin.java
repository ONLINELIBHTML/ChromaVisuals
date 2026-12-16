package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.StreamerText;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Streamer Mode: весь текст на экране проходит через фильтр ника, координат и команд. */
@Mixin(Font.class)
public abstract class StreamerFontMixin {

    @ModifyVariable(method = "prepareText(Ljava/lang/String;FFIZI)Lnet/minecraft/client/gui/Font$PreparedText;",
            at = @At("HEAD"), argsOnly = true, require = 0)
    private String chromavisuals$string(String text) {
        return StreamerText.filter(text);
    }

    @ModifyVariable(method = "prepareText(Lnet/minecraft/util/FormattedCharSequence;FFIZZI)Lnet/minecraft/client/gui/Font$PreparedText;",
            at = @At("HEAD"), argsOnly = true, require = 0)
    private FormattedCharSequence chromavisuals$sequence(FormattedCharSequence text) {
        return StreamerText.filter(text);
    }

    @ModifyVariable(method = "width(Ljava/lang/String;)I", at = @At("HEAD"), argsOnly = true, require = 0)
    private String chromavisuals$width(String text) {
        return StreamerText.filter(text);
    }

    @ModifyVariable(method = "width(Lnet/minecraft/util/FormattedCharSequence;)I", at = @At("HEAD"), argsOnly = true, require = 0)
    private FormattedCharSequence chromavisuals$widthSeq(FormattedCharSequence text) {
        return StreamerText.filter(text);
    }
}
