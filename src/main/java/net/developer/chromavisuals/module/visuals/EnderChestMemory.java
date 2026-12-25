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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Type;
import java.nio.file.Path;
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

    /** сервер или мир -> предмет -> количество */
    private Map<String, LinkedHashMap<String, Integer>> memory = new HashMap<>();
    private boolean loaded;
    private String lastSaved = "";
    private boolean dirty;
    private long retryAfter;
    private ContainerScreen currentScreen;
    private int screenTicks;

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

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("enderchest.json");
    }

    private void ensureLoaded() {
        if (this.loaded) {
            return;
        }
        this.loaded = true;
        Map<String, LinkedHashMap<String, Integer>> data = SafeJsonFile.load(file(), s -> GSON.fromJson(s, TYPE));
        if (data != null) {
            Map<String, LinkedHashMap<String, Integer>> clean = new HashMap<>();
            for (var world : data.entrySet()) {
                if (world.getKey() == null || world.getValue() == null) continue;
                LinkedHashMap<String, Integer> contents = new LinkedHashMap<>();
                for (var item : world.getValue().entrySet()) {
                    if (item.getKey() != null && Identifier.tryParse(item.getKey()) != null
                            && item.getValue() != null && item.getValue() > 0) contents.put(item.getKey(), item.getValue());
                }
                clean.put(world.getKey(), contents);
            }
            this.memory = clean;
        }
        this.lastSaved = GSON.toJson(this.memory, TYPE);
    }

    private static String worldKey() {
        Minecraft mc = Minecraft.getInstance();
        ServerData server = mc.getCurrentServer();
        if (server != null) {
            return "server:" + server.ip;
        }
        if (mc.getSingleplayerServer() != null) {
            return "world:" + mc.getSingleplayerServer().getWorldData().getLevelName();
        }
        return null;
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ContainerScreen screen) || mc.player == null) {
            return;
        }
        if (!(screen.getTitle().getContents() instanceof TranslatableContents tc) || !"container.enderchest".equals(tc.getKey())) {
            return;
        }
        String key = worldKey();
        if (key == null) {
            return;
        }
        this.ensureLoaded();
        Container container = screen.getMenu().getContainer();
        LinkedHashMap<String, Integer> items = new LinkedHashMap<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty()) {
                items.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getCount(), Integer::sum);
            }
        }
        if (!items.equals(this.memory.get(key))) {
            this.memory.put(key, items);
            this.dirty = true;
        }
        this.flush();
    }

    private void flush() {
        if (!this.dirty || this.retryAfter != 0 && System.nanoTime() - this.retryAfter < 0) return;
        String json = GSON.toJson(this.memory, TYPE);
        if (json.equals(this.lastSaved) || SafeJsonFile.write(file(), json)) {
            this.lastSaved = json;
            this.dirty = false;
            this.retryAfter = 0;
        } else {
            this.retryAfter = System.nanoTime() + 5_000_000_000L;
        }
    }

    void stop() {
        this.currentScreen = null;
        this.screenTicks = 0;
        this.retryAfter = 0;
        this.flush();
    }

    private void appendTooltip(List<Component> lines) {
        String key = worldKey();
        if (key == null) {
            return;
        }
        this.ensureLoaded();
        Map<String, Integer> items = this.memory.get(key);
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
