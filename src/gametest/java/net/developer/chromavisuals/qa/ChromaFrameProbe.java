package net.developer.chromavisuals.qa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.compat.IrisCompat;
import net.developer.chromavisuals.module.effects.WinterModule;
import net.developer.chromavisuals.module.visuals.CustomSkyModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;

/** Read only the normal, already-rendered main target. Never manually render or resize a frame. */
public final class ChromaFrameProbe implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        ctx.getInput().resizeWindow(854,480);
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(c -> c.player != null && c.screen == null, 300);
            ctx.runOnClient(c -> {
                boolean active = "iris-active".equals(System.getenv("CV_COMPAT_PROFILE"));
                require(IrisCompat.shaderActive() == active, "unexpected active shader state");
                for (String id : new String[]{"minecraft","chromavisuals","iris","sodium"})
                    System.out.println("CV_FRAME_VERSION " + id + "=" + FabricLoader.getInstance()
                        .getModContainer(id).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("(absent)"));
                System.out.println("CV_FRAME_SHADER_ACTIVE " + active);
                boolean wantIris = !("sodium".equals(System.getenv("CV_COMPAT_PROFILE")) || "vanilla".equals(System.getenv("CV_COMPAT_PROFILE")));
                boolean wantSodium = !"vanilla".equals(System.getenv("CV_COMPAT_PROFILE"));
                require(FabricLoader.getInstance().isModLoaded("iris") == wantIris, "Iris presence mismatch");
                require(FabricLoader.getInstance().isModLoaded("sodium") == wantSodium, "Sodium presence mismatch");
                require("1.0.0-beta.17-friends.11".equals(net.developer.chromavisuals.BuildInfo.VERSION), "wrong production version");
                c.options.hideGui = true;
                CustomSkyModule.INSTANCE.setEnabled(false);
                WinterModule.INSTANCE.setEnabled(false);
                set(CustomSkyModule.INSTANCE, "Custom Sky Color", "false");
                set(CustomSkyModule.INSTANCE, "Custom Sunset", "false");
                set(CustomSkyModule.INSTANCE, "Studio Sunset", "false");
                set(CustomSkyModule.INSTANCE, "Aurora", "false");
                set(CustomSkyModule.INSTANCE, "Extra Stars", "false");
                set(CustomSkyModule.INSTANCE, "Night Horizon Glow", "true");
                set(WinterModule.INSTANCE, "Snowfall", "false");
                set(WinterModule.INSTANCE, "Footprints", "false");
                set(WinterModule.INSTANCE, "Ground Snow", "true");
                set(WinterModule.INSTANCE, "Snow Radius", "7");
                set(WinterModule.INSTANCE, "Snow Speed", "40");
                set(WinterModule.INSTANCE, "Accumulation Time", "2");
            });
            // Only the disposable integrated QA world; stable ground with no player movement.
            var server = world.getServer();
            server.runCommand("execute at @p run fill ~-16 110 ~-16 ~16 110 ~16 minecraft:gray_concrete");
            server.runCommand("execute at @p run tp @p ~ 111 ~ 180 -12");
            server.runCommand("weather clear");
            server.runCommand("time set 18000");
            server.runCommand("time pause");
            ctx.waitFor(c -> c.player != null && Math.abs(c.player.getY()-111) < 0.02
                && c.level.getDefaultClockTime() % 24000L >= 17998L
                && c.level.getDefaultClockTime() % 24000L < 18020L, 200);
            world.getClientLevel().waitForChunksRender();
            ctx.waitTicks(40);
            frame(ctx, "sky-off-a");
            ctx.waitTicks(8);
            frame(ctx, "sky-off-b");
            ctx.runOnClient(c -> CustomSkyModule.INSTANCE.setEnabled(true));
            ctx.waitTicks(12);
            frame(ctx, "sky-horizon");
            ctx.runOnClient(c -> set(CustomSkyModule.INSTANCE,"Horizon Color","90,70,200,128"));
            ctx.waitTicks(8); frame(ctx,"sky-horizon-half");
            ctx.runOnClient(c -> set(CustomSkyModule.INSTANCE,"Horizon Color","90,70,200,0"));
            ctx.waitTicks(8); frame(ctx,"sky-horizon-transparent");
            ctx.runOnClient(c -> set(CustomSkyModule.INSTANCE,"Horizon Color","90,70,200,255"));
            ctx.runOnClient(c -> {
                set(CustomSkyModule.INSTANCE, "Night Horizon Glow", "false");
                set(CustomSkyModule.INSTANCE, "Aurora", "true");
            });
            ctx.waitTicks(12);
            frame(ctx, "sky-aurora");
            ctx.runOnClient(c -> {
                set(CustomSkyModule.INSTANCE,"Aurora Color 1","60,255,160,128");
                set(CustomSkyModule.INSTANCE,"Aurora Color 2","150,90,255,128");
            });
            ctx.waitTicks(6); frame(ctx,"sky-aurora-half");
            // Real animation keeps running on System.nanoTime. Measure multiple
            // adjacent full–half–full samples rather than mistaking a naturally
            // dim phase for a failure of the alpha control.
            for (int i=0;i<6;i++) {
                auroraOpacity(ctx,255);
                ctx.waitTicks(2); frame(ctx,"sky-aurora-full-before-"+i);
                auroraOpacity(ctx,128);
                ctx.waitTicks(2); frame(ctx,"sky-aurora-half-pair-"+i);
                auroraOpacity(ctx,255);
                ctx.waitTicks(2); frame(ctx,"sky-aurora-full-after-"+i);
            }
            ctx.runOnClient(c -> {
                set(CustomSkyModule.INSTANCE,"Aurora Color 1","60,255,160,0");
                set(CustomSkyModule.INSTANCE,"Aurora Color 2","150,90,255,0");
            });
            ctx.waitTicks(8); frame(ctx,"sky-aurora-transparent");
            ctx.runOnClient(c -> {
                set(CustomSkyModule.INSTANCE,"Aurora Color 1","60,255,160,255");
                set(CustomSkyModule.INSTANCE,"Aurora Color 2","150,90,255,255");
            });
            ctx.runOnClient(c -> {
                set(CustomSkyModule.INSTANCE, "Aurora", "false");
                set(CustomSkyModule.INSTANCE, "Extra Stars", "true");
            });
            ctx.waitTicks(12);
            frame(ctx, "sky-stars");
            ctx.runOnClient(c -> CustomSkyModule.INSTANCE.setEnabled(false));
            ctx.waitTicks(12);
            frame(ctx, "sky-restored");

            // North-facing opaque block wall. Its own change is measured first to prove
            // the center mask really covers geometry rather than an unchanged empty region.
            server.runCommand("execute at @p run fill ~-2 110 ~-6 ~2 118 ~-6 minecraft:white_concrete");
            world.getClientLevel().waitForChunksRender();
            ctx.waitTicks(16);
            frame(ctx, "wall-off");
            ctx.runOnClient(c -> {
                set(CustomSkyModule.INSTANCE, "Extra Stars", "false");
                set(CustomSkyModule.INSTANCE, "Night Horizon Glow", "true");
                set(CustomSkyModule.INSTANCE, "Aurora", "true");
                CustomSkyModule.INSTANCE.setEnabled(true);
            });
            ctx.waitTicks(12);
            frame(ctx, "wall-on");
            ctx.runOnClient(c -> CustomSkyModule.INSTANCE.setEnabled(false));
            ctx.waitTicks(12);
            frame(ctx, "wall-restored");
            server.runCommand("execute at @p run fill ~-2 110 ~-6 ~2 118 ~-6 minecraft:air");
            server.runCommand("time set 6000");
            server.runCommand("execute at @p run tp @p ~ ~ ~ 180 55");
            ctx.waitFor(c -> c.player != null && Math.abs(c.player.getXRot()-55) < 0.1
                && c.level.getDefaultClockTime() % 24000L == 6000L, 160);
            ctx.waitTicks(40);
            frame(ctx, "ground-off-a");
            ctx.waitTicks(8);
            frame(ctx, "ground-off-b");
            ctx.runOnClient(c -> WinterModule.INSTANCE.setEnabled(true));
            ctx.waitTicks(115);
            ctx.runOnClient(c -> {
                int opaque = 0;
                for (var patch : WinterModule.INSTANCE.patches()) {
                    if (Math.abs(patch.top-111) < 0.02 && WinterModule.INSTANCE.depth(patch) > 0.95f) opaque++;
                }
                require(opaque > 60, "insufficient grown snow patches on staged platform: " + opaque);
                System.out.println("CV_FRAME_SNOW_PATCHES " + opaque);
            });
            frame(ctx, "ground-snow");
            ctx.runOnClient(c -> WinterModule.INSTANCE.setEnabled(false));
            ctx.waitTicks(12);
            frame(ctx, "ground-restored");

            // Disable the built-in HUD while measuring world pixels. Then validate
            // switching into/out of the real menu across compact and wide sizes.
            ctx.runOnClient(c -> c.options.hideGui = false);
            for (int[] size : new int[][]{{854,480},{1280,720}}) {
                ctx.getInput().resizeWindow(size[0], size[1]);
                ctx.waitTicks(10);
                frame(ctx, "world-"+size[0]);
                ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_J);
                ctx.waitForScreen(net.developer.chromavisuals.client.gui.MyModMenuScreen.class);
                ctx.waitTicks(10);
                frame(ctx, "menu-"+size[0]);
                ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_J);
                ctx.waitFor(c -> c.screen == null,100);
                ctx.waitTicks(8);
                frame(ctx, "close-"+size[0]);
            }

            if ("iris-active".equals(System.getenv("CV_COMPAT_PROFILE"))) {
                ctx.runOnClient(c->{
                    require(IrisCompat.shaderActive(),"actual shader state lost after resize");
                    net.developer.chromavisuals.ModConfig.battery=false;
                    net.developer.chromavisuals.module.effects.ShadersLiteModule.INSTANCE.setEnabled(true);
                    net.developer.chromavisuals.module.visuals.BloomModule.INSTANCE.setEnabled(true);
                    net.developer.chromavisuals.module.visuals.MotionBlurModule.INSTANCE.setEnabled(true);
                });
                for(int turn=0;turn<3;turn++){
                    ctx.runOnClient(c->c.player.setYRot(c.player.getYRot()+18f));
                    ctx.waitTicks(6);
                }
                ctx.runOnClient(c->{
                    require(IrisCompat.shaderActive(),"shader pack lost");
                    for(String n : new String[]{"WORLD","POST","MOTION"}) {
                        try {
                            var gf=net.developer.chromavisuals.client.render.WorldFx.class.getDeclaredField(n);
                            gf.setAccessible(true);
                            var g=gf.get(null);
                            var ff=g.getClass().getDeclaredField("frames");
                            var fail=g.getClass().getDeclaredField("failed");
                            ff.setAccessible(true); fail.setAccessible(true);
                            require(ff.getInt(g)==0&&!fail.getBoolean(g),"unexpected Chroma full-frame pass "+n);
                        } catch(ReflectiveOperationException e){throw new AssertionError(e);}
                    }
                    net.developer.chromavisuals.module.effects.ShadersLiteModule.INSTANCE.setEnabled(false);
                    net.developer.chromavisuals.module.visuals.BloomModule.INSTANCE.setEnabled(false);
                    net.developer.chromavisuals.module.visuals.MotionBlurModule.INSTANCE.setEnabled(false);
                });
                System.out.println("CV_PACK_BUILTIN_GUARD_PASS");
            }
        }
        ctx.waitFor(c -> c.player == null && c.level == null, 200);
        ctx.waitTicks(5);
        ctx.runOnClient(c -> {
            // Inspect this mod's own disposable vertex allocations only, without mutation.
            Class<?> draw = net.developer.chromavisuals.client.render.WorldDraw.class;
            for (String name : new String[]{"allocator", "ownedSource"}) {
                try {
                    var owned = draw.getDeclaredField(name);
                    owned.setAccessible(true);
                    require(owned.get(null) == null, name + " survived world teardown");
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            }
        });
        System.out.println("CV_FRAME_DISCONNECT_CLEAN");
        System.out.println("CV_FRAME_PROBE_FINISHED");
    }

    private static void auroraOpacity(ClientGameTestContext ctx, int value) {
        ctx.runOnClient(c->{
            set(CustomSkyModule.INSTANCE,"Aurora Color 1","60,255,160,"+value);
            set(CustomSkyModule.INSTANCE,"Aurora Color 2","150,90,255,"+value);
        });
    }

    private static void set(Module m, String key, String value) {
        var setting = m.settings().stream().filter(s -> key.equals(s.name())).findFirst().orElseThrow();
        setting.deserialize(value);
    }

    private static void frame(ClientGameTestContext ctx, String name) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        ctx.runOnClient(c -> Screenshot.takeScreenshot(c.getMainRenderTarget(), image -> {
            try (image) {
                Path dir = FabricLoader.getInstance().getGameDir().resolve("cv-normal-frames");
                Files.createDirectories(dir);
                image.writeToFile(dir.resolve(name + ".png"));
                System.out.println("CV_FRAME_SAVED " + name + " " + image.getWidth() + "x" + image.getHeight());
                done.complete(null);
            } catch (Exception e) {
                done.completeExceptionally(e);
            }
        }));
        ctx.waitFor(c -> done.isDone(), 100);
        done.join();
    }
    private static void require(boolean okay, String reason) {
        if (!okay) throw new AssertionError(reason);
    }
}
