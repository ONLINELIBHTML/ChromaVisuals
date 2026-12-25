package net.developer.chromavisuals.qa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.developer.chromavisuals.BuildInfo;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.GlowFx;
import net.developer.chromavisuals.module.visuals.HandShaderModule;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Real keyboard input and a disposable singleplayer arena. No public server or account. */
public final class ChromaVisualEvents implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        require("1.0.0-beta.16-rc.3".equals(BuildInfo.VERSION), "wrong mod version");
        require("26.1.2".equals(FabricLoader.getInstance().getModContainer("minecraft").orElseThrow()
                .getMetadata().getVersion().getFriendlyString()), "wrong Minecraft version");
        mark("TITLE");

        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null, 300);
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runCommand("fill -8 99 -8 36 99 20 minecraft:smooth_stone");
            world.getServer().runCommand("fill -8 100 -8 36 108 20 minecraft:air");
            world.getServer().runCommand("time set day");
            world.getServer().runCommand("weather clear");
            world.getServer().runCommand("tp @a 0.5 100 0.5 0 0");
            ctx.waitFor(mc -> mc.player != null && mc.player.onGround() &&
                    Math.abs(mc.player.getY()-100) < 0.1 && Math.abs(mc.player.getX()-0.5) < 0.1, 300);
            ctx.waitTicks(5);
            mark("ARENA");

            camera(ctx);
            jumpRune(ctx);
            landing(ctx, world);
            trails(ctx, world);
            mist(ctx, world);
            reloadGlint(ctx, world);
        }
        ctx.waitFor(mc -> mc.level == null && mc.player == null, 200);
        ctx.waitTicks(5);
        mark("DISCONNECT");
    }

    private static void camera(ClientGameTestContext c) {
        System.out.println("CV_EVENT_BEGIN F5");
        require(c.computeOnClient(mc -> mc.options.getCameraType().isFirstPerson()), "not first-person at arena entry");
        c.getInput().pressKey(GLFW.GLFW_KEY_F5);
        c.waitFor(mc -> !mc.options.getCameraType().isFirstPerson(), 60);
        screenshot(c, "event-f5-third-person");
        mark("F5");
    }

    private static void jumpRune(ClientGameTestContext c) {
        System.out.println("CV_EVENT_BEGIN JUMP_RUNE");
        Module jump = module("Jump Effect"), glow = module("Glow Effects"), studio = module("Neon Studio");
        boolean j0 = jump.isEnabled(), g0 = glow.isEnabled(), s0 = studio.isEnabled();
        ModeSetting halo = mode(studio, "Halo Style");
        int oldHalo = halo.index();
        int expected = Math.round(number(jump, "Particle Count").get());
        try {
            c.runOnClient(mc -> {
                jump.setEnabled(false);
                studio.setEnabled(false);
                GlowFx.clear();
                halo.setIndex(3); // Runes, not the existing Eclipse default.
                studio.setEnabled(true);
                glow.setEnabled(true);
                jump.setEnabled(true);
            });
            c.waitTicks(3);
            require(c.computeOnClient(mc -> mc.player.onGround()), "jump did not start on ground");
            Vec3 origin = c.computeOnClient(mc -> mc.player.position());
            Object rune = read(studio, "runeHalo");
            require(Arrays.stream((int[])read(rune, "palette")).noneMatch(v -> (v >>> 24) != 0),
                    "rune renderer was already active before the jump");
            c.getInput().holdKeyFor(GLFW.GLFW_KEY_SPACE, 2);
            c.waitFor(mc -> !mc.player.onGround() && mc.player.getY() > origin.y+0.12, 80);
            c.waitFor(mc -> glowCount() >= expected && ringBurst(studio) != null
                    && Arrays.stream((int[])read(rune, "palette")).anyMatch(v -> (v >>> 24) != 0)
                    && Arrays.stream((int[])readStatic(GlowFx.class,"BIN_COUNT")).sum() > 0, 80);
            c.runOnClient(mc -> {
                Object burst = ringBurst(studio);
                require(Math.abs(numberField(burst,"x").doubleValue() - origin.x) < 0.6, "jump ring x not at takeoff");
                require(Math.abs(numberField(burst,"z").doubleValue() - origin.z) < 0.6, "jump ring z not at takeoff");
                require(Math.abs(numberField(burst,"y").doubleValue() - (origin.y+0.035)) < 0.2, "jump ring y not at takeoff");
                require(glowCount() == expected, "unexpected jump particle count: " + glowCount());
                verifyParticleOrigins(origin, expected, 0.7);
                System.out.println("CV_EVENT_OBS JUMP_RUNE particles=" + glowCount() + " ring=grounded renderer_palette=nonzero");
            });
            screenshot(c, "event-jump-rune");
            mark("JUMP_PARTICLES");
            mark("RUNE_HALO_RENDER_PATH");
            c.waitFor(mc -> mc.player.onGround(), 100);
        } finally {
            c.runOnClient(mc -> {
                jump.setEnabled(j0);
                studio.setEnabled(false);
                halo.setIndex(oldHalo);
                studio.setEnabled(s0);
                GlowFx.clear();
                glow.setEnabled(g0);
            });
        }
    }

    private static void landing(ClientGameTestContext c, TestSingleplayerContext world) {
        System.out.println("CV_EVENT_BEGIN LANDING");
        Module land = module("Landing Effect"), glow = module("Glow Effects");
        boolean l0 = land.isEnabled(), g0 = glow.isEnabled();
        int expected = Math.round(number(land, "Particle Count").get());
        try {
            c.runOnClient(mc -> {
                land.setEnabled(false);
                GlowFx.clear();
                glow.setEnabled(true);
                land.setEnabled(true);
            });
            c.waitTicks(3);
            Vec3 pos = c.computeOnClient(mc -> mc.player.position());
            world.getServer().runCommand("tp @a " + pos.x + " 103.5 " + pos.z + " 0 0");
            c.waitFor(mc -> mc.player.getY() > 101.0 && !mc.player.onGround(), 80);
            require(c.computeOnClient(mc -> glowCount()==0), "landing particles emitted in air");
            c.waitFor(mc -> mc.player.onGround() && Math.abs(mc.player.getY()-100)<0.1 && glowCount() >= expected, 100);
            c.runOnClient(mc -> {
                require(glowCount()==expected, "unexpected landing particle count: " + glowCount());
                verifyParticleOrigins(mc.player.position(), expected, 0.8);
                System.out.println("CV_EVENT_OBS LANDING particles=" + glowCount() + " fall=3.5_blocks");
            });
            screenshot(c, "event-landing");
            mark("LANDING_PARTICLES");
            // Landing should fire once: the same particles expire, rather than being re-emitted on standing.
            c.waitFor(mc -> glowCount()==0, 100);
            c.waitTicks(3);
            require(c.computeOnClient(mc -> glowCount()==0), "landing continuously re-emitted while grounded");
            mark("LANDING_EXPIRE");
        } finally {
            c.runOnClient(mc -> { land.setEnabled(l0); GlowFx.clear(); glow.setEnabled(g0); });
        }
    }

    private static void trails(ClientGameTestContext c, TestSingleplayerContext world) {
        System.out.println("CV_EVENT_BEGIN TRAILS");
        Module trails = module("Trails");
        ModeSetting style = mode(trails, "Style");
        NumberSetting length = number(trails, "Length");
        boolean enabled0=trails.isEnabled();
        int style0=style.index();
        float length0=length.get();
        try {
            c.runOnClient(mc -> {
                trails.setEnabled(false);
                style.setIndex(5); // Prism braid.
                length.set(2.2f);
                trails.setEnabled(true);
            });
            c.waitTicks(3);
            Vec3 before=c.computeOnClient(mc -> mc.player.position());
            UUID id=c.computeOnClient(mc -> mc.player.getUUID());
            c.getInput().holdKeyFor(GLFW.GLFW_KEY_W, 15);
            c.waitFor(mc -> mc.player.position().distanceToSqr(before)>1.0 && trailCount(trails,id)>=3, 70);
            c.runOnClient(mc -> {
                Object rib=ribbon(trails,id);
                int count=numberField(rib,"count").intValue();
                require(count>=3 && count<=96, "trail history budget invalid: " + count);
                Object mesh=read(rib,"mesh");
                require(numberField(mesh,"size").intValue()==count,"mesh snapshot size mismatch");
                float[] opacity=(float[])read(mesh,"alpha"), width=(float[])read(mesh,"glow");
                for (String n:List.of("x","y","z","ux","uy","uz","ax","ay","az","alpha","core","glow","strand")) {
                    float[] data=(float[])read(mesh,n);
                    for(int i=0;i<count;i++) require(Float.isFinite(data[i]), "nonfinite trail mesh " + n);
                }
                require(opacity[count-1]>0 && width[count-1]>0 && opacity[0]<=opacity[count-1],
                        "ribbon taper/fade invariant failed");
                Object[] points=(Object[])read(rib,"points");
                require(distance2(points[0],points[count-1])>0.3,"trail history did not spread with movement");
                System.out.println("CV_EVENT_OBS TRAILS points=" + count + " mesh=" + numberField(mesh,"size"));
            });
            screenshot(c, "event-prism-trail");
            mark("PRISM_TRAIL_GEOMETRY");

            // Exercise expiry while standing in the *same* world, before any teleport can clear it.
            c.waitTicks(5);
            Object beforeIdle=c.computeOnClient(mc -> ribbon(trails,id));
            int initialIdleCount=c.computeOnClient(mc -> trailCount(trails,id));
            require(initialIdleCount>1,"trail was already cleared before the fade test");
            long fadeStart=System.nanoTime();
            c.waitFor(mc -> ribbon(trails,id)==beforeIdle && trailCount(trails,id)==1, 120);
            System.out.println("CV_EVENT_OBS TRAIL_IDLE_FADE from="+initialIdleCount+
                    " to=1 elapsed_ms="+(System.nanoTime()-fadeStart)/1_000_000L);
            mark("TRAIL_IDLE_FADE");
            // Rebuild history so the following teleport test also starts with a real trail.
            c.getInput().holdKeyFor(GLFW.GLFW_KEY_W, 12);
            c.waitFor(mc -> trailCount(trails,id)>=3, 70);
            world.getServer().runCommand("tp @a 30.5 100 0.5 0 0");
            c.waitFor(mc -> mc.player.getX()>29.5 && mc.player.onGround(), 200);
            c.waitTicks(3);
            c.runOnClient(mc -> {
                Object rib=ribbon(trails,id);
                int n=numberField(rib,"count").intValue();
                Object[] points=(Object[])read(rib,"points");
                require(n>=1 && n<=96, "missing or unbounded post-teleport history");
                for(int i=0;i<n;i++) {
                    require(Math.abs(numberField(points[i],"x").doubleValue()-mc.player.getX())<2.5,
                            "stale trail bridge after teleport at x=" + numberField(points[i],"x"));
                }
                System.out.println("CV_EVENT_OBS TRAIL_TELEPORT points=" + n);
            });
            screenshot(c, "event-trail-after-teleport");
            mark("TRAIL_TELEPORT_RESET");
        } finally {
            c.runOnClient(mc -> { trails.setEnabled(false); style.setIndex(style0); length.set(length0); trails.setEnabled(enabled0); });
        }
    }

    private static void mist(ClientGameTestContext c, TestSingleplayerContext world) {
        System.out.println("CV_EVENT_BEGIN WISPS");
        Module mist=module("Ambient Mist");
        ModeSetting type=mode(mist,"Mist Type");
        boolean enabled0=mist.isEnabled(); int type0=type.index();
        try {
            c.runOnClient(mc -> { mist.setEnabled(false); type.setIndex(8); mist.setEnabled(true); });
            c.waitFor(mc -> !((List<?>)read(mist,"halos")).isEmpty(), 100);
            c.waitTicks(8);
            c.runOnClient(mc -> verifyHalos(mist,mc.player.position()));
            screenshot(c,"event-wisps");
            mark("WISPS_POPULATION");
            world.getServer().runCommand("tp @a 0.5 100 0.5 0 0");
            c.waitFor(mc -> mc.player.getX()<1 && mc.player.onGround(), 200);
            c.waitTicks(3);
            c.runOnClient(mc -> verifyHalos(mist,mc.player.position()));
            mark("WISPS_TELEPORT_RESET");
        } finally {
            c.runOnClient(mc -> { mist.setEnabled(false); type.setIndex(type0); mist.setEnabled(enabled0); });
        }
    }

    private static void reloadGlint(ClientGameTestContext c, TestSingleplayerContext world) {
        System.out.println("CV_EVENT_BEGIN GLINT_RELOAD");
        for (int i=0;i<2 && !c.computeOnClient(mc -> mc.options.getCameraType().isFirstPerson());i++) {
            c.getInput().pressKey(GLFW.GLFW_KEY_F5);
            c.waitTicks(2);
        }
        c.waitFor(mc -> mc.options.getCameraType().isFirstPerson(),60);
        mark("F5_RETURN");
        HandShaderModule hand=HandShaderModule.INSTANCE;
        boolean enabled0=hand.isEnabled();
        try {
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            c.waitFor(mc -> mc.player.getMainHandItem().is(Items.DIAMOND_SWORD),200);
            c.runOnClient(mc -> hand.setEnabled(true));
            c.waitFor(mc -> read(hand,"texture") instanceof DynamicTexture,100);
            Object old=c.computeOnClient(mc -> read(hand,"texture"));
            screenshot(c,"event-glint-before-reload");
            // Real in-game F3+T resource reload. No resource/pack download or external world.
            c.getInput().holdKey(GLFW.GLFW_KEY_F3);
            try { c.getInput().pressKey(GLFW.GLFW_KEY_T); }
            finally { c.getInput().releaseKey(GLFW.GLFW_KEY_F3); }
            c.waitFor(mc -> read(hand,"texture") instanceof DynamicTexture && read(hand,"texture")!=old,400);
            c.runOnClient(mc -> {
                Object active=read(hand,"texture");
                require(mc.getTextureManager().getTexture(
                        Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png")) == active,
                        "reloaded glint not owned by active texture manager");
                System.out.println("CV_EVENT_OBS GLINT_RELOAD replaced_owned_texture=true");
            });
            screenshot(c,"event-glint-after-reload");
            mark("GLINT_RESOURCE_RELOAD");
            c.runOnClient(mc -> {hand.setEnabled(false);require(read(hand,"texture")==null,"disable kept owned glint");});
            mark("GLINT_DISABLE_RELEASE");
        } finally {c.runOnClient(mc -> hand.setEnabled(enabled0));}
    }

    private static void verifyHalos(Module mist, Vec3 p) {
        List<?> list=(List<?>)read(mist,"halos");
        require(!list.isEmpty() && list.size()<=256,"wisp count invalid: "+list.size());
        double radius=number(mist,"Radius").get()+2.0;
        for(Object h:list) {
            double dx=numberField(h,"x").doubleValue()-p.x, dz=numberField(h,"z").doubleValue()-p.z;
            double y=numberField(h,"y").doubleValue();
            double age=numberField(h,"age").doubleValue(), life=numberField(h,"life").doubleValue();
            require(Double.isFinite(dx+dz+y+age+life) && dx*dx+dz*dz<=radius*radius
                    && age>=0 && life>0 && age<life, "invalid/stale Wisp after movement");
        }
        System.out.println("CV_EVENT_OBS WISPS count="+list.size());
    }

    private static void verifyParticleOrigins(Vec3 origin,int expected,double radius) {
        double[] x=(double[])readStatic(GlowFx.class,"BX"), y=(double[])readStatic(GlowFx.class,"BY"), z=(double[])readStatic(GlowFx.class,"BZ");
        float[] life=(float[])readStatic(GlowFx.class,"LIFE");
        for(int i=0;i<expected;i++) {
            double dx=x[i]-origin.x, dz=z[i]-origin.z;
            require(Double.isFinite(dx+dz+y[i]) && dx*dx+dz*dz<radius*radius &&
                    Math.abs(y[i]-origin.y)<0.3 && life[i]>0 && Float.isFinite(life[i]), "bad particle origin: "+i);
        }
    }
    private static int glowCount(){return ((Number)readStatic(GlowFx.class,"count")).intValue();}
    private static Object ringBurst(Module studio) {
        for(Object b:(Object[])read(studio,"bursts")) if(b!=null && (Boolean)read(b,"ring")) return b;
        return null;
    }
    private static Object ribbon(Module m,UUID player){return ((Map<?,?>)read(m,"ribbons")).get(player);}
    private static int trailCount(Module m,UUID player){
        Object r=ribbon(m,player);return r==null?0:numberField(r,"count").intValue();
    }
    private static double distance2(Object a,Object b){
        double x=numberField(a,"x").doubleValue()-numberField(b,"x").doubleValue();
        double y=numberField(a,"y").doubleValue()-numberField(b,"y").doubleValue();
        double z=numberField(a,"z").doubleValue()-numberField(b,"z").doubleValue();
        return x*x+y*y+z*z;
    }
    private static Module module(String name){
        return ModuleManager.all().stream().filter(m -> m.name().equals(name)).findFirst().orElseThrow();
    }
    private static ModeSetting mode(Module m,String name){
        return (ModeSetting)m.settings().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
    }
    private static NumberSetting number(Module m,String name){
        return (NumberSetting)m.settings().stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
    }
    private static Number numberField(Object owner,String name){return (Number)read(owner,name);}
    private static Object read(Object owner,String name){
        require(owner!=null,"missing test owner for "+name);return field(owner.getClass(),owner,name);
    }
    private static Object readStatic(Class<?> owner,String name){return field(owner,null,name);}
    private static Object field(Class<?> owner,Object instance,String name){
        try {var f=owner.getDeclaredField(name);f.setAccessible(true);return f.get(instance);}
        catch(ReflectiveOperationException e){throw new AssertionError("missing assertion field "+owner.getName()+"."+name,e);}
    }
    private static void screenshot(ClientGameTestContext c,String name){
        Path path=c.takeScreenshot(name);
        try{require(Files.isRegularFile(path)&&Files.size(path)>0,"empty screenshot "+path);}
        catch(java.io.IOException e){throw new AssertionError("screenshot inaccessible "+path,e);}
        System.out.println("CV_EVENT_SCREENSHOT "+name+"="+path.toAbsolutePath());
    }
    private static void mark(String stage){System.out.println("CV_EVENT_"+stage+"_PASS");}
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
}
