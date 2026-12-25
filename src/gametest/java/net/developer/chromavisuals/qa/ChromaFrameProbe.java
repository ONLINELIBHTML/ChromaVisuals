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
        // Isolated experiment only. Verify the exact installed API and register this private mod
        // pipeline before any world frame; do not replace or assign a vanilla/shared pipeline.
        ctx.runOnClient(c -> {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Class<?> key = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
                Object instance = api.getMethod("getInstance").invoke(null);
                int revision = (int) api.getMethod("getMinorApiRevision").invoke(instance);
                require(revision >= 3, "Iris public mapping API revision too old: " + revision);
                var pipeline = net.developer.chromavisuals.client.render.WorldDraw.glowType().pipeline();
                require(pipeline.getVertexFormat() == com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR,
                    "sky geometry has changed");
                Object program = key.getField("SKY_BASIC").get(null);
                api.getMethod("assignPipeline", com.mojang.blaze3d.pipeline.RenderPipeline.class, key)
                    .invoke(instance, pipeline, program);
                System.out.println("CV_FRAME_PUBLIC_IRIS_MAPPING revision=" + revision + " program=" + program);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("exact installed public Iris mapping unavailable", e);
            }
        });
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            ctx.waitFor(c -> c.player != null && c.screen == null, 300);
            ctx.runOnClient(c -> {
                boolean active = "iris-active".equals(System.getenv("CV_COMPAT_PROFILE"));
                require(IrisCompat.shaderActive() == active, "unexpected active shader state");
                for (String id : new String[]{"minecraft","chromavisuals","iris","sodium"})
                    System.out.println("CV_FRAME_VERSION " + id + "=" + FabricLoader.getInstance()
                        .getModContainer(id).orElseThrow().getMetadata().getVersion().getFriendlyString());
                System.out.println("CV_FRAME_SHADER_ACTIVE " + active);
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
            ctx.runOnClient(c -> {
                set(CustomSkyModule.INSTANCE, "Night Horizon Glow", "false");
                set(CustomSkyModule.INSTANCE, "Aurora", "true");
            });
            ctx.waitTicks(12);
            frame(ctx, "sky-aurora");
            ctx.runOnClient(c -> CustomSkyModule.INSTANCE.setEnabled(false));
            ctx.waitTicks(12);
            frame(ctx, "sky-restored");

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
        }
        System.out.println("CV_FRAME_PROBE_FINISHED");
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
