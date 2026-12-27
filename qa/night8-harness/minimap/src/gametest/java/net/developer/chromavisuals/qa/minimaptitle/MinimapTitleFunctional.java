package net.developer.chromavisuals.qa.minimaptitle;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.module.world.MinimapModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** No manual onTick after disconnect: only the production client lifecycle runs. */
public final class MinimapTitleFunctional implements FabricClientGameTest {
    public static DynamicTexture watched;
    public static int closes;
    private static final boolean BASELINE="baseline".equals(System.getenv("CV_MINIMAP_TITLE_MODE"));
    private static final Identifier ID=Identifier.fromNamespaceAndPath("chromavisuals","minimap");
    private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Object read(Object o,String n){
        try {var f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static DynamicTexture tex(MinimapModule m){return (DynamicTexture)read(m,"texture");}
    private static MinimapModule module(){return ModuleManager.all().stream().filter(x->x instanceof MinimapModule).map(x->(MinimapModule)x).findFirst().orElseThrow();}
    private static void pixels(MinimapModule m){
        var expected=(int[])read(read(m,"pixels"),"colors");
        require(tex(m)!=null && tex(m).getPixels()!=null,"new backing image absent");
        var image=tex(m).getPixels();
        for(int y=0;y<128;y++)for(int x=0;x<128;x++)require(image.getPixel(x,y)==expected[y*128+x],"new image pixel mismatch");
    }
    @Override public void runTest(ClientGameTestContext ctx){
        ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(720,480);
        Object oldLevel;
        DynamicTexture oldTexture;
        try(TestSingleplayerContext first=ctx.worldBuilder().create()){
            first.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.player!=null && mc.level!=null && mc.screen==null,300);
            ctx.runOnClient(mc->module().setEnabled(true));
            // Wait for natural ModuleManager ticking and upload, not a forced callback.
            ctx.waitFor(mc->tex(module())!=null && read(module(),"world")==mc.level,300);
            oldLevel=ctx.computeOnClient(mc->mc.level);
            oldTexture=ctx.computeOnClient(mc->tex(module()));
            ctx.runOnClient(mc->{pixels(module());watched=oldTexture;closes=0;});
        }
        ctx.waitFor(mc->mc.player==null && mc.level==null,300);
        ctx.waitTicks(14);
        if(BASELINE){
            require(ctx.computeOnClient(mc->read(module(),"world")==oldLevel && tex(module())==oldTexture && read(module(),"uploadedImage")!=null),"baseline retention not reproduced");
            System.out.println("CV_MINIMAP_TITLE_BASELINE oldLevelRetained=true oldTextureRetained=true closes="+closes);
        }else{
            require(ctx.computeOnClient(mc->read(module(),"world")==null && tex(module())==null && read(module(),"uploadedImage")==null && closes==1 && module().isEnabled()),"title retained old world or native texture not closed");
            ctx.waitTicks(10);
            require(ctx.computeOnClient(mc->tex(module())==null && closes==1),"title repeatedly disposed/recreated map");
            System.out.println("CV_MINIMAP_TITLE_FIXED oldLevelRetained=false oldTextureRetained=false closeCount=1 idleReopens=0");
        }
        try(TestSingleplayerContext next=ctx.worldBuilder().create()){
            next.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.level!=oldLevel && tex(module())!=null&&read(module(),"world")==mc.level,300);
            require(ctx.computeOnClient(mc->mc.getTextureManager().getTexture(ID)==tex(module())),"new map texture registry mismatch");
            if(!BASELINE)require(ctx.computeOnClient(mc->tex(module())!=oldTexture),"reconnect reused retired map texture");
            ctx.runOnClient(mc->pixels(module()));
            System.out.println("CV_MINIMAP_REJOIN_PASS mode="+(BASELINE?"baseline":"candidate")+" pixels=16384");
        }
        ctx.waitFor(mc->mc.player==null&&mc.level==null,300);
        if(!BASELINE){
            ctx.waitFor(mc->read(module(),"world")==null && tex(module())==null,100);
        }
        watched=null;
        System.out.println("CV_MINIMAP_TITLE_PASS mode="+(BASELINE?"baseline":"candidate"));
    }
}
