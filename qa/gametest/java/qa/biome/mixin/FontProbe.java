package qa.biome.mixin;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.biome.BiomeProof;
@Mixin(value=ModFont.class,remap=false) abstract class FontProbe{
 @Inject(method="drawBold",at=@At("HEAD")) private static void draw(GuiGraphicsExtractor g,Font font,String s,int x,int y,int color,boolean shadow,CallbackInfo ci){if(BiomeProof.inside())BiomeProof.titleDraw(s);}
}