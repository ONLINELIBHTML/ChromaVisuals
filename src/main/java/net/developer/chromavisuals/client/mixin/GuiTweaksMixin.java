package net.developer.chromavisuals.client.mixin;

import net.developer.chromavisuals.module.hud.ScoreboardTweaksModule;
import net.developer.chromavisuals.module.visuals.OverlayTweaksModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiTweaksMixin {

    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$scoreboardHead(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        if (ScoreboardTweaksModule.hidden()) {
            ci.cancel();
            return;
        }
        float s = ScoreboardTweaksModule.scale();
        var window = Minecraft.getInstance().getWindow();
        float w = window.getGuiScaledWidth();
        float h = window.getGuiScaledHeight() / 2f;
        graphics.pose().pushMatrix();
        // Масштаб от правого края по центру высоты - туда, где таблица и стоит
        graphics.pose().translate(w, h);
        graphics.pose().scale(s, s);
        graphics.pose().translate(-w, -h);
    }

    @Inject(method = "displayScoreboardSidebar", at = @At("TAIL"))
    private void chromavisuals$scoreboardTail(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        graphics.pose().popMatrix();
    }

    @Inject(method = "extractTextureOverlay", at = @At("HEAD"), cancellable = true)
    private void chromavisuals$overlay(GuiGraphicsExtractor graphics, Identifier texture, float alpha, CallbackInfo ci) {
        String path = texture.getPath();
        if ((path.contains("pumpkinblur") && OverlayTweaksModule.hidePumpkin())
                || (path.contains("powder_snow_outline") && OverlayTweaksModule.hidePowderSnow())) {
            ci.cancel();
        }
    }
}
