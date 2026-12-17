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
 * Свои текстуры мечей. Мод рисует их сам (16x16, без чужих ассетов),
 * складывает в папку-ресурспак и подключает его. Выключил модуль -
 * пак отключается и мечи снова ванильные.
 *
 * Тир меча (дерево, камень, железо...) всегда видно по цвету гарды,
 * так что в PvP можно понять, чем бьёт противник.
 */
public class CustomSwordsModule extends Module {

    private static final String PACK_DIR = "ChromaVisuals Swords";
    private static final String PACK_ID = "file/" + PACK_DIR;
    private static final long APPLY_DELAY_MS = 1200;

    private static final String[] STYLES = {"Katana", "Claymore", "Crystal", "Dagger", "Reaper"};
    private static final String[] PALETTES = {"Material", "Black & Gold", "Neon", "Ice", "Blood", "Emerald", "Shadow"};

    private static final String[] MATERIALS = {"wooden", "stone", "iron", "golden", "diamond", "netherite", "copper"};
    private static final int[] MAT_BASE = {0x9a6b3e, 0x9a9a9a, 0xe6e6e6, 0xf8d548, 0x5ce8de, 0x4a4144, 0xe58a5c};
    private static final int[] MAT_DARK = {0x6b4826, 0x5e5e5e, 0x9c9c9c, 0xb8891c, 0x2a9c94, 0x2a2426, 0xa0512e};

    // O контур, B клинок, E кромка, D тёмная сторона, C сердцевина,
    // G гарда, g тень гарды, H рукоять, h обмотка, P навершие
    private static final String[][] DESIGNS = {
            { // Katana
                    ".............OEE",
                    "............OEBE",
                    "...........OEBEO",
                    "..........OEBEO.",
                    ".........OEBEO..",
                    "........OEBEO...",
                    ".......OEBEO....",
                    "......OEBEO.....",
                    "....OOEBEO......",
                    "...OGOBEO.......",
                    "....OGOO........",
                    "...OhOgO........",
                    "..OHO.O.........",
                    ".OhO............",
                    "OPO.............",
                    ".O.............."},
            { // Claymore
                    ".............OO.",
                    "............OEEO",
                    "...........ODBEO",
                    "..........ODBDO.",
                    ".........ODBDO..",
                    "........ODBDO...",
                    ".......ODBDO....",
                    ".O....ODBDO.....",
                    "OGO..ODBDO......",
                    ".OGOODBDO.......",
                    "..OGDBDO........",
                    "...OGDO.........",
                    "..OHOGO.........",
                    ".OHO.OGO........",
                    "OPO...OgO.......",
                    "PO.....O........"},
            { // Crystal
                    ".............OEO",
                    "............OECE",
                    "...........OBCEO",
                    "..........ODCBO.",
                    ".........ODCDO..",
                    "........OECDO...",
                    ".......OBCEO....",
                    "...O..ODCBO.....",
                    "..OGOODCDO......",
                    "...OGOCDO.......",
                    "....OGOO........",
                    "...OHOGO........",
                    "..OHO.OgO.......",
                    ".OHO...O........",
                    "OPO.............",
                    ".O.............."},
            { // Dagger
                    "................",
                    "............OO..",
                    "...........OEEO.",
                    "..........ODBEO.",
                    ".........ODBDO..",
                    "........ODBDO...",
                    "....O..ODBDO....",
                    "...OGOODBDO.....",
                    "....OGDBDO......",
                    ".....OGDO.......",
                    "....OHOGO.......",
                    "...OhO.OgO......",
                    "..OHO...O.......",
                    ".OPO............",
                    "..O.............",
                    "................"},
            { // Reaper
                    "...........OEEEO",
                    "............OEEO",
                    "...........OEBEE",
                    "..........OEBEOO",
                    ".........OEBEO..",
                    "........OEBEO...",
                    ".......OEBEO....",
                    ".....OOEBEO.....",
                    "....OGOBEO......",
                    ".....OGOO.......",
                    "....OHOgO.......",
                    "...OhO.O........",
                    "..OHO...........",
                    ".OhO............",
                    "OPO.............",
                    ".O.............."},
    };

    private final ModeSetting style = register(new ModeSetting(
            "Style", "Shape of the sword", STYLES, 0));
    private final ModeSetting palette = register(new ModeSetting(
            "Palette", "Colors of the blade. Material keeps the usual tier colors", PALETTES, 1));
    private final BooleanSetting tierGuard = register(new BooleanSetting(
            "Tier Color Guard", "Paint the guard in the tier color so you can still tell iron from netherite", true));
    private final BooleanSetting outline = register(new BooleanSetting(
            "Dark Outline", "Thin dark outline around the sword, easier to see on bright backgrounds", true));

    private String appliedKey = "";
    private String pendingKey = null;
    private long pendingAt;
    private String status = "";

    public CustomSwordsModule() {
        super("Custom Swords", "Your own sword textures in hand and in the inventory", Category.VISUALS, false);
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
        return this.style.index() + ":" + this.palette.index() + ":" + this.tierGuard.get() + ":" + this.outline.get();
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
        String[] rows = DESIGNS[Math.max(0, Math.min(DESIGNS.length - 1, this.style.index()))];
        for (int m = 0; m < MATERIALS.length; m++) {
            int[] pal = palette(this.palette.index(), m);
            try (NativeImage img = new NativeImage(16, 16, true)) {
                for (int y = 0; y < 16; y++) {
                    String row = rows[y];
                    for (int x = 0; x < 16; x++) {
                        char ch = row.charAt(x);
                        int rgb = colorOf(ch, pal);
                        if (ch == 'O' && !this.outline.get()) {
                            rgb = -1;
                        }
                        img.setPixel(x, y, rgb < 0 ? 0 : 0xFF000000 | rgb);
                    }
                }
                img.writeToFile(tex.resolve(MATERIALS[m] + "_sword.png"));
            }
            if (m == 3) {
                // золотой меч заодно иконкой пака
                try (NativeImage icon = new NativeImage(16, 16, true)) {
                    for (int y = 0; y < 16; y++) {
                        for (int x = 0; x < 16; x++) {
                            int rgb = colorOf(rows[y].charAt(x), pal);
                            icon.setPixel(x, y, rgb < 0 ? 0 : 0xFF000000 | rgb);
                        }
                    }
                    icon.writeToFile(dir.resolve("pack.png"));
                }
            }
        }
        Files.writeString(dir.resolve("chromavisuals.txt"), key, StandardCharsets.UTF_8);
    }

    private static int colorOf(char ch, int[] pal) {
        return switch (ch) {
            case 'B' -> pal[0];
            case 'E' -> pal[1];
            case 'D' -> pal[2];
            case 'C' -> pal[3];
            case 'G', 'P' -> pal[4];
            case 'g' -> pal[5];
            case 'H' -> pal[6];
            case 'h' -> pal[7];
            case 'O' -> 0x141018;
            default -> -1;
        };
    }

    /** blade, edge, dark, core, guard, guardShade, handle, wrap */
    private int[] palette(int p, int mat) {
        int base = MAT_BASE[mat];
        int dark = MAT_DARK[mat];
        int blade = switch (p) {
            case 1 -> 0x1c1a1f;
            case 2 -> 0xc23cff;
            case 3 -> 0xa8e6ff;
            case 4 -> 0x9c1020;
            case 5 -> 0x1fbf5a;
            case 6 -> 0x2b2540;
            default -> base;
        };
        int edge = switch (p) {
            case 1 -> 0xffcf40;
            case 6 -> 0x8a6cff;
            default -> shade(blade, 1.55f);
        };
        int core = switch (p) {
            case 1 -> 0xffe27a;
            case 2 -> 0xffffff;
            case 6 -> 0xc9b8ff;
            default -> shade(blade, 1.8f);
        };
        int guard;
        if (p == 0) {
            guard = (mat == 2 || mat == 4 || mat == 5) ? 0xd4a640 : shade(dark, 0.9f);
        } else if (this.tierGuard.get()) {
            guard = base;
        } else {
            guard = p == 1 ? 0xe8b628 : shade(blade, 1.3f);
        }
        if (p == 1 && !this.tierGuard.get()) {
            guard = 0xe8b628;
        }
        int handle = p == 1 || p == 6 ? 0x2a2420 : 0x4a2f1c;
        int wrap = p == 1 ? 0xe8b628 : p == 6 ? 0x8a6cff : 0x2c1a0e;
        return new int[]{blade, edge, shade(blade, 0.65f), core, guard, shade(guard, 0.6f), handle, wrap};
    }

    private static int shade(int c, float f) {
        int r = (c >> 16) & 255;
        int g = (c >> 8) & 255;
        int b = c & 255;
        if (f > 1) {
            r = (int) (r + (255 - r) * (f - 1));
            g = (int) (g + (255 - g) * (f - 1));
            b = (int) (b + (255 - b) * (f - 1));
        } else {
            r = (int) (r * f);
            g = (int) (g * f);
            b = (int) (b * f);
        }
        return (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b);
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
