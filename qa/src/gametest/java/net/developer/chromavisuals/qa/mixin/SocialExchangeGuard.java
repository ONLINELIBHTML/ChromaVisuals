package net.developer.chromavisuals.qa.mixin;
import com.google.gson.JsonObject;
import net.developer.chromavisuals.client.gui.ShortcutProbe;
import net.developer.chromavisuals.friends.SocialHttp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=SocialHttp.class,remap=false)
public abstract class SocialExchangeGuard {
    @Inject(method="exchange",at=@At("HEAD"),require=1)
    private static void gate(String origin,String token,String path,JsonObject body,CallbackInfoReturnable<JsonObject> cir) {
        ShortcutProbe.CALLS.incrementAndGet();
        throw new ShortcutProbe.Stop();
    }
}
