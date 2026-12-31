package qa.font.mixin;
import qa.font.FontProof;import net.developer.chromavisuals.client.gui.components.UiTheme;import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;import org.spongepowered.asm.mixin.injection.*;import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(value=UiTheme.class,remap=false) abstract class FillProbe{
 @Inject(method="fill",at=@At("HEAD")) private static void fill(GuiGraphicsExtractor g,int x,int y,int ex,int ey,int color,CallbackInfo c){FontProof.rectangle(x,y,ex,ey,color);}
}
