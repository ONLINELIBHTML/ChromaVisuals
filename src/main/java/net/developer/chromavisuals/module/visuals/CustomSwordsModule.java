package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * Свои текстуры мечей. Мод рисует их сам (32x32, см. SwordArt, без чужих ассетов),
 * складывает в папку-ресурспак и подключает его. Выключил модуль -
 * пак отключается и мечи снова ванильные.
 *
 * Тир меча (дерево, камень, железо...) видно по цвету навершия,
 * так что в PvP можно понять, чем бьёт противник.
 */
public class CustomSwordsModule extends Module {

    private static final String PACK_DIR = "ChromaVisuals Swords";
    private static final String PACK_ID = "file/" + PACK_DIR;
    private static final long APPLY_DELAY = 1_200_000_000L;
    private static final long RETRY_DELAY = 5_000_000_000L;

    private final ModeSetting style = register(new ModeSetting(
            "Style", "Shape of the sword", SwordArt.STYLES, 0));
    private final ModeSetting palette = register(new ModeSetting(
            "Palette", "Colors of the blade. Material keeps the usual tier colors", SwordArt.PALETTES, 1));
    private final BooleanSetting tierGuard = register(new BooleanSetting(
            "Tier Color Pommel", "Paint the pommel in the tier color so you can still tell iron from netherite", true));
    private final ModeSetting diamondStyle = register(new ModeSetting(
            "Diamond Sword", "Own shape for the diamond sword, or the same as Style", withSame(SwordArt.STYLES), 0));
    private final ModeSetting diamondPalette = register(new ModeSetting(
            "Diamond Colors", "Own colors for the diamond sword, or the same as Palette", withSame(SwordArt.PALETTES), 0));
    private final ModeSetting netheriteStyle = register(new ModeSetting(
            "Netherite Sword", "Own shape for the netherite sword, or the same as Style", withSame(SwordArt.STYLES), 0));
    private final ModeSetting netheritePalette = register(new ModeSetting(
            "Netherite Colors", "Own colors for the netherite sword, or the same as Palette", withSame(SwordArt.PALETTES), 0));
    private final ModeSetting resolution = register(new ModeSetting(
            "Resolution", "Texture size. 64 and 128 are smoother, 32 is closest to vanilla pixels", new String[]{"32x", "64x", "128x"}, 0));
    private final BooleanSetting ribbon = register(new BooleanSetting(
            "Katana Ribbon", "Colored ribbon wrapped around the katana blade near the guard", true));
    private final BooleanSetting outline = register(new BooleanSetting(
            "Outline", "Thin dark outline around the sword, easier to see on bright backgrounds", true));

    private String appliedKey = "";
    private String pendingKey = null;
    private long pendingAt;
    private String status = "";
    private long generation;
    private boolean applying, startupChecked;

    public CustomSwordsModule() {
        super("Custom Swords", "Your own sword textures in hand and in the inventory", Category.VISUALS, false);
        // Reconcile our generated pack after a crash or a config change while Minecraft was closed.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (startupChecked || mc.options == null || mc.getResourcePackRepository() == null) return;
            startupChecked = true;
            if (!isEnabled()) removePack(mc, true);
        });
    }

    /** Настройки для экрана выбора меча. target: 0 все мечи, 1 алмазный, 2 незеритовый. */
    public ModeSetting styleSetting(int target) {
        return target == 1 ? this.diamondStyle : target == 2 ? this.netheriteStyle : this.style;
    }

    public ModeSetting paletteSetting(int target) {
        return target == 1 ? this.diamondPalette : target == 2 ? this.netheritePalette : this.palette;
    }

    public boolean tierColorPommel() {
        return this.tierGuard.get();
    }

    public boolean outlineOn() {
        return this.outline.get();
    }

    public boolean ribbonOn() {
        return this.ribbon.get();
    }

    public String status() {
        return this.status;
    }

    @Override
    protected void onEnable() {
        generation++;
        applying = false;
        appliedKey = "";
        pendingKey = null;
        status = "";
    }

    @Override
    protected void onDisable() {
        generation++;
        applying = false;
        pendingKey = null;
        appliedKey = "";
        status = "";
        removePack(Minecraft.getInstance(), true);
    }

    @Override
    public void onClientStopping() {
        generation++;
        applying = false;
        // Persist the unselected pack without starting a resource reload while the client closes.
        removePack(Minecraft.getInstance(), false);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (applying || mc.options == null || mc.screen instanceof net.developer.chromavisuals.client.gui.SwordPickerScreen) {
            return;
        }
        String key = key();
        if (key.equals(appliedKey)) {
            pendingKey = null;
            return;
        }
        long now = System.nanoTime();
        if (!key.equals(pendingKey)) {
            pendingKey = key;
            pendingAt = appliedKey.isEmpty() ? now : now + APPLY_DELAY;
            return;
        }
        if (now - pendingAt < 0) return;

        pendingKey = null;
        applying = true;
        long job = ++generation;
        apply(mc, key, job);
    }

    private String key() {
        return "2:" + this.style.index() + ":" + this.palette.index() + ":" + this.tierGuard.get() + ":" + this.outline.get() + ":" + this.ribbon.get() + ":" + this.resolution.index()
                + ":" + this.diamondStyle.index() + ":" + this.diamondPalette.index() + ":" + this.netheriteStyle.index() + ":" + this.netheritePalette.index();
    }

    private boolean filesMatch(Path dir, String key) {
        try {
            if (!Files.isRegularFile(dir.resolve("pack.mcmeta"))
                    || !key.equals(Files.readString(dir.resolve("chromavisuals.txt"), StandardCharsets.UTF_8).trim())) return false;
            Path textures = dir.resolve("assets/minecraft/textures/item");
            for (String material : SwordArt.MATERIALS) {
                if (!Files.isRegularFile(textures.resolve(material + "_sword.png"))) return false;
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void apply(Minecraft mc, String key, long job) {
        try {
            Path dir = mc.getResourcePackDirectory().resolve(PACK_DIR);
            if (!filesMatch(dir, key)) writePack(dir, key);
            status = "Reloading textures...";
            setPackSelected(mc, true, true).whenComplete((unused, failure) -> mc.execute(() -> {
                if (job != generation || !isEnabled()) return;
                if (failure == null) {
                    appliedKey = key;
                    applying = false;
                    status = "Active";
                } else {
                    retry(job, key, "Could not reload the sword pack: " + failure.getMessage());
                }
            }));
        } catch (IOException | RuntimeException e) {
            retry(job, key, "Could not apply the sword pack: " + e.getMessage());
        }
    }

    private void retry(long job, String key, String error) {
        if (job != generation || !isEnabled()) return;
        applying = false;
        status = error;
        pendingKey = key;
        pendingAt = System.nanoTime() + RETRY_DELAY;
    }

    private void removePack(Minecraft mc, boolean reload) {
        if (mc.options == null || mc.getResourcePackRepository() == null) return;
        try {
            long job = generation;
            CompletableFuture<Void> result = setPackSelected(mc, false, reload);
            if (reload) result.whenComplete((unused, failure) -> {
                if (failure != null) mc.execute(() -> {
                    if (job == generation && !isEnabled()) status = "Could not reload after removing the sword pack";
                });
            });
        } catch (RuntimeException e) {
            status = "Could not remove the sword pack: " + e.getMessage();
        }
    }

    private void writePack(Path dir, String key) throws IOException {
        Path tex = dir.resolve("assets/minecraft/textures/item");
        Files.createDirectories(tex);
        // Invalidate the old stamp before changing textures. A partial write must never count as complete.
        Files.deleteIfExists(dir.resolve("chromavisuals.txt"));
        Files.writeString(dir.resolve("pack.mcmeta"),
                "{\n  \"pack\": {\n    \"description\": \"Swords drawn by ChromaVisuals\",\n"
                        + "    \"min_format\": 84,\n    \"max_format\": 999\n  }\n}\n", StandardCharsets.UTF_8);
        int baseStyle = this.style.index();
        int basePal = Math.max(0, Math.min(SwordArt.PALETTES.length - 1, this.palette.index()));
        int res = 32 << Math.max(0, Math.min(2, this.resolution.index()));
        for (int m = 0; m < SwordArt.MATERIALS.length; m++) {
            int styleIdx = baseStyle;
            int pal = basePal;
            if (m == 4) {
                styleIdx = this.diamondStyle.index() > 0 ? this.diamondStyle.index() - 1 : styleIdx;
                pal = this.diamondPalette.index() > 0 ? this.diamondPalette.index() - 1 : pal;
            } else if (m == 5) {
                styleIdx = this.netheriteStyle.index() > 0 ? this.netheriteStyle.index() - 1 : styleIdx;
                pal = this.netheritePalette.index() > 0 ? this.netheritePalette.index() - 1 : pal;
            }
            int st = SwordArt.styleId(styleIdx);
            int[] px = SwordArt.render(st, pal, m, this.tierGuard.get(), this.outline.get(), this.ribbon.get(), res);
            writePng(px, res, tex.resolve(SwordArt.MATERIALS[m] + "_sword.png"));
            if (m == 4) {
                writePng(px, res, dir.resolve("pack.png"));
            }
        }
        Files.writeString(dir.resolve("chromavisuals.txt"), key, StandardCharsets.UTF_8);
    }

    private static String[] withSame(String[] names) {
        String[] out = new String[names.length + 1];
        out[0] = "Same";
        System.arraycopy(names, 0, out, 1, names.length);
        return out;
    }

    private static void writePng(int[] argb, int n, Path file) throws IOException {
        try (NativeImage img = new NativeImage(n, n, true)) {
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    img.setPixel(x, y, argb[y * n + x]);
                }
            }
            img.writeToFile(file);
        }
    }

    /** Update only our generated pack, leaving every other resource pack in its original order. */
    private CompletableFuture<Void> setPackSelected(Minecraft mc, boolean on, boolean reload) {
        PackRepository repo = mc.getResourcePackRepository();
        if (on) repo.reload();
        List<String> ids = new ArrayList<>(repo.getSelectedIds());
        boolean has = ids.contains(PACK_ID);
        if (on) {
            if (!repo.isAvailable(PACK_ID)) throw new IllegalStateException("The game did not pick up the pack folder");
            ids.remove(PACK_ID);
            ids.add(PACK_ID);
        } else if (!has) {
            return CompletableFuture.completedFuture(null);
        } else {
            ids.remove(PACK_ID);
        }
        repo.setSelected(ids);
        mc.options.updateResourcePacks(repo);
        mc.options.save();
        return reload ? mc.reloadResourcePacks() : CompletableFuture.completedFuture(null);
    }
}
