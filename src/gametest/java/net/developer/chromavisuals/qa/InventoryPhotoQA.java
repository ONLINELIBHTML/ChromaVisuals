package net.developer.chromavisuals.qa;

import net.developer.chromavisuals.client.mixin.ContainerScreenAccessor;
import net.developer.chromavisuals.module.visuals.InventoryThemeModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import static org.lwjgl.glfw.GLFW.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;

public class InventoryPhotoQA implements FabricClientGameTest {
    static InventoryThemeModule mod;
    static void require(boolean ok, String why){if(!ok)throw new AssertionError(why);}
    static Object field(String name){try{var f=InventoryThemeModule.class.getDeclaredField(name);f.setAccessible(true);return f.get(mod);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}}
    static void set(String name,String value){mod.settings().stream().filter(x->x.name().equals(name)).findFirst().orElseThrow().deserialize(value);}
    static void frame(ClientGameTestContext ctx,String label){
        var done=new CompletableFuture<Void>();
        ctx.runOnClient(c->{
            var acc=(ContainerScreenAccessor)c.screen;
            int lx=acc.chromavisuals$leftPos(),ty=acc.chromavisuals$topPos(),w=acc.chromavisuals$imageWidth(),h=acc.chromavisuals$imageHeight();
            int gw=c.screen.width,gh=c.screen.height;
            Screenshot.takeScreenshot(c.getMainRenderTarget(),im->{
                try(im){
                    Path dir=FabricLoader.getInstance().getGameDir().resolve("cv-inventory-qa");
                    Files.createDirectories(dir);
                    im.writeToFile(dir.resolve(label+".png"));
                    Files.writeString(dir.resolve(label+".txt"),lx+" "+ty+" "+w+" "+h+" "+gw+" "+gh+" "+im.getWidth()+" "+im.getHeight()+"\n");
                    System.out.println("INVENTORY_FRAME "+label+" pos="+lx+","+ty+" win="+w+"x"+h+" fb="+im.getWidth()+"x"+im.getHeight());
                    done.complete(null);
                }catch(Exception e){done.completeExceptionally(e);}
            });
        });
        ctx.waitFor(c->done.isDone(),160);done.join();
    }
    public void runTest(ClientGameTestContext ctx){
        ctx.waitForScreen(TitleScreen.class);
        require("1.0.0-beta.17-friends.10".equals(net.developer.chromavisuals.BuildInfo.VERSION),"unexpected mod version");
        Path dir=InventoryThemeModule.folder();
        final String good="qa-2tone.png", bad="qa-malformed.png";
        try{
            BufferedImage im=new BufferedImage(1600,400,BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<400;y++) for(int x=0;x<1600;x++) im.setRGB(x,y,x<800?0xe03257:0x1bceb1);
            require(ImageIO.write(im,"png",dir.resolve(good).toFile()),"PNG writer missing");
            im.flush();Files.writeString(dir.resolve(bad),"not an image");
        }catch(Exception e){throw new AssertionError(e);}
        ctx.getInput().resizeWindow(854,480);
        try(TestSingleplayerContext world=ctx.worldBuilder().create()){
            var server=world.getServer();
            server.runCommand("gamemode survival @p");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(c->c.player!=null && c.screen==null && !c.player.getAbilities().instabuild,240);
            ctx.getInput().pressKey(GLFW_KEY_E);
            ctx.waitForScreen(InventoryScreen.class);
            ctx.waitTicks(16);
            ctx.runOnClient(c->{mod=InventoryThemeModule.INSTANCE;mod.setEnabled(false);});
            frame(ctx,"off");
            ctx.runOnClient(c->{set("Background Image","true");set("Image File",good);set("Focus X","0");set("Image Zoom","2");
                set("Window Opacity","0");set("Color Strength","0");mod.setEnabled(true);});
            ctx.waitFor(c->field("texture")!=null,260);
            ctx.waitTicks(8);frame(ctx,"photo-left");
            ctx.runOnClient(c->{require((int)field("imgW")==512&&(int)field("imgH")==128,"decode limit / aspect");
                set("Focus X","100");});
            ctx.waitTicks(8);frame(ctx,"photo-right");
            ctx.runOnClient(c->set("Window Opacity","50"));
            ctx.waitTicks(8);frame(ctx,"half-opacity");
            ctx.runOnClient(c->set("Image File",bad));
            ctx.waitFor(c->field("texture")==null&&mod.error()!=null,260);
            ctx.waitTicks(8);frame(ctx,"bad-fallback");
            ctx.runOnClient(c->{require(mod.error().contains("PNG or JPEG"),"unexpected read error "+mod.error());set("Image File",good);set("Window Opacity","0");});
            ctx.waitFor(c->field("texture")!=null&&mod.error()==null,260);
            ctx.getInput().resizeWindow(1280,720);
            ctx.waitTicks(10);frame(ctx,"photo-wide");
            ctx.runOnClient(c->mod.setEnabled(false));
            ctx.waitFor(c->field("texture")==null,120);
            ctx.waitTicks(10);frame(ctx,"disabled-wide");
            ctx.getInput().pressKey(GLFW_KEY_ESCAPE);ctx.waitFor(c->c.screen==null,120);
            System.out.println("INVENTORY_PHOTO_FUNCTIONAL_PASS");
        }
        ctx.waitFor(c->c.player==null&&c.level==null,160);
        System.out.println("INVENTORY_PHOTO_DISCONNECT_PASS");
    }
}
