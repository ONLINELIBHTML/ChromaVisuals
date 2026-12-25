package net.developer.chromavisuals.qa;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import net.developer.chromavisuals.BuildInfo;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.module.hud.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Functional observations in the actual development client; only a disposable integrated world.
 * No simulated assertions of native media, no public server, no credentials, no custom test audio.
 */
public final class HudFunctionalQa implements FabricClientGameTest {
    private int failures;
    private int cases;
    @FunctionalInterface private interface Checked {void run() throws Exception;}

    @Override public void runTest(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.waitTicks(5);
        require("1.0.0-beta.16-rc.3".equals(BuildInfo.VERSION),"unexpected production version "+BuildInfo.VERSION);
        try (TestSingleplayerContext world=context.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            context.waitFor(mc->mc.player!=null&&mc.level!=null&&mc.screen==null,300);
            world.getServer().runCommand("gamemode creative @a");
            // Load the isolated arena chunk before placing blocks; only a disposable test world.
            world.getServer().runCommand("tp @a 0 100 0 0 0");
            context.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getX())<1&&Math.abs(mc.player.getY()-100)<4,200);
            context.waitTicks(10);
            world.getServer().runCommand("fill -4 99 -4 4 99 5 minecraft:stone");
            world.getServer().runCommand("fill -4 100 -4 4 104 5 minecraft:air");
            world.getServer().runCommand("tp @a 0 100 0 0 0");
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();
                player.setHealth(12f);
                player.getFoodData().setFoodLevel(7);
                player.getFoodData().setSaturation(2.5f);
                ItemStack helmet=new ItemStack(Items.IRON_HELMET);
                helmet.setDamageValue(helmet.getMaxDamage()/2);
                player.setItemSlot(EquipmentSlot.HEAD,helmet);
                player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,600,0,false,true,true));
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,600,0,false,true,true));
            });
            world.getServer().runCommand("experience set @a 7 levels");
            world.getServer().runCommand("experience set @a 3 points");
            context.waitFor(mc->mc.player!=null&&Math.abs(mc.player.getHealth()-12)<.1f
                    &&mc.player.getFoodData().getFoodLevel()==7&&mc.player.getArmorValue()==2
                    &&mc.player.getItemBySlot(EquipmentSlot.HEAD).getDamageValue()>0&&mc.player.hasEffect(MobEffects.WATER_BREATHING)
                    &&mc.player.experienceLevel==7,200);
            context.runOnClient(mc->{ModConfig.hudEnabled=true;mc.options.hideGui=false;});
            screenshot(context,"hud-before");

            check("HEALTH_ARMOR_HUNGER_SAT_XP",()->bars(context));
            check("ARMOR_DURABILITY",()->durability(context));
            check("POTION_REFRESH_CLEAR",()->potions(context,world));
            check("DYNAMIC_ISLAND_NOTICE",()->notice(context));
            check("HUD_NOTICE_LANES",()->noticeLanes(context));
            check("TARGET_HUD_PICK_DAMAGE_HOLD",()->target(context,world));
            check("SCALED_POTION_TARGET_BOUNDS",()->scaledBounds(context,world));
            check("BAR_EDGE_BOUNDS",()->barEdge(context));
            System.out.println("CV_HUD_NOT_RUN native Windows audio/GSMTC/Discord/FFmpeg, physical GPU, other HUD event permutations");
            context.runOnClient(mc->{
                for(Class<? extends Module> t:List.of(HealthHudModule.class,ArmorHudModule.class,HungerHudModule.class,
                    SaturationHudModule.class,XpHudModule.class,PotionRingsModule.class,DynamicIslandModule.class,
                    NotificationsModule.class,TargetHudModule.class)) module(t).setEnabled(false);
            });
        }
        context.waitFor(mc->mc.player==null&&mc.level==null,200);
        System.out.println("CV_HUD_DISCONNECT_PASS");
        System.out.println("CV_HUD_TOTAL cases="+cases+" failures="+failures);
        require(failures==0,failures+" functional HUD case(s) failed");
    }

    private void check(String name,Checked action){
        cases++;
        System.out.println("CV_HUD_CASE_BEGIN "+name);
        try {action.run();System.out.println("CV_HUD_CASE_PASS "+name);}
        catch(Exception|AssertionError failure){
            failures++;
            System.out.println("CV_HUD_CASE_FAIL "+name+" | "+failure);
            failure.printStackTrace(System.err);
        } finally {System.out.println("CV_HUD_CASE_END "+name);}
    }

    private static <T extends Module> T module(Class<T> type){
        return ModuleManager.all().stream().filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private static Setting setting(Module m,String name){
        return m.settings().stream().filter(x->x.name().equals(name)).findFirst()
                .orElseThrow(()->new AssertionError("missing "+m.name()+" setting "+name));
    }
    private static void bool(Module m,String name,boolean v){((BooleanSetting)setting(m,name)).set(v);}
    private static void number(Module m,String name,float v){((NumberSetting)setting(m,name)).set(v);}
    private static void mode(Module m,String name,int v){((ModeSetting)setting(m,name)).setIndex(v);}
    private static Object field(Class<?> owner,Object obj,String name){
        try {Field f=owner.getDeclaredField(name);f.setAccessible(true);return f.get(obj);}
        catch(ReflectiveOperationException ex){throw new AssertionError("cannot inspect "+owner.getSimpleName()+"."+name,ex);}
    }
    private static Object call(Class<?> owner,Object obj,String name,Class<?> param,Object value){
        try {Method m=owner.getDeclaredMethod(name,param);m.setAccessible(true);return m.invoke(obj,value);}
        catch(ReflectiveOperationException ex){throw new AssertionError("cannot invoke "+name,ex);}
    }
    private static Object recordValue(Object obj,String name){
        try {Method m=obj.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(obj);}
        catch(ReflectiveOperationException ex){throw new AssertionError("timer value "+name,ex);}
    }
    private static float fraction(BarHudModule module,Minecraft mc){return ((Number)call(BarHudModule.class,module,"fraction",Minecraft.class,mc)).floatValue();}
    private static String label(BarHudModule module,Minecraft mc){return (String)call(BarHudModule.class,module,"label",Minecraft.class,mc);}
    private static void near(float actual,float expected,float tolerance,String msg){
        require(Float.isFinite(actual)&&Math.abs(actual-expected)<=tolerance,msg+" actual="+actual+" expected="+expected);
    }
    private static void require(boolean pass,String msg){if(!pass)throw new AssertionError(msg);}

    private static void setupBar(BarHudModule bar,int x,int y,int rgb){
        bar.setHudScale(1f);bar.setHudPosition(x,y);number(bar,"Width",80);
        ((ColorSetting)setting(bar,"Color")).setRgb(rgb);
        bar.setEnabled(true);
    }
    private static void checkBar(BarHudModule bar,Minecraft mc,float expected,String expectedLabel){
        near(fraction(bar,mc),expected,.012f,bar.name()+" fraction");
        require(expectedLabel.equals(label(bar,mc)),bar.name()+" label="+label(bar,mc));
        // Only the actual renderHud updates shown. This verifies the production rendering path ran.
        near(((Number)field(BarHudModule.class,bar,"shown")).floatValue(),expected,.045f,bar.name()+" rendered smoothed value");
        bounds(bar,mc);
        System.out.println("CV_HUD_VALUE "+bar.name()+" fraction="+fraction(bar,mc)+" label="+label(bar,mc));
    }
    private record Box(int x,int y,int w,int h,int screenW,int screenH){}
    private static Box box(HudDraggable d,Minecraft mc){
        return new Box(d.hudDrawX(),d.hudDrawY(),(int)Math.ceil(d.hudWidth()*d.hudScale()),(int)Math.ceil(d.hudHeight()*d.hudScale()),
                mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());
    }
    private static void bounds(HudDraggable d,Minecraft mc){
        Box b=box(d,mc);
        require(b.x>=0&&b.y>=0&&b.w>0&&b.h>0&&b.x+b.w<=b.screenW&&b.y+b.h<=b.screenH,
                d.hudLabel()+" offscreen "+b);
    }
    private static Path screenshot(ClientGameTestContext context,String name){
        Path p=context.takeScreenshot(name);
        try {require(Files.isRegularFile(p)&&Files.size(p)>0,"empty screenshot "+name);}
        catch(java.io.IOException e){throw new AssertionError(e);}
        System.out.println("CV_HUD_SCREENSHOT "+name+"="+p.toAbsolutePath());
        return p;
    }
    // A known, deliberately chosen custom ink color in each panel: verify the actual raster,
    // not just the private render-time number. Tolerance accounts for GUI blend/color conversion.
    private static int ink(Path shot,Box box,int rgb)throws Exception{
        BufferedImage im=ImageIO.read(shot.toFile());
        require(im!=null,"image decode failed "+shot);
        int x0=Math.max(0,(int)Math.floor(box.x*im.getWidth()/(double)box.screenW));
        int y0=Math.max(0,(int)Math.floor(box.y*im.getHeight()/(double)box.screenH));
        int x1=Math.min(im.getWidth(),(int)Math.ceil((box.x+box.w)*im.getWidth()/(double)box.screenW));
        int y1=Math.min(im.getHeight(),(int)Math.ceil((box.y+box.h)*im.getHeight()/(double)box.screenH));
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255,n=0;
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){
            int c=im.getRGB(x,y);
            if(Math.abs((c>>16&255)-r)<=30&&Math.abs((c>>8&255)-g)<=30&&Math.abs((c&255)-b)<=30)n++;
        }
        return n;
    }
    private void bars(ClientGameTestContext c)throws Exception{
        HealthHudModule health=module(HealthHudModule.class);
        ArmorHudModule armor=module(ArmorHudModule.class);
        HungerHudModule hunger=module(HungerHudModule.class);
        SaturationHudModule saturation=module(SaturationHudModule.class);
        XpHudModule xp=module(XpHudModule.class);
        c.runOnClient(mc->{
            bool(health,"Hearts",false);bool(armor,"Durability",false);
            setupBar(health,12,38,0xD92EE7);
            setupBar(armor,12,60,0x13E8DC);
            setupBar(hunger,12,82,0xEC9E19);
            setupBar(saturation,12,104,0xF54032);
            setupBar(xp,12,126,0x69E619);
        });
        c.waitTicks(25);
        Path img=screenshot(c,"hud-values");
        c.runOnClient(mc->{
            checkBar(health,mc,12f/20,"12/20");
            checkBar(armor,mc,2f/20,"2/20");
            checkBar(hunger,mc,7f/20,"7/20");
            checkBar(saturation,mc,2.5f/7,"2.5");
            require(mc.player.experienceProgress>0,"fixture XP progress zero");
            checkBar(xp,mc,mc.player.experienceProgress,"Lv. 7");
        });
        for(BarHudModule b:List.of(health,armor,hunger,saturation,xp)){
            Box bnd=c.computeOnClient(mc->box(b,mc));
            int rgb=((ColorSetting)setting(b,"Color")).rgbHex();
            int n=ink(img,bnd,rgb);
            require(n>=8,b.name()+" no expected-color GUI raster pixels "+n+" at "+bnd);
            System.out.println("CV_HUD_RASTER "+b.name()+" matching_pixels="+n+" "+bnd);
        }
    }
    private void durability(ClientGameTestContext c)throws Exception{
        ArmorHudModule armor=module(ArmorHudModule.class);
        c.runOnClient(mc->bool(armor,"Durability",true));
        c.waitTicks(25);
        Path img=screenshot(c,"hud-durability");
        c.runOnClient(mc->{
            ItemStack helmet=mc.player.getItemBySlot(EquipmentSlot.HEAD);
            float expected=1f-helmet.getDamageValue()/(float)helmet.getMaxDamage();
            near(expected,.5f,.02f,"half-worn fixture helmet");
            checkBar(armor,mc,expected,Math.round(expected*100)+"%");
        });
        require(ink(img,c.computeOnClient(mc->box(armor,mc)),0x13E8DC)>=8,"durability bar raster missing");
        c.runOnClient(mc->bool(armor,"Durability",false));
    }
    private static Map<?,?> timers(PotionRingsModule p){return (Map<?,?>)field(PotionRingsModule.class,p,"timers");}
    private void potions(ClientGameTestContext c,TestSingleplayerContext world){
        PotionRingsModule p=module(PotionRingsModule.class);
        c.runOnClient(mc->{p.setHudPosition(180,55);p.setHudScale(1f);mode(p,"Layout",1);number(p,"Scale",1f);p.setEnabled(true);});
        c.waitTicks(5);
        screenshot(c,"hud-potions");
        int initial=c.computeOnClient(mc->{
            Object timer=timers(p).get(MobEffects.WATER_BREATHING);
            require(timer!=null&&timers(p).containsKey(MobEffects.SLOW_FALLING),"real potion timers missing");
            require(p.hidesVanilla(),"vanilla icon replacement not active");
            bounds(p,mc);
            int max=((Number)recordValue(timer,"max")).intValue();
            int last=((Number)recordValue(timer,"last")).intValue();
            require(max>=last&&last>0,"potion remaining invalid");
            return max;
        });
        c.waitTicks(30);
        c.runOnClient(mc->{
            Object timer=timers(p).get(MobEffects.WATER_BREATHING);
            require(timer!=null&&((Number)recordValue(timer,"max")).intValue()==initial,"initial duration baseline changed");
            require(((Number)recordValue(timer,"last")).intValue()<initial,"potion did not count down");
        });
        world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().addEffect(
                new MobEffectInstance(MobEffects.WATER_BREATHING,1200,1,false,true,true)));
        c.waitFor(mc->mc.player.getEffect(MobEffects.WATER_BREATHING)!=null&&mc.player.getEffect(MobEffects.WATER_BREATHING).getAmplifier()==1,100);
        c.waitTicks(5);
        screenshot(c,"hud-potions-refresh");
        c.runOnClient(mc->{
            Object timer=timers(p).get(MobEffects.WATER_BREATHING);
            require(timer!=null&&((Number)recordValue(timer,"max")).intValue()>initial&&
                    ((Number)recordValue(timer,"amp")).intValue()==1,"potion amplifier/duration refresh not accepted");
        });
        world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().removeEffect(MobEffects.WATER_BREATHING));
        c.waitFor(mc->!mc.player.hasEffect(MobEffects.WATER_BREATHING),100);
        c.waitTicks(5);
        c.runOnClient(mc->require(!timers(p).containsKey(MobEffects.WATER_BREATHING)&&timers(p).containsKey(MobEffects.SLOW_FALLING),"removed potion timer stale"));
    }
    private void notice(ClientGameTestContext c){
        NotificationsModule n=module(NotificationsModule.class);
        DynamicIslandModule d=module(DynamicIslandModule.class);
        c.runOnClient(mc->{
            bool(n,"Sound",false);bool(n,"Players Join/Leave",false);bool(n,"Low Health",false);
            bool(n,"Low Food",false);bool(n,"Inventory Full",false);bool(n,"Night Falls",false);
            number(n,"Duration",2.0f); bool(d,"Reduce Motion",true);mode(d,"Layout",1);d.setEnabled(true);n.setEnabled(true);
        });
        c.waitTicks(3);
        String msg="Local HUD notification — long test text for bounded layout 1234567890";
        c.runOnClient(mc->{
            NotificationsModule.push("CV HUD QA",msg,0xFF09CBE4,new ItemStack(Items.CLOCK));
            NotificationsModule.push("CV HUD QA",msg,0xFF09CBE4,new ItemStack(Items.CLOCK));
        });
        c.waitTicks(3);
        screenshot(c,"hud-notice");
        c.runOnClient(mc->assertAlertGeometry(mc,n,d,false));
        c.runOnClient(mc->{
            List<?> toasts=(List<?>)field(NotificationsModule.class,n,"toasts");
            require(toasts.size()==1,"duplicate notification not suppressed: "+toasts.size());
            require(String.valueOf(field(DynamicIslandModule.class,d,"message")).contains(msg),"notice not routed to island");
            float width=((Number)field(DynamicIslandModule.class,d,"width")).floatValue();
            int cap=Math.min(260,mc.getWindow().getGuiScaledWidth()-16);
            require(width>=64&&width<=cap,"island width out of bounds "+width+"/"+cap);
        });
        // Expiry is real monotonic wall time in production, not simulated by mutating private fields.
        c.waitTicks(80);
        c.runOnClient(mc->{
            require(field(DynamicIslandModule.class,d,"message")==null,"expired notification still present");
            n.setEnabled(false);
            require(((List<?>)field(NotificationsModule.class,n,"toasts")).isEmpty(),"notification toggle did not clear");
            d.setEnabled(false);
        });
    }
    private static int drawn(DynamicIslandModule d,String suffix) {
        return ((Number)field(DynamicIslandModule.class,d,"drawn"+suffix)).intValue();
    }
    private static boolean overlap(Box a,Box b) {
        return a.x<b.x+b.w && b.x<a.x+a.w && a.y<b.y+b.h && b.y<a.y+a.h;
    }
    private static void assertAlertGeometry(Minecraft mc,NotificationsModule n,DynamicIslandModule d,boolean expectVanilla) {
        var mark=module(HudPack2Modules.WatermarkModule.class); Box watermark=box(mark,mc);
        List<?> cards=(List<?>)field(NotificationsModule.class,n,"toasts");
        require(!cards.isEmpty(),"no queued alert");
        Object owner=field(DynamicIslandModule.class,d,"drawnNotice");
        require(owner==cards.getLast(),"wrong alert owner on actual render frame");
        Box island=new Box(drawn(d,"X"),drawn(d,"Y"),drawn(d,"W"),drawn(d,"H"),watermark.screenW,watermark.screenH);
        require(island.w>0 && island.h>0 && island.y+island.h<=island.screenH,"island outside: "+island);
        require(!overlap(watermark,island),"watermark hides island: "+watermark+" / "+island);
        int slots=((net.developer.chromavisuals.client.mixin.ToastManagerAccessor)mc.getToastManager()).chromaVisuals$occupiedSlots().length();
        if(expectVanilla) require(slots>0,"vanilla fixture must still be visible");
        int vw=net.minecraft.client.gui.components.toasts.Toast.DEFAULT_WIDTH;
        Box vanilla=new Box(island.screenW-vw,0,vw,slots*net.minecraft.client.gui.components.toasts.Toast.SLOT_HEIGHT,island.screenW,island.screenH);
        if(slots>0) require(!overlap(vanilla,island) && !overlap(vanilla,watermark),"vanilla collision: "+vanilla+" / "+watermark+" / "+island);
        System.out.println("CV_HUD_NOTICE_LANES watermark="+watermark+" island="+island+" vanilla="+vanilla);
    }
    private void noticeLanes(ClientGameTestContext c)throws Exception {
        NotificationsModule n=module(NotificationsModule.class);
        DynamicIslandModule d=module(DynamicIslandModule.class);
        var mark=module(HudPack2Modules.WatermarkModule.class);
        c.getInput().resizeWindow(640,480);
        c.waitFor(mc->mc.getWindow().getWidth()==640,120);
        try {
            c.runOnClient(mc->{
                // Clear only the unrelated QA-configured draggable bars from this isolated staged shot.
                for(Class<? extends Module> t:List.of(HealthHudModule.class,ArmorHudModule.class,HungerHudModule.class,
                        SaturationHudModule.class,XpHudModule.class,PotionRingsModule.class)) module(t).setEnabled(false);
                mark.setEnabled(true);mark.setHudPosition(-1,-1);mark.setHudScale(1.25f);
                bool(d,"Reduce Motion",true);d.setEnabled(true);n.setEnabled(true);
                number(n,"Duration",12);bool(n,"Sound",false);
                mc.getToastManager().addToast(new net.minecraft.client.gui.components.toasts.SystemToast(
                    new net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId(30000),
                    net.minecraft.network.chat.Component.literal("Vanilla toast"),net.minecraft.network.chat.Component.literal("Visible")));
            });
            c.waitTicks(4);
            c.runOnClient(mc->NotificationsModule.push("Corner fallback","Narrow notice",0xFF09FF30,new ItemStack(Items.CLOCK)));
            c.waitTicks(11);
            c.runOnClient(mc->assertAlertGeometry(mc,n,d,true));
            Path island=screenshot(c,"hud-notice-narrow");
            Box[] screen=new Box[1];
            c.runOnClient(mc->{int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
                screen[0]=new Box(w/2,0,w-w/2,h,w,h);});
            int visibleCornerInk=ink(island,screen[0],0x09FF30);
            c.runOnClient(mc->{d.setEnabled(false);require(field(DynamicIslandModule.class,d,"drawnNotice")==null,"disabled island owns a card");});
            c.waitTicks(4);
            Path corner=screenshot(c,"hud-notice-corner-fallback");
            int fallbackInk=ink(corner,screen[0],0x09FF30);
            require(fallbackInk>visibleCornerInk+15,"corner was not exclusive/fallback unreadable: on="+visibleCornerInk+" off="+fallbackInk);
            System.out.println("CV_HUD_NOTICE_RASTER shared="+visibleCornerInk+" fallback="+fallbackInk);
            c.runOnClient(mc->{
                mark.setHudPosition(4,120);d.setEnabled(true);
                NotificationsModule.push("Explicit position","Mark stays put",0xFF09FF30,new ItemStack(Items.CLOCK));
            });
            c.waitTicks(8);
            c.runOnClient(mc->{
                require(mark.hudDrawX()==4 && mark.hudDrawY()==120,"custom watermark moved");
                assertAlertGeometry(mc,n,d,true);
            });
            screenshot(c,"hud-notice-custom-watermark");
        } finally {
            c.runOnClient(mc->{mark.setHudScale(1);mark.setHudPosition(-1,-1);d.setEnabled(false);n.setEnabled(false);});
            c.getInput().resizeWindow(854,480);
            c.waitFor(mc->mc.getWindow().getWidth()==854,120);
        }
    }
    private void aimAtDummy(ClientGameTestContext c,TestSingleplayerContext world){
        // Exact decimal coordinates avoid the command block-centering offset. The ray intersects the cow body.
        world.getServer().runCommand("tp @a 0.5 100 0.5 0 12");
        c.waitTicks(3);
        c.runOnClient(mc->{mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);mc.player.setYRot(0f);mc.player.setXRot(12f);});
        c.waitTicks(5);
        c.runOnClient(mc->System.out.println("CV_HUD_PICK player="+mc.player.position()+" yaw="+mc.player.getYRot()+" pitch="+mc.player.getXRot()+" hit="+mc.hitResult));
        screenshot(c,"hud-aim-debug");
    }
    private static boolean cowHit(Minecraft mc){
        return mc.hitResult instanceof EntityHitResult h&&h.getEntity() instanceof LivingEntity
                &&h.getEntity().getType()==net.minecraft.world.entity.EntityType.COW;
    }
    private void target(ClientGameTestContext c,TestSingleplayerContext world){
        TargetHudModule target=module(TargetHudModule.class);
        world.getServer().runCommand("summon minecraft:cow 0.5 100 2.5 {NoAI:1b,Silent:1b,Tags:[\"cv_hud_dummy\"]}");
        aimAtDummy(c,world);
        c.waitFor(HudFunctionalQa::cowHit,150);
        c.runOnClient(mc->{
            number(target,"Hold Time",1f);mode(target,"Style",3);bool(target,"Smooth Health",false);
            target.setHudScale(1f);target.setHudPosition(180,110);target.setEnabled(true);
        });
        c.waitTicks(8);
        screenshot(c,"hud-target-before");
        c.runOnClient(mc->{
            require(cowHit(mc),"not pointing at test cow");
            LivingEntity cow=(LivingEntity)((EntityHitResult)mc.hitResult).getEntity();
            require(field(TargetHudModule.class,target,"shownFor")==cow,"target render did not use pick result");
            near(((Number)field(TargetHudModule.class,target,"shownHealth")).floatValue(),cow.getHealth(),.1f,"target initial health");
            require(((Number)field(TargetHudModule.class,target,"metersTenths")).intValue()>0,"target distance label missing");
            bounds(target,mc);
        });
        world.getServer().runCommand("damage @e[tag=cv_hud_dummy,limit=1] 4 minecraft:generic");
        c.waitFor(mc->cowHit(mc)&&((LivingEntity)((EntityHitResult)mc.hitResult).getEntity()).getHealth()<9f,100);
        c.waitTicks(8);
        screenshot(c,"hud-target-damaged");
        c.runOnClient(mc->{
            LivingEntity cow=(LivingEntity)((EntityHitResult)mc.hitResult).getEntity();
            float hp=cow.getHealth();near(hp,6f,.1f,"dummy HP fixture");
            near(((Number)field(TargetHudModule.class,target,"shownHealth")).floatValue(),hp,.1f,"target damage update");
            require(((Number)field(TargetHudModule.class,target,"hpTenths")).intValue()==60,"target HP text state");
        });
        world.getServer().runCommand("tp @a 0.5 100 0.5 180 0");
        c.waitFor(mc->!cowHit(mc),100);
        c.waitTicks(3);
        c.runOnClient(mc->require(field(TargetHudModule.class,target,"shownFor")!=null,"target hold dropped early"));
        c.waitTicks(30);
        c.runOnClient(mc->require(field(TargetHudModule.class,target,"shownFor")==null,"target remained after hold expired"));
    }
    private void scaledBounds(ClientGameTestContext c,TestSingleplayerContext world){
        TargetHudModule t=module(TargetHudModule.class);
        PotionRingsModule p=module(PotionRingsModule.class);
        aimAtDummy(c,world);
        c.waitFor(HudFunctionalQa::cowHit,100);
        c.runOnClient(mc->{
            t.setHudScale(1.5f);t.setHudPosition(4000,4000);number(t,"Width",160);t.setEnabled(true);
            p.setHudScale(1.5f);p.setHudPosition(4000,4000);number(p,"Scale",1.3f);p.setEnabled(true);
        });
        c.waitTicks(6);
        screenshot(c,"hud-scaled-edges");
        c.runOnClient(mc->{bounds(p,mc);bounds(t,mc);System.out.println("CV_HUD_BOUNDS Potion Rings "+box(p,mc)+" Target HUD "+box(t,mc));});
    }
    private void barEdge(ClientGameTestContext c)throws Exception{
        List<BarHudModule> bars=List.of(module(HealthHudModule.class),module(ArmorHudModule.class),
                module(HungerHudModule.class),module(SaturationHudModule.class),module(XpHudModule.class));
        c.runOnClient(mc->{
            for(BarHudModule b:bars){b.setHudScale(1.5f);b.setHudPosition(4000,4000);b.setEnabled(true);}
        });
        c.waitTicks(5);
        screenshot(c,"hud-bar-edge");
        c.runOnClient(mc->{
            StringBuilder bad=new StringBuilder();
            for(BarHudModule b:bars){
                Box x=box(b,mc);System.out.println("CV_HUD_EDGE "+b.name()+" "+x);
                if(x.x<0||x.y<0||x.x+x.w>x.screenW||x.y+x.h>x.screenH)bad.append(b.name()).append(" ").append(x).append("; ");
            }
            require(bad.isEmpty(),"unclamped status bar(s): "+bad);
            for(BarHudModule b:bars)require(b.hudX()>3000&&b.hudY()>3000,b.name()+" raw position mutated by rendering");
            // Exercise width reduction at 2x as well as clamping ordinary saved geometry.
            for(BarHudModule b:bars)b.setEnabled(false);
            module(PotionRingsModule.class).setEnabled(false);
            module(TargetHudModule.class).setEnabled(false);
            HealthHudModule h=module(HealthHudModule.class);
            h.setHudScale(2f);number(h,"Width",300);h.setEnabled(true);
        });
        c.waitTicks(5);
        Path edge=screenshot(c,"hud-bar-edge-actual-raster");
        HealthHudModule h=module(HealthHudModule.class);
        Box b=c.computeOnClient(mc->{
            bounds(h,mc);
            require(((NumberSetting)setting(h,"Width")).get()==300,"configured width mutated by viewport");
            require(h.hudX()>3000&&h.hudY()>3000,"stored position mutated by viewport");
            require(h.hudWidth()<300,"oversized width not reduced to actual scaled viewport");
            return box(h,mc);
        });
        require(ink(edge,b,0xD92EE7)>=8,"clamped health bar missing actual color raster at "+b);
        System.out.println("CV_HUD_EDGE_RASTER Health HUD "+b+" matching="+ink(edge,b,0xD92EE7));
    }
}
