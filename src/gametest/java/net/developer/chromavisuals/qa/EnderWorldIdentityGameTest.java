package net.developer.chromavisuals.qa;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.module.visuals.ShulkerPreviewModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.phys.BlockHitResult;
import org.lwjgl.glfw.GLFW;

/** Only on a fresh disposable GitHub runner; two local Fabric worlds, no EULA/server/account. */
public final class EnderWorldIdentityGameTest implements FabricClientGameTest {
    private static final String NAME = "Chroma same-name QA";
    private static final String LEGACY = "{\"world:" + NAME + "\":{\"minecraft:emerald\":99},\"server:unused.invalid\":{\"minecraft:coal\":4}}";
    private static final BlockPos CHEST = new BlockPos(0, 100, 2);

    @Override
    public void runTest(ClientGameTestContext c) {
        try {
            exercise(c);
        } catch (Exception e) {
            throw new AssertionError("ender chest fixture failed", e);
        }
    }

    private static void exercise(ClientGameTestContext c) throws Exception {
        c.waitForScreen(TitleScreen.class);
        require("26.1.2".equals(FabricLoader.getInstance().getModContainer("minecraft").orElseThrow()
                .getMetadata().getVersion().getFriendlyString()), "unexpected MC version");
        require("1.0.0-beta.16-rc.4".equals(net.developer.chromavisuals.BuildInfo.VERSION), "wrong candidate");
        Path legacy = FabricLoader.getInstance().getConfigDir().resolve("chromavisuals/enderchest.json");
        Files.createDirectories(legacy.getParent());
        Files.writeString(legacy, LEGACY, StandardOpenOption.CREATE_NEW);
        c.runOnClient(mc -> ShulkerPreviewModule.INSTANCE.setEnabled(true));
        TestWorldSave a, b;
        try (var world = c.worldBuilder().adjustSettings(ui -> ui.setName(NAME)).create()) {
            a = world.getWorldSave();
            fresh(c, world, a);
            capture(c, world, "diamond", Items.DIAMOND, 7);
            require(Files.isRegularFile(sidecar(a)), "A sidecar missing");
            mark("A_CAPTURE");
        }
        byte[] aBytes = Files.readAllBytes(sidecar(a));
        try (var world = c.worldBuilder().adjustSettings(ui -> ui.setName(NAME)).create()) {
            b = world.getWorldSave();
            require(!a.getSaveDirectory().toRealPath().equals(b.getSaveDirectory().toRealPath()), "same filesystem world");
            fresh(c, world, b);
            require(!tooltip(c).contains(line(c, Items.DIAMOND, 7)), "A leaked into B");
            mark("SAME_NAME_EMPTY_B");
            capture(c, world, "apple", Items.APPLE, 3);
            require(Files.isRegularFile(sidecar(b)) && java.util.Arrays.equals(aBytes, Files.readAllBytes(sidecar(a))), "B changed A");
            mark("B_CAPTURE");
        }
        try (var world = a.open()) {
            world.getClientLevel().waitForChunksRender();
            require(tooltip(c).contains(line(c, Items.DIAMOND, 7)) && !tooltip(c).contains(line(c, Items.APPLE, 3)),
                    "A failed reload: "+tooltip(c));
            mark("REOPEN_A");
        }
        try (var world = b.open()) {
            world.getClientLevel().waitForChunksRender();
            require(tooltip(c).contains(line(c, Items.APPLE, 3)) && !tooltip(c).contains(line(c, Items.DIAMOND, 7)),
                    "B failed reload: "+tooltip(c));
            mark("REOPEN_B");
        }
        require(LEGACY.equals(Files.readString(legacy)), "legacy file changed");
        mark("LEGACY_BYTE_IDENTICAL");
    }

    private static void fresh(ClientGameTestContext c, TestSingleplayerContext world, TestWorldSave handle) {
        world.getClientLevel().waitForChunksRender();
        require(NAME.equals(world.getServer().computeOnServer(s -> s.getWorldData().getLevelName())), "display name mismatch");
        c.waitFor(mc -> mc.player != null && mc.level != null && mc.screen == null, 180);
        var lines = tooltip(c);
        require(lines.contains(Translations.description("Open your ender chest once to remember it")), "not fresh: "+lines);
        require(!Files.exists(sidecar(handle)), "hover created a file");
    }

    private static Path sidecar(TestWorldSave save) {
        return save.getSaveDirectory().resolve("chromavisuals-enderchest-v1.json");
    }

    private static void capture(ClientGameTestContext c, TestSingleplayerContext w, String id, Item item, int count) {
        var server = w.getServer();
        server.runCommand("gamemode survival @a");
        server.runCommand("fill -3 99 -3 3 99 4 minecraft:stone");
        server.runCommand("fill -3 100 -3 3 104 4 minecraft:air");
        server.runCommand("setblock 0 100 2 minecraft:ender_chest");
        server.runCommand("item replace entity @p enderchest.0 with minecraft:" + id + " " + count);
        server.runCommand("tp @a 0.5 100 0.5 0 33");
        c.waitFor(mc -> mc.player != null && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(CHEST), 180);
        c.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        c.waitForScreen(ContainerScreen.class);
        c.waitFor(mc -> ((ContainerScreen)mc.screen).getMenu().getContainer().getItem(0).is(item)
                && ((ContainerScreen)mc.screen).getMenu().getContainer().getItem(0).getCount() == count, 120);
        c.waitTicks(4);
        c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        c.waitFor(mc -> mc.screen == null, 120);
        require(tooltip(c).contains(line(c, item, count)), "missing captured stack: "+tooltip(c));
    }

    private static List<String> tooltip(ClientGameTestContext c) {
        return c.computeOnClient(mc -> new ItemStack(Items.ENDER_CHEST)
                .getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL)
                .stream().map(Component::getString).toList());
    }
    private static String line(ClientGameTestContext c, Item item, int count) {
        return c.computeOnClient(mc -> "  " + new ItemStack(item).getHoverName().getString() + " x" + count);
    }
    private static void mark(String stage) { System.out.println("CV_WORLD_ID_" + stage + "_PASS"); }
    private static void require(boolean condition, String msg) { if (!condition) throw new AssertionError(msg); }
}
