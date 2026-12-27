package net.developer.chromavisuals.module.world;

import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import java.lang.reflect.*;
import java.util.HashSet;

/** Actual local Minecraft client and actual NativeImage + DynamicTexture.upload. No network I/O. */
public final class MinimapFunctional implements FabricClientGameTest {
    public static DynamicTexture target;
    public static int uploads;
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("chromavisuals", "minimap");
    private static final int N = 128;
    private static void check(boolean ok,String message) { if (!ok) throw new AssertionError(message); }
    private static Object field(Object o,String name) {
        try {
            var f=o.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(o);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static DynamicTexture texture(MinimapModule m) { return (DynamicTexture)field(m,"texture"); }
    private static Object pixels(MinimapModule m) { return field(m,"pixels"); }
    private static int[] colors(MinimapModule m) { return (int[])field(pixels(m),"colors"); }
    private static void upload(MinimapModule m,Minecraft mc) {
        try {
            var method=MinimapModule.class.getDeclaredMethod("upload",Minecraft.class);
            method.setAccessible(true); method.invoke(m,mc);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static void changedPixel(MinimapModule m,int x,int y,int rgb) {
        try {
            var method=pixels(m).getClass().getDeclaredMethod("set",int.class,int.class,int.class);
            method.setAccessible(true); method.invoke(pixels(m),x,y,rgb);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }
    private static void verifyPixels(MinimapModule m) {
        NativeImage image=texture(m).getPixels();
        check(image != null && image.getWidth()==N && image.getHeight()==N,"native minimap surface dimension");
        var seen=new HashSet<Integer>();
        int[] expected=colors(m);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int actual=image.getPixel(x,y);
            check(actual==expected[y*N+x],"pixel mismatch at "+x+","+y);
            if(seen.size()<64)seen.add(actual);
        }
        check(seen.stream().anyMatch(c -> c != 0 && c != 0xFF1A1B22),"terrain absent");
    }
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(720,480);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.level!=null && mc.player!=null && mc.screen==null,300);
            ctx.runOnClient(mc->{
                var m=ModuleManager.all().stream().filter(x->x instanceof MinimapModule).map(x->(MinimapModule)x).findFirst().orElseThrow();
                m.setEnabled(true);
                m.onTick();
                verifyPixels(m);
                target=texture(m);
                uploads=0;
                for (int i=0;i<20;i++) upload(m,mc);
                check(uploads==0,"clean flush still causes GPU upload "+uploads);
                // One legitimate map scan result is replaced temporarily by another
                // deterministic color; then actual onTick scanning restores terrain.
                int x=48,y=51,old=colors(m)[y*N+x];
                int next=old ^ 0x00FFFFFF;
                changedPixel(m,x,y,next);
                upload(m,mc);
                check(uploads==1 && texture(m)==target,"dirty flush count");
                verifyPixels(m);
                check(texture(m).getPixels().getPixel(x,y)==next,"dirty pixel didn't reach actual NativeImage");
                for(int i=0;i<8;i++)m.onTick(); // actual scan rotates through all rows
                verifyPixels(m);
                check(texture(m).getPixels().getPixel(x,y)==old,"terrain refresh didn't restore legitimate pixel");
                var before=texture(m);
                m.setEnabled(false);
                check(texture(m)==null,"disabled texture remained attached");
                m.setEnabled(true); m.onTick();
                check(texture(m)!=before,"new native surface after re-enable");
                verifyPixels(m);
                // Simulate registry retirement during a reload (game owns the old texture).
                before=texture(m);
                mc.getTextureManager().release(TEXTURE);
                m.onTick();
                check(texture(m)!=before && mc.getTextureManager().getTexture(TEXTURE)==texture(m),"failed to recover retired texture");
                verifyPixels(m);
                m.setEnabled(false);
                target=null;
                System.out.println("CV_MINIMAP_PASS cleanFlushes=20 cleanUploads=0 dirtyUploads=1 pixels=16384 scanRefresh=ok disableRecreate=ok registryRetired=ok");
            });
        }
    }
}
