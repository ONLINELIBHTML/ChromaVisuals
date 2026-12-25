package net.developer.chromavisuals.module.visuals;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

import java.lang.reflect.Type;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Часть Shulker Preview: запоминает содержимое эндер-сундука и показывает его
 * в подсказке к эндер-сундуку. Работает, пока включён Shulker Preview.
 */
public final class EnderChestMemory {

    private static EnderChestMemory instance;

    private static final Gson GSON = new Gson();
    private static final Type TYPE = new TypeToken<HashMap<String, LinkedHashMap<String, Integer>>>() { }.getType();
    private static final int MAX_LINES = 8;

    // Multiplayer retains the historical file and server:<address> keys.
    private Store multiplayer;
    // Do not retain the integrated server across disconnect, even if the folder is later reused.
    private IntegratedServer localSession;
    private Store local;
    private record Target(Store store, String key) { }

    private EnderChestMemory() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            if (ShulkerPreviewModule.enderChestOn() && stack.is(Items.ENDER_CHEST)) {
                this.appendTooltip(lines);
            }
        });
    }

    /** Подключает подсказку эндер-сундука (один раз). */
    static EnderChestMemory get() {
        if (instance == null) {
            instance = new EnderChestMemory();
        }
        return instance;
    }

    /** Only first-hand captures can create a local sidecar; legacy world:<name> is ambiguous. */
    private Target target(Minecraft mc) {
        ServerData server = mc.getCurrentServer();
        if (server != null) {
            if (multiplayer == null) {
                Path config = FabricLoader.getInstance().getConfigDir().resolve("chromavisuals");
                multiplayer = new Store(config.resolve("enderchest.json"), false);
            }
            return new Target(multiplayer, "server:" + server.ip);
        }
        var integrated = mc.getSingleplayerServer();
        if (integrated == null || mc.player == null) return null;
        if (integrated != localSession) {
            Path root = integrated.getWorldPath(LevelResource.ROOT).normalize();
            local = Store.atSaveRoot(root);
            localSession = integrated;
        }
        return new Target(local, "player:" + mc.player.getUUID());
    }

    static final class Store {
        final Path file;
        final boolean local;
        final Map<String, LinkedHashMap<String, Integer>> memory = new HashMap<>();
        boolean loaded, dirty, blocked;
        String lastSaved = "";
        long retryAfter;

        Store(Path file, boolean local) {
            this.file = file;
            this.local = local;
        }

        static Store atSaveRoot(Path root) {
            return new Store(root.resolve("chromavisuals-enderchest-v1.json"), true);
        }

        Map<String, Integer> snapshot(String key) {
            ensureLoaded();
            return memory.get(key);
        }

        void capture(String key, LinkedHashMap<String, Integer> items) {
            ensureLoaded();
            if (blocked) return;
            if (!items.equals(memory.get(key))) {
                memory.put(key, items);
                dirty = true;
            }
            flush();
        }

        // Imported saves may contain links. Never follow a link for a local sidecar or its siblings.
        boolean safePath() {
            if (!local) return true;
            for (String suffix : new String[]{"", ".bak", ".tmp", ".bak.tmp", ".corrupt"}) {
                if (Files.isSymbolicLink(file.resolveSibling(file.getFileName() + suffix))) return false;
            }
            return true;
        }

        void ensureLoaded() {
            if (loaded) return;
            loaded = true;
            if (!safePath()) { blocked = true; return; }
            Map<String, LinkedHashMap<String, Integer>> data = SafeJsonFile.load(file, s -> GSON.fromJson(s, TYPE));
            if (data != null) {
                for (var world : data.entrySet()) {
                    if (world.getKey() == null || world.getValue() == null) continue;
                    LinkedHashMap<String, Integer> contents = new LinkedHashMap<>();
                    for (var item : world.getValue().entrySet()) {
                        if (item.getKey() != null && Identifier.tryParse(item.getKey()) != null
                                && item.getValue() != null && item.getValue() > 0) contents.put(item.getKey(), item.getValue());
                    }
                    memory.put(world.getKey(), contents);
                }
            }
            lastSaved = GSON.toJson(memory, TYPE);
        }

        void flush() {
            if (!dirty || retryAfter != 0 && System.nanoTime() - retryAfter < 0) return;
            String json = GSON.toJson(memory, TYPE);
            if (json.equals(lastSaved) || (safePath() && SafeJsonFile.write(file, json))) {
                lastSaved = json;
                dirty = false;
                retryAfter = 0;
            } else {
                retryAfter = System.nanoTime() + 5_000_000_000L;
            }
        }
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ContainerScreen screen) || mc.player == null) {
            return;
        }
        if (!(screen.getTitle().getContents() instanceof TranslatableContents tc) || !"container.enderchest".equals(tc.getKey())) {
            return;
        }
        Target target = target(mc);
        if (target == null) return;
        Container container = screen.getMenu().getContainer();
        LinkedHashMap<String, Integer> items = new LinkedHashMap<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty()) {
                items.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
            }
        }
        target.store().capture(target.key(), items);
    }

    void stop() {
        if (multiplayer != null && multiplayer.dirty) {
            multiplayer.retryAfter = 0;
            multiplayer.flush();
        }
        if (local != null) {
            local.retryAfter = 0;
            local.flush();
        }
        localSession = null;
        local = null;
    }

    private void appendTooltip(List<Component> lines) {
        Target target = target(Minecraft.getInstance());
        if (target == null) return;
        Map<String, Integer> items = target.store().snapshot(target.key());
        if (items == null) {
            lines.add(Component.literal(Translations.description("Open your ender chest once to remember it")).withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        if (items.isEmpty()) {
            lines.add(Component.literal(Translations.description("Ender chest is empty")).withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.literal(Translations.description("In your ender chest:")).withStyle(ChatFormatting.DARK_PURPLE));
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(items.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        int shown = 0;
        for (Map.Entry<String, Integer> e : sorted) {
            if (shown >= MAX_LINES) {
                lines.add(Component.literal("  +" + (sorted.size() - shown) + " " + Translations.description("more")).withStyle(ChatFormatting.DARK_GRAY));
                break;
            }
            Identifier id = Identifier.tryParse(e.getKey());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
            String name = item == null ? e.getKey() : new ItemStack(item).getHoverName().getString();
            lines.add(Component.literal("  " + name + " x" + e.getValue()).withStyle(ChatFormatting.GRAY));
            shown++;
        }
    }
}
