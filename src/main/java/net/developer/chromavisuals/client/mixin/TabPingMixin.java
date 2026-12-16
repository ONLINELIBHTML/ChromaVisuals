package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.module.qol.QolPack2Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tab Ping Numbers: пинг цифрами вместо делений. */
@Mixin(PlayerTabOverlay.class)
public abstract class TabPingMixin {

    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true, require = 0)
    private void chromavisuals$pingNumber(GuiGraphicsExtractor g, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
        if (!QolPack2Modules.TabPingModule.active()) {
            return;
        }
        ci.cancel();
        int ping = info.getLatency();
        String text = Integer.toString(ping);
        Minecraft mc = Minecraft.getInstance();
        int tw = ModFont.width(mc.font, text);
        g.pose().pushMatrix();
        g.pose().translate(x + width - 1 - tw * 0.75f, y + 1);
        g.pose().scale(0.75f, 0.75f);
        ModFont.draw(g, mc.font, text, 0, 0, QolPack2Modules.TabPingModule.color(ping), true);
        g.pose().popMatrix();
    }
}
