package net.developer.chromavisuals.qa;

import java.nio.file.Files;
import java.nio.file.Path;

import net.developer.chromavisuals.BuildInfo;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.gui.MyModMenuScreen;
import net.developer.chromavisuals.client.mixin.ItemStackRenderStateAccessor;
import net.developer.chromavisuals.client.mixin.LayerRenderStateAccessor;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.lwjgl.glfw.GLFW;

/** Official Fabric dev-client smoke, only compiled when the QA source set is enabled. */
public final class ChromaClientSmoke implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        context.waitTicks(5);
        context.runOnClient(client -> {
            FabricLoader loader = FabricLoader.getInstance();
            String mcVersion = loader.getModContainer("minecraft").orElseThrow()
                    .getMetadata().getVersion().getFriendlyString();
            require("26.1.2".equals(mcVersion), "unexpected Minecraft version: " + mcVersion);
            require(loader.isModLoaded("chromavisuals"), "missing mod");
            require(!"dev".equals(BuildInfo.VERSION), "missing version metadata");
            require(ModuleManager.all().size() >= 50, "client module registration incomplete");
            require(ItemStackRenderStateAccessor.class.isAssignableFrom(ItemStackRenderState.class),
                    "item render state accessor not applied");
            require(LayerRenderStateAccessor.class.isAssignableFrom(ItemStackRenderState.LayerRenderState.class),
                    "item render layer accessor not applied");
            System.out.println("CV_SMOKE_CLIENT_INFO minecraft=" + mcVersion + " mod="
                    + BuildInfo.VERSION + " modules=" + ModuleManager.all().size());
        });
        screenshot(context, "cv-title");
        marker("TITLE");

        // Fabric's own disposable integrated world, never a public server.
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            context.waitFor(client -> client.level != null && client.player != null && client.screen == null, 300);
            context.waitTicks(20);
            screenshot(context, "cv-world");
            marker("WORLD");

            // Exercise the actual registered keyboard binding, not a synthetic setScreen().
            context.getInput().pressKey(GLFW.GLFW_KEY_J);
            context.waitForScreen(MyModMenuScreen.class);
            context.waitTicks(5);
            screenshot(context, "cv-menu");
            marker("J_MENU");

            context.getInput().pressKey(GLFW.GLFW_KEY_J);
            context.waitFor(client -> client.screen == null, 100);
            context.waitTicks(5);
            marker("J_CLOSE");
        }
        context.waitFor(client -> client.level == null && client.player == null, 200);
        context.waitTicks(5);
        marker("DISCONNECT");
    }

    private static void screenshot(ClientGameTestContext context, String name) {
        Path path = context.takeScreenshot(name);
        try {
            require(Files.isRegularFile(path) && Files.size(path) > 0, "empty screenshot: " + path);
        } catch (java.io.IOException error) {
            throw new AssertionError("could not verify screenshot: " + path, error);
        }
        System.out.println("CV_SMOKE_SCREENSHOT " + name + "=" + path.toAbsolutePath());
    }

    private static void marker(String name) {
        System.out.println("CV_SMOKE_" + name + "_PASS");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
