package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiElement;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.gui.components.Widgets;
import net.developer.chromavisuals.waypoint.Waypoint;
import net.developer.chromavisuals.waypoint.WaypointManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Список меток: добавить на текущей позиции, переименовать, перекрасить, закрепить, скрыть, удалить. */
public class WaypointListScreen extends MenuScreenBase {

    private static final int[] PALETTE = {
            UiTheme.argb(119, 0, 238),
            UiTheme.argb(0, 180, 220),
            UiTheme.argb(59, 130, 246),
            UiTheme.argb(60, 200, 110),
            UiTheme.argb(245, 158, 11),
            UiTheme.argb(236, 72, 153),
            UiTheme.argb(220, 60, 60),
            UiTheme.argb(240, 240, 240)
    };

    private final Screen parent;
    private TextField nameField;
    private Widgets.Button addButton;
    private Widgets.Button cancelButton;
    private String nameText = "";
    private Waypoint renameTarget;

    // добавление метки по координатам
    private static final String[] DIM_LABELS = {"Current world", "Overworld", "Nether", "End"};
    private static final String[] DIM_IDS = {null, "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"};
    private TextField coordX;
    private TextField coordY;
    private TextField coordZ;
    private Widgets.Button dimButton;
    private Widgets.Button addCoordButton;
    private String coordXText = "";
    private String coordYText = "";
    private String coordZText = "";
    private int dimIndex;
    private String status = "";
    private int statusColor = UiTheme.TEXT_DIM;
    private float statusTime;

    public WaypointListScreen(Screen parent) {
        super("Waypoints");
        this.parent = parent;
    }

    @Override
    protected int preferredWidth() {
        return 480;
    }

    @Override
    protected int preferredHeight() {
        return 400;
    }

    @Override
    protected void build() {
        this.addFixed(new Widgets.IconButton(Widgets.Icon.BACK, false, this::goBack),
                this.winX + 10, this.winY + 8, 24, 24);
        this.addFixed(new Widgets.IconButton(Widgets.Icon.CLOSE, true, this::onClose),
                this.winX + this.winW - 34, this.winY + 8, 24, 24);

        int x = this.winX + 16;
        int w = this.winW - 32;
        boolean compact = w < 460;
        int y = this.winY + HEADER_H + (compact ? 6 : 14);
        int rowH = compact ? 22 : 26;
        int buttonW = compact ? Math.min(94, w / 3) : 132;
        int cancelW = compact ? Math.min(64, w / 4) : 76;
        int gap = compact ? 4 : 8;

        this.nameField = new TextField("Waypoint name (optional)").maxLength(32)
                .onChange(text -> this.nameText = text)
                .onEnter(this::onAddOrRename);
        this.addField(this.nameField, x, y, w - buttonW - cancelW - gap * 2, rowH);
        this.nameField.setValue(this.nameText);

        this.addButton = this.addFixed(new Widgets.Button("", Widgets.Button.PRIMARY, this::onAddOrRename),
                x + w - buttonW - cancelW - gap, y, buttonW, rowH);
        this.cancelButton = this.addFixed(new Widgets.Button("Cancel", Widgets.Button.NEUTRAL, this::cancelRename),
                x + w - cancelW, y, cancelW, rowH);

        int cy = y + rowH + gap;
        int dimW = compact ? (w-gap)/2 : 118;
        int addW = compact ? w-gap-dimW : 118;
        int fw = compact ? (w-gap*2)/3 : Math.max(40, (w-dimW-addW-gap*4)/3);
        this.coordX = this.coordField("X", x, cy, fw, text -> this.coordXText = text, this.coordXText);
        this.coordY = this.coordField("Y", x + fw + gap, cy, fw, text -> this.coordYText = text, this.coordYText);
        this.coordZ = this.coordField("Z", x + (fw + gap) * 2, cy, fw, text -> this.coordZText = text, this.coordZText);

        int actionY = compact ? cy + 28 + gap : cy;
        int actionX = compact ? x : x + (fw + gap) * 3;
        int actionH = compact ? 22 : 28;
        this.dimButton = this.addFixed(new Widgets.Button("", Widgets.Button.NEUTRAL, () -> {
            this.dimIndex = (this.dimIndex + 1) % DIM_LABELS.length;
            this.refreshButtons();
        }), actionX, actionY, dimW, actionH);
        this.dimButton.tooltip("Which world to create the waypoint in. Current world means the one you are in now");
        this.addCoordButton = this.addFixed(new Widgets.Button("Add point", Widgets.Button.PRIMARY,
                this::onAddByCoordinates), x + w - addW, actionY, addW, actionH);

        this.refreshButtons();

        int listTop = actionY + actionH + (compact ? 6 : 12);
        int listH = this.winY + this.winH - 30 - listTop;
        this.scroll.setBounds(x, listTop, w - 8, Math.max(18, listH));

        this.fillList();
    }

    private void refreshButtons() {
        boolean renaming = this.renameTarget != null;
        this.addButton.setLabel(renaming ? "Rename" : "Add here");
        this.cancelButton.visible = renaming;

        // Во время переименования строку координат прячем
        this.coordX.visible = !renaming;
        this.coordY.visible = !renaming;
        this.coordZ.visible = !renaming;
        this.dimButton.visible = !renaming;
        this.addCoordButton.visible = !renaming;
        this.dimButton.setLabel("World: " + DIM_LABELS[this.dimIndex]);
    }

    private TextField coordField(String label, int x, int y, int w, java.util.function.Consumer<String> onChange, String initial) {
        TextField field = new TextField("0").prefix(label).numeric().maxLength(12)
                .onChange(text -> {
                    onChange.accept(text);
                })
                .onEnter(this::onAddByCoordinates);
        this.addField(field, x, y, w, 28);
        field.setValue(initial);
        return field;
    }

    private static Double parse(String text) {
        try {
            double v = Double.parseDouble(text.trim().replace(',', '.'));
            return Double.isNaN(v) || Double.isInfinite(v) ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void setStatus(String text, int color) {
        this.status = text;
        this.statusColor = color;
        this.statusTime = 4f;
    }

    private void onAddByCoordinates() {
        Minecraft client = Minecraft.getInstance();

        Double x = parse(this.coordXText);
        Double y = parse(this.coordYText);
        Double z = parse(this.coordZText);

        this.coordX.setInvalid(x == null);
        this.coordY.setInvalid(y == null);
        this.coordZ.setInvalid(z == null);

        if (x == null || y == null || z == null) {
            this.setStatus("Enter numbers in the X, Y and Z fields", UiTheme.WARNING);
            return;
        }

        String dimension = DIM_IDS[this.dimIndex];

        if (dimension == null) {
            if (client.level == null) {
                return;
            }
            dimension = client.level.dimension().identifier().toString();
        }

        String name = this.nameText.trim();
        if (name.isEmpty()) {
            name = "Waypoint " + (WaypointManager.all().size() + 1);
        }

        WaypointManager.add(name, x, y, z, dimension, ModConfig.menuAccentR, ModConfig.menuAccentG, ModConfig.menuAccentB);

        this.nameText = "";
        this.nameField.setValue("");
        this.coordXText = "";
        this.coordYText = "";
        this.coordZText = "";
        this.coordX.setValue("");
        this.coordY.setValue("");
        this.coordZ.setValue("");
        this.fillList();
        this.setStatus("Waypoint added: " + name, UiTheme.SUCCESS);
    }

    private void fillList() {
        this.scroll.clear();
        int rowW = this.scroll.w - 8;
        List<Waypoint> waypoints = new ArrayList<>(WaypointManager.all());

        if (waypoints.isEmpty()) {
            this.scroll.add(new Widgets.TextBlock(this.font,
                    "No waypoints yet. Press Add here to mark your current position.", rowW, UiTheme.TEXT_FAINT), 0, 0);
            return;
        }

        int y = 0;
        for (Waypoint waypoint : waypoints) {
            WaypointRow row = new WaypointRow(waypoint, rowW);
            this.scroll.add(row, 0, y);
            y += row.h + 5;
        }
    }

    private void goBack() {
        Minecraft.getInstance().setScreen(this.parent);
    }

    @Override
    protected void onEscape() {
        if (this.renameTarget != null) {
            this.cancelRename();
        } else {
            this.goBack();
        }
    }

    private void onAddOrRename() {
        if (this.renameTarget != null) {
            String newName = this.nameText.trim();

            if (!newName.isEmpty()) {
                WaypointManager.rename(this.renameTarget, newName);
            }

            this.cancelRename();
            return;
        }

        Minecraft client = Minecraft.getInstance();

        if (client.player == null || client.level == null) {
            return;
        }

        String name = this.nameText.trim();

        if (name.isEmpty()) {
            name = "Waypoint " + (WaypointManager.all().size() + 1);
        }

        WaypointManager.add(
                name,
                client.player.getX(), client.player.getY(), client.player.getZ(),
                client.level.dimension().identifier().toString(),
                ModConfig.menuAccentR, ModConfig.menuAccentG, ModConfig.menuAccentB
        );

        this.nameText = "";
        this.nameField.setValue("");
        this.fillList();
    }

    private void startRename(Waypoint waypoint) {
        this.renameTarget = waypoint;
        this.nameText = waypoint.name == null ? "" : waypoint.name;
        this.nameField.setValue(this.nameText);
        this.nameField.setFocused(true);
        this.refreshButtons();
    }

    private void cancelRename() {
        this.renameTarget = null;
        this.nameText = "";
        this.nameField.setValue("");
        this.nameField.setFocused(false);
        this.refreshButtons();
        this.fillList();
    }

    @Override
    protected void drawChrome(GuiGraphicsExtractor g, int mouseX, int mouseY, float dt) {
        Font font = this.font;
        UiTheme.textBold(g, font, "Waypoints", this.winX + 44, this.winY + 16, UiTheme.TEXT);

        String count = Integer.toString(WaypointManager.all().size());
        int cw = ModFont.width(font, count) + 10;
        int cx = this.winX + 44 + UiTheme.widthBold(font, "Waypoints") + 8;
        UiTheme.rrect(g, cx, this.winY + 14, cw, 14, 7, UiTheme.withAlpha(UiTheme.accent(), 0.28f));
        UiTheme.textCentered(g, font, count, cx + cw / 2, this.winY + 17, UiTheme.accentLight());

        UiTheme.fill(g, this.winX + 1, this.winY + HEADER_H, this.winX + this.winW - 1, this.winY + HEADER_H + 1, 0x1AFFFFFF);

        if (this.statusTime > 0f) {
            this.statusTime -= dt;
            UiTheme.textFit(g, font, this.status, this.winX + 16, this.winY + this.winH - 22, this.winW - 32, this.statusColor);
        } else {
            String hint = "Waypoints show in the world and on the top bar. The star pins one as the target.";
            UiTheme.textFit(g, font, hint, this.winX + 16, this.winY + this.winH - 22, this.winW - 32, UiTheme.TEXT_FAINT);
        }
    }

    private static String dimensionName(String id) {
        if (id == null) {
            return "?";
        }

        return switch (id) {
            case "minecraft:overworld" -> "Overworld";
            case "minecraft:the_nether" -> "Nether";
            case "minecraft:the_end" -> "End";
            default -> id;
        };
    }

    private final class WaypointRow extends UiElement {
        private static final int ZONE_NONE = 0;
        private static final int ZONE_COLOR = 1;
        private static final int ZONE_SWITCH = 2;
        private static final int ZONE_TRACK = 3;
        private static final int ZONE_RENAME = 4;
        private static final int ZONE_DELETE = 5;

        private final Waypoint waypoint;
        private float switchAnim = -1f;

        private WaypointRow(Waypoint waypoint, int width) {
            this.waypoint = waypoint;
            this.size(width, 50);
        }

        // Правая зона, справа налево: удалить, переименовать, закрепить, переключатель
        private int deleteX() {
            return this.x + this.w - 30;
        }

        private int renameX() {
            return this.deleteX() - 4 - 38;
        }

        private int trackX() {
            return this.renameX() - 4 - 24;
        }

        private int switchX() {
            return this.trackX() - 6 - 30;
        }

        private int zoneAt(double mx, double my) {
            int by = this.y + (this.h - 24) / 2;

            if (mx >= this.x + 6 && mx < this.x + 22) {
                return ZONE_COLOR;
            }

            if (my < by || my >= by + 24) {
                return ZONE_NONE;
            }

            if (mx >= this.deleteX() && mx < this.deleteX() + 24) {
                return ZONE_DELETE;
            }
            if (mx >= this.renameX() && mx < this.renameX() + 38) {
                return ZONE_RENAME;
            }
            if (mx >= this.trackX() && mx < this.trackX() + 24) {
                return ZONE_TRACK;
            }
            if (mx >= this.switchX() && mx < this.switchX() + 30) {
                return ZONE_SWITCH;
            }

            return ZONE_NONE;
        }

        @Override
        public void render(GuiGraphicsExtractor g, Font font, float dt) {
            Waypoint wp = this.waypoint;
            boolean on = wp.enabled;

            if (this.switchAnim < 0f) {
                this.switchAnim = on ? 1f : 0f;
            }
            this.switchAnim = UiTheme.approach(this.switchAnim, on ? 1f : 0f, dt, 16f);

            int fill = UiTheme.lerpColor(UiTheme.CARD, UiTheme.CARD_HOVER, this.hoverAnim);
            UiTheme.rrect(g, this.x, this.y, this.w, this.h, 7, fill);
            UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 7,
                    wp.tracked ? UiTheme.withAlpha(UiTheme.WARNING, 0.8f) : UiTheme.lerpColor(UiTheme.BORDER, UiTheme.BORDER_STRONG, this.hoverAnim));

            // Цветовая метка (клик - следующий цвет)
            UiTheme.rrectExact(g, this.x + 9, this.y + 12, 8, this.h - 24, 3, wp.argb());

            int rightEdge = this.switchX() - 10;
            int textW = rightEdge - (this.x + 26);

            // Localize only the fallback and badge; a saved name may itself be a menu label.
            String name = wp.name == null || wp.name.isEmpty() ? Translations.ui("Unnamed") : wp.name;
            if (wp.isDeathWaypoint) {
                name += " " + Translations.ui("(death)");
            }
            UiTheme.textFitLiteral(g, font, name, this.x + 26, this.y + 11, textW, on ? UiTheme.TEXT : UiTheme.TEXT_DIM);

            String coords = String.format(Locale.ROOT, "%d, %d, %d  ·  %s",
                    Math.round(wp.x), Math.round(wp.y), Math.round(wp.z), dimensionName(wp.dimension));
            UiTheme.textFit(g, font, coords, this.x + 26, this.y + 26, textW, UiTheme.TEXT_FAINT);

            int by = this.y + (this.h - 24) / 2;
            int over = this.hovered ? this.zoneAt(this.mouseX, this.mouseY) : ZONE_NONE;

            Widgets.drawSwitch(g, this.switchX(), this.y + (this.h - 16) / 2, 30, 16, this.switchAnim);

            // Закрепить (звезда)
            boolean trackHover = over == ZONE_TRACK;
            UiTheme.rrect(g, this.trackX(), by, 24, 24, 6,
                    wp.tracked ? UiTheme.withAlpha(UiTheme.WARNING, 0.25f) : (trackHover ? UiTheme.CARD_HOVER : 0xFF11131D));
            UiTheme.textCentered(g, font, "\u2605", this.trackX() + 12, by + 8,
                    wp.tracked ? UiTheme.WARNING : (trackHover ? UiTheme.TEXT : UiTheme.TEXT_FAINT));

            // Переименовать
            boolean renameHover = over == ZONE_RENAME;
            UiTheme.rrect(g, this.renameX(), by, 38, 24, 6, renameHover ? UiTheme.CARD_HOVER : 0xFF11131D);
            UiTheme.textCentered(g, font, "Name", this.renameX() + 19, by + 8, renameHover ? UiTheme.TEXT : UiTheme.TEXT_DIM);

            // Удалить
            boolean deleteHover = over == ZONE_DELETE;
            UiTheme.rrect(g, this.deleteX(), by, 24, 24, 6, deleteHover ? UiTheme.DANGER : 0xFF11131D);
            Widgets.drawIcon(g, Widgets.Icon.CLOSE, this.deleteX() + 12, by + 12, deleteHover ? 0xFFFFFFFF : UiTheme.TEXT_DIM);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button != 0) {
                return false;
            }

            switch (this.zoneAt(mx, my)) {
                case ZONE_COLOR -> {
                    playClick();
                    int current = this.waypoint.argb() & 0xFFFFFF;
                    int next = 0;

                    for (int i = 0; i < PALETTE.length; i++) {
                        if ((PALETTE[i] & 0xFFFFFF) == current) {
                            next = (i + 1) % PALETTE.length;
                            break;
                        }
                    }

                    this.waypoint.colorR = (PALETTE[next] >> 16) & 0xFF;
                    this.waypoint.colorG = (PALETTE[next] >> 8) & 0xFF;
                    this.waypoint.colorB = PALETTE[next] & 0xFF;
                    WaypointManager.save();
                    return true;
                }
                case ZONE_SWITCH -> {
                    playClick();
                    this.waypoint.enabled = !this.waypoint.enabled;
                    WaypointManager.save();
                    return true;
                }
                case ZONE_TRACK -> {
                    playClick();
                    WaypointManager.toggleTracked(this.waypoint);
                    return true;
                }
                case ZONE_RENAME -> {
                    playClick();
                    WaypointListScreen.this.startRename(this.waypoint);
                    return true;
                }
                case ZONE_DELETE -> {
                    playClick();
                    WaypointManager.remove(this.waypoint);

                    if (WaypointListScreen.this.renameTarget == this.waypoint) {
                        WaypointListScreen.this.cancelRename();
                    } else {
                        WaypointListScreen.this.fillList();
                    }
                    return true;
                }
                default -> {
                    return false;
                }
            }
        }
    }
}
