package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.developer.chromavisuals.module.effects.OptimizationModule;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.client.ChromaVisualsClient;
import net.developer.chromavisuals.client.gui.components.Dropdown;
import net.developer.chromavisuals.client.gui.components.ScrollView;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Общая основа всех экранов мода: нативное размытие мира вместо самодельного
 * фона, окно со скруглёнными углами и тенью, плавное появление, область
 * прокрутки, текстовые поля и подсказки. Ввод и отрисовку ведём сами и не
 * используем дерево ванильных виджетов, поэтому ничего не "пересобирается"
 * при прокрутке, поиске или наведении мыши.
 */
public abstract class MenuScreenBase extends Screen {

    protected static final int HEADER_H = 32;

    protected int winX;
    protected int winY;
    protected int winW;
    protected int winH;

    protected final ScrollView scroll = new ScrollView();
    protected final List<UiElement> fixed = new ArrayList<>();
    private final List<TextField> fields = new ArrayList<>();
    private final List<TextField> scrollFields = new ArrayList<>();
    private UiElement pressedFixed;

    private long lastNanos;
    private float fadeValue;
    /** Ход анимации появления окна, 0..1. */
    private float openValue;
    /** Окно закрывается: играет обратная анимация, потом экран убирается. */
    private boolean closing;
    private boolean closeQueued;

    /**
     * Собственный масштаб меню: меню рисуется так, будто масштаб интерфейса игры равен выбранному
     * в "Menu size", а не крупному автоматическому (3-4 на Full HD). Всё внутри экрана работает
     * в "виртуальных" координатах: this.width/this.height и координаты мыши уже пересчитаны.
     */
    protected float ui = 1f;

    protected MenuScreenBase(String title) {
        super(Component.literal(title));
    }

    /** Желаемый размер окна (до учёта масштаба из настроек и размеров экрана). */
    protected abstract int preferredWidth();

    protected abstract int preferredHeight();

    /** Создаёт элементы: вызывается при открытии и изменении размера окна. */
    protected abstract void build();

    /** Рисует то, что не является элементами (заголовок, боковая панель). */
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
    }

    /** Рисует поверх элементов (например, иконки внутри текстовых полей). */
    protected void drawOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
    }

    /** Вызывается каждый кадр до отрисовки - для динамических изменений раскладки. */
    protected void frameUpdate() {
    }

    /** Закрывать ли экран клавишей открытия обычного меню. */
    protected boolean closeOnMenuKey() {
        return true;
    }

    /** Escape: по умолчанию закрывает экран. */
    protected void onEscape() {
        this.onClose();
    }

    private boolean rebuildRequested;

    /** Своя тема окна (индекс UiTheme.THEMES) или -1, чтобы взять тему меню. */
    protected int themeOverride() {
        return -1;
    }

    /** Свой цвет акцента окна (ARGB) или 0. */
    protected int accentOverride() {
        return 0;
    }

    /** Пересобрать виджеты в начале следующего кадра (из обработчика клика нельзя сразу). */
    public void requestRebuild() {
        this.rebuildRequested = true;
    }

    private float contentAlpha=1;
    protected void revealContent() { contentAlpha=0.28f; }

    @Override
    protected void init() {
        this.fixed.clear();
        this.fields.clear();
        this.scrollFields.clear();
        this.scroll.clear();
        this.pressedFixed = null;
        Dropdown.close();

        // Виртуальный размер экрана под выбранный масштаб меню
        int guiScale = this.minecraft != null ? this.minecraft.getWindow().getGuiScale() : 2;
        float target = ModConfig.MENU_SIZE_SCALES[Math.max(0, Math.min(ModConfig.MENU_SIZE_SCALES.length - 1, ModConfig.menuSize))];
        this.ui = target <= 0f ? 1f : Math.min(1f, target / Math.max(1, guiScale));
        if (this.minecraft != null) {
            this.width = Math.round(this.minecraft.getWindow().getGuiScaledWidth() / this.ui);
            this.height = Math.round(this.minecraft.getWindow().getGuiScaledHeight() / this.ui);
        }
        Dropdown.screenW = this.width;
        Dropdown.screenH = this.height;

        float scale = Math.max(0.7f, Math.min(1.4f, ModConfig.menuUiScale));
        this.winW = Math.max(240, Math.min(Math.round(this.preferredWidth() * scale), this.width - 16));
        this.winH = Math.max(180, Math.min(Math.round(this.preferredHeight() * scale), this.height - 16));
        this.winX = (this.width - this.winW) / 2;
        if (this instanceof MyModMenuScreen && ModConfig.dock != 0)
            this.winX = ModConfig.dock == 1 ? 0 : this.width - this.winW;
        this.winY = (this.height - this.winH) / 2;

        this.build();
    }

    protected final <T extends UiElement> T addFixed(T element, int x, int y, int w, int h) {
        element.x = x;
        element.y = y;
        element.relX = x;
        element.relY = y;
        element.size(w, h);
        this.fixed.add(element);
        return element;
    }

    protected final TextField addField(TextField field, int x, int y, int w, int h) {
        this.addFixed(field, x, y, w, h);
        this.fields.add(field);
        return field;
    }

    /**
     * Регистрирует поле ввода, которое лежит внутри области прокрутки (его нужно
     * отдельно добавить в scroll). Клики по нему принимаются только внутри видимой области.
     */
    protected final TextField registerScrollField(TextField field) {
        this.fields.add(field);
        this.scrollFields.add(field);
        return field;
    }

    /** Clear one dynamically rebuilt page without retaining or focusing obsolete text fields. */
    protected final void clearScrolledElements() {
        for (TextField field : this.scrollFields) field.setFocused(false);
        this.fields.removeAll(this.scrollFields);
        this.scrollFields.clear();
        this.scroll.clear();
        Dropdown.close();
        Widgets.KeybindRow.listening = null;
    }

    private TextField focusedField() {
        for (TextField field : this.fields) {
            if (field.isFocused() && field.visible) {
                return field;
            }
        }
        return null;
    }

    protected final void unfocusFields() {
        for (TextField field : this.fields) {
            field.setFocused(false);
        }
    }

    /** 0..1: насколько меню сейчас прозрачное (зажат Alt). */
    private float peek;

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // Ванильное размытие игрового мира (настраивается в "Настройки видео"), поверх - мягкое затемнение.
        // Пока зажат Alt, фон не размываем: меню становится прозрачным и видно игру с HUD.
        if (this.peek < 0.5f) {
            if (!OptimizationModule.skipBlur()) this.extractBlurredBackground(g);
            // затемнение плавно появляется и уходит вместе с окном
            float shown = this.closing ? this.fadeValue : Math.max(0.35f, this.fadeValue);
            int dim = (int) (Math.max(0, Math.min(255, ModConfig.menuBackgroundDim)) * shown);
            int top = ((int) (dim * 0.55f) << 24) | 0x080A14;
            int bottom = ((int) (dim * 0.95f) << 24) | 0x020309;
            g.fillGradient(0, 0, this.width, this.height, top, bottom);
        }

        // HUD поверх фона, чтобы включённые элементы было видно прямо из меню
        if (ModConfig.hudInMenu && this.minecraft != null) {
            g.nextStratum();
            UiTheme.resetTheme();
            net.developer.chromavisuals.client.ChromaVisualsClient.drawHud(g, this.minecraft.getDeltaTracker());
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int realMouseX, int realMouseY, float delta) {
        int mouseX = (int) (realMouseX / this.ui);
        int mouseY = (int) (realMouseY / this.ui);
        long now = System.nanoTime();
        float dt = this.lastNanos == 0L ? 0.016f : Math.min(0.05f, (now - this.lastNanos) / 1_000_000_000f);
        this.lastNanos = now;

        if (this.rebuildRequested) {
            this.rebuildRequested = false;
            this.rebuildWidgets();
        }
        int theme = this.themeOverride();
        UiTheme.applyTheme(theme < 0 ? ModConfig.menuTheme : theme);
        UiTheme.accentOverride = this.accentOverride();
        UiTheme.uiScale = this.ui;
        if (this.minecraft != null) {
            UiTheme.deviceScale = Math.max(1, Math.round(this.minecraft.getWindow().getGuiScale() * this.ui));
        }

        if (this.closing) {
            this.openValue = Math.max(0f, this.openValue - dt * 4.5f * ModConfig.menuAnimationSpeed);
            this.fadeValue = Math.min(this.fadeValue, this.openValue);
            if (this.openValue <= 0f) {
                this.finishClose();
            }
        } else {
            this.fadeValue = Math.min(1f, this.fadeValue + dt * 7f * ModConfig.menuAnimationSpeed);
        }
        boolean peeking = ModConfig.hudInMenu && this.minecraft != null && this.focusedField() == null
                && net.developer.chromavisuals.client.ActionKey.altDown(this.minecraft);
        this.peek = UiTheme.approach(this.peek, peeking ? 1f : 0f, dt, 14f);
        UiTheme.fade = this.fadeValue * this.fadeValue * (3f - 2f * this.fadeValue) * (1f - 0.92f * this.peek);

        // Меню - отдельный слой, не смешивается с HUD под ним
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().scale(this.ui, this.ui);
        // Плавное появление: окно чуть поднимается и вырастает до своего размера.
        // При закрытии то же самое в обратную сторону: уменьшается, опускается и тает.
        if (!this.closing) {
            this.openValue = Math.min(1f, this.openValue + dt * 3.2f * ModConfig.menuAnimationSpeed);
        }
        if (this.openValue < 1f) {
            float t = 1f - this.openValue;
            float ease = 1f - t * t * t;
            float grow = 0.92f + 0.08f * ease;
            float cx = this.winX + this.winW / 2f;
            float cy = this.winY + this.winH / 2f;
            g.pose().translate(cx, cy + (1f - ease) * 14f);
            g.pose().scale(grow, grow);
            g.pose().translate(-cx, -cy);
        }

        try {
            this.frameUpdate();

            boolean overPopup = Dropdown.contains(mouseX, mouseY);
            this.scroll.update(dt, mouseX, mouseY, !overPopup);

            for (UiElement e : this.fixed) {
                boolean over = !overPopup && e.visible && e.enabled && e.contains(mouseX, mouseY)
                        && (this.pressedFixed == null || this.pressedFixed == e);
                e.update(dt, over, mouseX, mouseY);
            }

            // Тень и корпус окна
            UiTheme.shadow(g, this.winX, this.winY, this.winW, this.winH, 10, 14, 110);
            // HUD рисуется под меню: делаем окно плотнее, чтобы надписи HUD не просвечивали сквозь него
            UiTheme.rrect(g, this.winX, this.winY, this.winW, this.winH, 10,
                    ModConfig.hudInMenu ? (UiTheme.WINDOW_BG | 0xFF000000) : UiTheme.WINDOW_BG);
            UiTheme.rrectBorder(g, this.winX, this.winY, this.winW, this.winH, 10, UiTheme.BORDER);

            // Тонкий акцентный блик по верхнему краю (внутри рамки, гаснет к углам)
            int glowW = this.winW - 40;
            boolean neon = NeonStudioModule.themed() && theme < 0 && UiTheme.accentOverride == 0;
            if (neon) {
                NeonStudioModule.shine(g, this.winX + 20, this.winY + 1, glowW, 1f);
                UiTheme.gradientV(g, this.winX + 12, this.winY + 2, this.winX + this.winW - 12,
                        this.winY + 23, UiTheme.withAlpha(UiTheme.accent(), 0.1f), 0x00000000);
            }
            int segments = neon ? 0 : 16;
            for (int i = 0; i < segments; i++) {
                float c = 1f - Math.abs((i + 0.5f) / segments * 2f - 1f);
                int sx = this.winX + 20 + glowW * i / segments;
                int ex = this.winX + 20 + glowW * (i + 1) / segments;
                UiTheme.fill(g, sx, this.winY + 1, ex, this.winY + 2, UiTheme.withAlpha(UiTheme.accent(), 0.85f * c));
            }

            this.drawChrome(g, mouseX, mouseY, dt);

            float previousFade=UiTheme.fade;
            contentAlpha=Math.min(1,contentAlpha+dt*5.5f);
            UiTheme.fade*=contentAlpha*(2-contentAlpha);
            this.scroll.render(g, this.font, dt);
            UiTheme.fade=previousFade;

            for (UiElement e : this.fixed) {
                if (e.visible) {
                    g.nextStratum();
                    e.render(g, this.font, dt);
                }
            }

            g.nextStratum();
            this.drawOverlay(g, mouseX, mouseY, dt);

            if (Dropdown.isOpen()) {
                Dropdown.render(g, this.font, mouseX, mouseY);
            } else {
                this.drawTooltip(g, mouseX, mouseY);
            }
        } finally {
            UiTheme.fade = 1f;
            UiTheme.resetTheme();
            g.pose().popMatrix();
        }
    }

    private void drawTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        String text = this.scroll.hoveredTooltip();

        if (text == null) {
            for (UiElement e : this.fixed) {
                String t = e.tooltipText();
                if (t != null && !t.isEmpty()) {
                    text = t;
                    break;
                }
            }
        }

        if (text == null) {
            return;
        }

        List<String> lines = UiTheme.wrap(this.font, text, 210, 6);

        if (lines.isEmpty()) {
            return;
        }

        int tw = 0;
        for (String line : lines) {
            tw = Math.max(tw, ModFont.width(this.font, line));
        }

        int boxW = tw + 16;
        int boxH = lines.size() * (this.font.lineHeight + 2) + 10;
        int bx = Math.min(mouseX + 12, this.width - boxW - 4);
        int by = Math.min(mouseY + 14, this.height - boxH - 4);
        bx = Math.max(4, bx);
        by = Math.max(4, by);

        g.nextStratum();
        UiTheme.rrect(g, bx, by, boxW, boxH, 6, 0xF2101320);
        UiTheme.rrectBorder(g, bx, by, boxW, boxH, 6, UiTheme.withAlpha(UiTheme.accent(), 0.7f));

        int ty = by + 6;
        for (String line : lines) {
            UiTheme.text(g, this.font, line, bx + 8, ty, UiTheme.TEXT);
            ty += this.font.lineHeight + 2;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.closing) {
            return true;
        }
        double mx = event.x() / this.ui;
        double my = event.y() / this.ui;
        int button = event.button();

        // Колёсико и боковые кнопки мыши можно назначить на функцию
        if (Widgets.KeybindRow.onMouse(button)) {
            return true;
        }

        // Открытый выпадающий список забирает клик (выбор пункта или закрытие)
        if (Dropdown.mouseClicked(mx, my, button)) {
            return true;
        }

        // Поля ввода: клик вне поля снимает фокус
        TextField hit = null;
        for (TextField field : this.fields) {
            if (field.visible && field.contains(mx, my)
                    && (!this.scrollFields.contains(field) || this.scroll.contains(mx, my))) {
                hit = field;
            }
        }
        for (TextField field : this.fields) {
            field.setFocused(field == hit);
        }
        if (hit != null && button == 0) {
            hit.placeCursorAt(this.font, mx);
            return true;
        }

        Widgets.KeybindRow.previous = Widgets.KeybindRow.listening;
        Widgets.KeybindRow.listening = null;

        for (int i = this.fixed.size() - 1; i >= 0; i--) {
            UiElement e = this.fixed.get(i);

            if (e.visible && e.enabled && e.contains(mx, my)) {
                if (e.mouseClicked(mx, my, button)) {
                    this.pressedFixed = e;
                }
                return true;
            }
        }

        if (this.scroll.mouseClicked(mx, my, button)) {
            return true;
        }

        return this.onBackgroundClick(mx, my, button);
    }

    protected boolean onBackgroundClick(double mx, double my, int button) {
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mx = event.x() / this.ui;
        double my = event.y() / this.ui;
        int button = event.button();
        boolean handled = this.scroll.mouseReleased(mx, my, button);

        if (this.pressedFixed != null) {
            this.pressedFixed.mouseReleased(mx, my, button);
            this.pressedFixed = null;
            handled = true;
        }

        return handled;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mx = event.x() / this.ui;
        double my = event.y() / this.ui;
        int button = event.button();

        if (this.pressedFixed != null) {
            return this.pressedFixed.mouseDragged(mx, my, button);
        }

        return this.scroll.mouseDragged(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double realX, double realY, double scrollX, double scrollY) {
        if (this.closing) {
            return true;
        }
        double mx = realX / this.ui;
        double my = realY / this.ui;
        if (Dropdown.mouseScrolled(mx, my, scrollY)) {
            return true;
        }
        return this.scroll.mouseScrolled(mx, my, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.closing) {
            return true;
        }
        int key = event.key();

        if (Dropdown.keyPressed(key)) {
            return true;
        }

        // Режим "нажмите клавишу" для привязки - перехватывает всё, включая Esc
        if (Widgets.KeybindRow.onKey(key)) {
            return true;
        }

        TextField field = this.focusedField();

        if (field != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                field.setFocused(false);
                return true;
            }

            if (field.keyPressed(event)) {
                return true;
            }
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            this.onEscape();
            return true;
        }

        // Той же клавишей, что открывает меню, его можно и закрыть
        if (this.closeOnMenuKey() && ChromaVisualsClient.isMenuKey(event)) {
            this.onClose();
            return true;
        }

        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (this.closing) {
            return true;
        }
        TextField field = this.focusedField();
        return field != null && field.charTyped(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Закрыть с анимацией. Сам экран убирается, когда анимация доиграет. */
    @Override
    public void onClose() {
        if (this.closing) {
            return;
        }
        if (this.minecraft == null || this.minecraft.screen != this) {
            super.onClose();
            return;
        }
        this.closing = true;
        Dropdown.close();
        Widgets.KeybindRow.listening = null;
        this.unfocusFields();
    }

    /** Анимация закрытия доиграла: убираем экран вне отрисовки кадра. */
    private void finishClose() {
        if (this.closeQueued || this.minecraft == null) {
            return;
        }
        this.closeQueued = true;
        this.minecraft.execute(() -> {
            if (this.minecraft.screen == this) {
                super.onClose();
            }
        });
    }

    /** Пока окно закрывается, клики и клавиши ему уже не нужны. */
    protected final boolean isClosing() {
        return this.closing;
    }

    @Override
    public void removed() {
        UiTheme.fade = 1f;
        Dropdown.close();
        Widgets.KeybindRow.listening = null;
        ChromaVisualsClient.saveAll();
        super.removed();
    }
}
