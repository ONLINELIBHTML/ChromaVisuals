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
    private static final long APPLY_DELAY_MS = 1200;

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

    public CustomSwordsModule() {
        super("Custom Swords", "Your own sword textures in hand and in the inventory", Category.VISUALS, false);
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
        this.appliedKey = "";
        this.pendingKey = null;
    }

    @Override
    protected void onDisable() {
        this.pendingKey = null;
        this.appliedKey = "";
        // onTick больше не придёт, снимаем пак сразу
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null && (mc.level != null || mc.screen != null)) {
            setPackSelected(mc, false);
        }
        this.status = "";
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof net.developer.chromavisuals.client.gui.SwordPickerScreen) {
            // пока выбирают меч, ресурсы не перезагружаем: всё применится после закрытия экрана
            return;
        }
        String key = key();
        if (key.equals(this.appliedKey)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!key.equals(this.pendingKey)) {
            this.pendingKey = key;
            // первый запуск без задержки, при смене настроек ждём, пока пользователь доклацает
            this.pendingAt = this.appliedKey.isEmpty() ? now : now + APPLY_DELAY_MS;
            return;
        }
        if (now < this.pendingAt) {
            return;
        }
        this.appliedKey = key;
        this.pendingKey = null;
        apply(mc, key);
    }

    private String key() {
        return this.style.index() + ":" + this.palette.index() + ":" + this.tierGuard.get() + ":" + this.outline.get() + ":" + this.ribbon.get() + ":" + this.resolution.index()
                + ":" + this.diamondStyle.index() + ":" + this.diamondPalette.index() + ":" + this.netheriteStyle.index() + ":" + this.netheritePalette.index();
    }

    private void apply(Minecraft mc, String key) {
        Path dir = mc.getResourcePackDirectory().resolve(PACK_DIR);
        Path stamp = dir.resolve("chromavisuals.txt");
        boolean sameFiles = false;
        try {
            sameFiles = Files.exists(stamp) && key.equals(Files.readString(stamp, StandardCharsets.UTF_8).trim());
        } catch (IOException ignored) {
        }
        boolean selected = mc.getResourcePackRepository().getSelectedIds().contains(PACK_ID);
        if (sameFiles && selected) {
            this.status = "Active";
            return;
        }
        try {
            writePack(dir, key);
        } catch (IOException e) {
            this.status = "Could not write the pack: " + e.getMessage();
            return;
        }
        setPackSelected(mc, true);
        this.status = "Active";
    }

    private void writePack(Path dir, String key) throws IOException {
        Path tex = dir.resolve("assets/minecraft/textures/item");
        Files.createDirectories(tex);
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

    /** Подключить или убрать пак и перезагрузить ресурсы (как F3+T). */
    private void setPackSelected(Minecraft mc, boolean on) {
        PackRepository repo = mc.getResourcePackRepository();
        repo.reload();
        List<String> ids = new ArrayList<>(repo.getSelectedIds());
        boolean has = ids.contains(PACK_ID);
        if (on) {
            ids.remove(PACK_ID);
            // в конец списка = самый верхний приоритет
            ids.add(PACK_ID);
        } else if (!has) {
            return;
        } else {
            ids.remove(PACK_ID);
        }
        if (on && !repo.isAvailable(PACK_ID)) {
            this.status = "The game did not pick up the pack folder";
            return;
        }
        repo.setSelected(ids);
        mc.options.updateResourcePacks(repo);
        mc.options.save();
        mc.reloadResourcePacks();
    }
}
