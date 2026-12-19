package net.developer.chromavisuals.module.assist;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.ModuleManager;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.config.HudLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Панели информационного HUD. Каждая информационная функция выбирает, где показываться:
 * сама по себе ("Standalone" - отдельная перетаскиваемая панель) или в одной из общих групп
 * ("Group 1...4" - функции с одной группой выстраиваются столбиком в одной панели).
 * Положение каждой панели запоминается и меняется перетаскиванием в режиме редактирования HUD
 * (откройте чат).
 */
public final class HudPanels {

    private static final int LINE_H = 11;

    private static final Map<String, Panel> PANELS = new LinkedHashMap<>();
    private static int standaloneCounter;

    private HudPanels() {
    }

    public static final class Panel implements HudDraggable {
        final String id;
        String label;
        final List<String> lines = new ArrayList<>();
        final List<Integer> colors = new ArrayList<>();
        final List<String> shownLines = new ArrayList<>();
        final List<Integer> shownColors = new ArrayList<>();
        final List<AssistModule> owners = new ArrayList<>();
        final List<AssistModule> shownOwners = new ArrayList<>();
        int width;
        int height;
        boolean active;
        final int defaultX;
        final int defaultY;

        Panel(String id, String label, int defaultX, int defaultY) {
            this.id = id;
            this.label = label;
            this.defaultX = defaultX;
            this.defaultY = defaultY;
        }

        @Override
        public String hudLabel() {
            return this.label;
        }

        @Override
        public String hudId() {
            return this.id;
        }

        @Override
        public int hudX() {
            return HudLayout.get(this.id, this.defaultX, this.defaultY)[0];
        }

        @Override
        public int hudY() {
            return HudLayout.get(this.id, this.defaultX, this.defaultY)[1];
        }

        @Override
        public int hudWidth() {
            return this.width;
        }

        @Override
        public int hudHeight() {
            return this.height;
        }

        @Override
        public void setHudPosition(int x, int y) {
            HudLayout.set(this.id, x, y);
        }

        @Override
        public int hudDrawX() {
            int screenW = Minecraft.getInstance().getWindow().getGuiScaledWidth();
            return Math.max(0, Math.min(Math.max(0, screenW - Math.round(this.width * this.hudScale())), this.hudX()));
        }

        @Override
        public int hudDrawY() {
            int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();
            return Math.max(0, Math.min(Math.max(0, screenH - Math.round(this.height * this.hudScale())), this.hudY()));
        }
    }

    private static Panel panelFor(AssistModule module) {
        int group = module.group();

        if (group == 0) {
            String key = "module:" + module.name();
            Panel existing = PANELS.get(key);

            if (existing == null) {
                int slot = standaloneCounter++;
                existing = new Panel(key, module.name(), 6 + 160 * (slot % 3), 190 + 28 * (slot / 3));
                PANELS.put(key, existing);
            }

            return existing;
        }

        String key = "group:" + group;
        Panel existing = PANELS.get(key);

        if (existing == null) {
            existing = new Panel(key, "Info group " + group, 6 + 190 * (group - 1), 6);
            PANELS.put(key, existing);
        }

        return existing;
    }

    /** Панели, у которых сейчас есть строки (их можно перетаскивать). */
    public static List<HudDraggable> draggables() {
        List<HudDraggable> list = new ArrayList<>();

        for (Panel panel : PANELS.values()) {
            if (panel.active) {
                list.add(panel);
            }
        }

        return list;
    }

    /** true, если это общая панель группы (а не панель одной функции). */
    public static boolean isGroup(HudDraggable element) {
        return element instanceof Panel panel && panel.id.startsWith("group:");
    }

    /** Номер группы панели (1-4) или 0 для отдельной панели. */
    public static int groupOf(HudDraggable element) {
        if (element instanceof Panel panel && panel.id.startsWith("group:")) {
            try {
                return Integer.parseInt(panel.id.substring(6));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    /** Функция, чья строка находится под курсором (экранные координаты), или null. */
    public static AssistModule ownerAt(HudDraggable element, int mouseX, int mouseY) {
        if (!(element instanceof Panel panel) || panel.shownOwners.isEmpty()) {
            return null;
        }
        if (!panel.id.startsWith("group:")) {
            return panel.shownOwners.get(0);
        }
        int lineH = HudStyle.style() == HudStyle.GLASS ? LINE_H + 1 : LINE_H;
        float local = (mouseY - panel.hudDrawY()) / Math.max(0.1f, panel.hudScale()) - HudStyle.padY();
        int index = (int) Math.floor(local / lineH);
        index = Math.max(0, Math.min(panel.shownOwners.size() - 1, index));
        return panel.shownOwners.get(index);
    }

    /** Экранный прямоугольник строки функции в панели: {y, h} или null. */
    public static int[] lineBounds(HudDraggable element, AssistModule owner) {
        if (!(element instanceof Panel panel)) {
            return null;
        }
        int lineH = HudStyle.style() == HudStyle.GLASS ? LINE_H + 1 : LINE_H;
        int first = panel.shownOwners.indexOf(owner);
        int last = panel.shownOwners.lastIndexOf(owner);
        if (first < 0) {
            return null;
        }
        float scale = panel.hudScale();
        int y = panel.hudDrawY() + Math.round((HudStyle.padY() + first * lineH) * scale);
        int h = Math.round((last - first + 1) * lineH * scale);
        return new int[]{y, h};
    }

    /** Вынести функцию из группы в отдельную панель в указанной точке. */
    public static void detach(AssistModule module, int x, int y) {
        module.panel.setIndex(0);
        HudLayout.set("module:" + module.name(), x, y);
    }

    /** Добавить функцию в группу. */
    public static void attach(AssistModule module, int group) {
        module.panel.setIndex(Math.max(1, Math.min(4, group)));
    }

    /** Позиция конца id иконки в строке или -1, если иконки нет. */
    private static int iconEnd(String line) {
        return !line.isEmpty() && (line.charAt(0) == AssistModule.ICON || line.charAt(0) == AssistModule.ITEM)
                ? line.indexOf(AssistModule.ICON_END) : -1;
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.options.hideGui || !ModConfig.hudEnabled) {
            for (Panel panel : PANELS.values()) {
                panel.active = false;
            }
            return;
        }

        for (Panel panel : PANELS.values()) {
            panel.lines.clear();
            panel.colors.clear();
            panel.owners.clear();
        }

        // Собираем строки включённых функций в их панели
        List<String> scratch = new ArrayList<>();

        for (Module module : ModuleManager.all()) {
            if (!module.isEnabled() || !(module instanceof AssistModule assist)) {
                continue;
            }

            scratch.clear();
            assist.collectLines(scratch);
            net.developer.chromavisuals.module.overview.StreamerModeModule.filter(module, scratch);

            if (scratch.isEmpty()) {
                continue;
            }

            Panel panel = panelFor(assist);
            int color = assist.color();

            for (String line : scratch) {
                panel.lines.add(net.developer.chromavisuals.Translations.hudLine(line));
                panel.colors.add(color);
                panel.owners.add(assist);
            }
        }

        Font font = client.font;
        int screenW = client.getWindow().getGuiScaledWidth();
        int padX = HudStyle.padX();
        int padY = HudStyle.padY();
        int lineH = HudStyle.style() == HudStyle.GLASS ? LINE_H + 1 : LINE_H;

        for (Panel panel : PANELS.values()) {
            panel.active = !panel.lines.isEmpty();

            if (panel.active) {
                panel.shownLines.clear();
                panel.shownLines.addAll(panel.lines);
                panel.shownColors.clear();
                panel.shownColors.addAll(panel.colors);
                panel.shownOwners.clear();
                panel.shownOwners.addAll(panel.owners);
            }

            float appear = HudStyle.appear("panel:" + panel.id, panel.active);

            if (appear <= 0.01f || panel.shownLines.isEmpty()) {
                continue;
            }

            int width = 0;
            for (String line : panel.shownLines) {
                int cut = iconEnd(line);
                width = Math.max(width, cut < 0 ? ModFont.width(font, line) : ModFont.width(font, line.substring(cut + 1)) + 11);
            }

            // Ширина меняется плавно (цифры "прыгают" - панель нет)
            int target = width + padX * 2 + 2;
            panel.width = panel.width <= 0 ? target : Math.max(target, panel.width - 1);
            panel.height = panel.shownLines.size() * lineH + padY * 2 - 1;

            // Панель не должна уехать за экран (например, после смены разрешения)
            float scale = panel.hudScale();
            int x = panel.hudDrawX();
            int y = panel.hudDrawY();
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(scale, scale);
            pose.translate(-x, -y);

            // Появление: лёгкий сдвиг и прозрачность
            int slide = Math.round((1f - appear) * 4f);
            boolean rightSide = x + panel.width / 2 > screenW / 2;
            x += rightSide ? slide : -slide;

            HudStyle.panel(graphics, x, y, panel.width, panel.height, appear);

            int textX = x + padX + (HudStyle.style() == HudStyle.GLASS && !rightSide ? 2 : 0);
            int ty = y + padY + 1;
            for (int i = 0; i < panel.shownLines.size(); i++) {
                String line = panel.shownLines.get(i);
                int cut = iconEnd(line);
                if (cut >= 0) {
                    net.minecraft.resources.Identifier sprite = net.minecraft.resources.Identifier.tryParse(line.substring(1, cut));
                    if (sprite != null && line.charAt(0) == AssistModule.ITEM) {
                        // иконка предмета, уменьшенная до высоты строки
                        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(sprite);
                        pose.pushMatrix();
                        pose.translate(textX - 0.5f, ty - 1.5f);
                        pose.scale(0.625f, 0.625f);
                        graphics.item(new net.minecraft.world.item.ItemStack(item), 0, 0);
                        pose.popMatrix();
                    } else if (sprite != null) {
                        graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, textX, ty - 1, 9, 9,
                                net.developer.chromavisuals.client.gui.components.UiTheme.withAlpha(0xFFFFFFFF, appear));
                    }
                    HudStyle.labeledLine(graphics, font, line.substring(cut + 1), textX + 11, ty, panel.shownColors.get(i), appear);
                } else {
                    HudStyle.labeledLine(graphics, font, line, textX, ty, panel.shownColors.get(i), appear);
                }
                ty += lineH;
            }
            pose.popMatrix();
        }
    }
}
