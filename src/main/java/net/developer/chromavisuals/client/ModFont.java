package net.developer.chromavisuals.client;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.FormattedCharSequence;

import java.util.HashMap;
import java.util.Map;

/**
 * Шрифт мода: сглаженный TrueType (Roboto) вместо пиксельного шрифта Minecraft.
 * Вся отрисовка текста мода (меню и HUD) идёт через этот класс, поэтому ширина,
 * обрезка и перенос считаются тем же шрифтом, которым текст рисуется.
 * Символы, которых нет в Roboto (например, ★), берутся из стандартного шрифта игры.
 */
public final class ModFont {

    private static final Style REGULAR = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("chromavisuals", "ui")));
    private static final Style BOLD = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("chromavisuals", "ui_bold")));

    private static final Map<String, Integer> WIDTHS = new HashMap<>();
    private static final Map<String, FormattedCharSequence> SEQUENCES = new HashMap<>();
    private static final int CACHE_LIMIT = 4096;

    private ModFont() {
    }

    /** Widths depend on the loaded fonts; shaped text depends on the active language. */
    static void registerReloadListener() {
        ResourceLoader loader = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        Identifier id = Identifier.fromNamespaceAndPath("chromavisuals", "ui_font_cache");
        loader.registerReloadListener(id, (ResourceManagerReloadListener) manager -> {
            WIDTHS.clear();
            SEQUENCES.clear();
        });
        loader.addListenerOrdering(ResourceReloaderKeys.Client.FONTS, id);
        loader.addListenerOrdering(ResourceReloaderKeys.Client.LANGUAGES, id);
    }

    private static Component component(String text, boolean bold) {
        return Component.literal(text).withStyle(bold ? BOLD : REGULAR);
    }

    private static FormattedCharSequence sequence(String text, boolean bold) {
        String key = (bold ? "b|" : "r|") + text;
        FormattedCharSequence cached = SEQUENCES.get(key);

        if (cached == null) {
            if (SEQUENCES.size() > CACHE_LIMIT) {
                SEQUENCES.clear();
            }

            cached = component(text, bold).getVisualOrderText();
            SEQUENCES.put(key, cached);
        }

        return cached;
    }

    private static int measure(Font font, String text, boolean bold) {
        if (text.isEmpty()) {
            return 0;
        }

        String key = (bold ? "b|" : "r|") + text;
        Integer cached = WIDTHS.get(key);

        if (cached != null) {
            return cached;
        }

        int width = font.width(component(text, bold));

        if (WIDTHS.size() > CACHE_LIMIT) {
            WIDTHS.clear();
        }

        WIDTHS.put(key, width);
        return width;
    }

    public static int width(Font font, String text) {
        if (!net.developer.chromavisuals.client.gui.components.UiTheme.menuActive) {
            text = net.developer.chromavisuals.Translations.hudText(text);
        }
        return measure(font, text, false);
    }

    public static int widthBold(Font font, String text) {
        return measure(font, text, true);
    }

    /** Editable text uses the same glyphs for render and input, even outside the menu render pass. */
    public static int widthLiteral(Font font, String text) {
        return measure(font, text, false);
    }

    public static String headLiteral(Font font, String text, int maxWidth) {
        return clipLiteral(font, text, maxWidth, false);
    }

    public static String tailLiteral(Font font, String text, int maxWidth) {
        return clipLiteral(font, text, maxWidth, true);
    }

    private static String clipLiteral(Font font, String text, int maxWidth, boolean fromEnd) {
        if (maxWidth <= 0) return "";
        if (widthLiteral(font, text) <= maxWidth) return text;
        int length = text.length();
        int low = 0, high = text.codePointCount(0, length);
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            String slice = fromEnd ? text.substring(text.offsetByCodePoints(length, -mid))
                                   : text.substring(0, text.offsetByCodePoints(0, mid));
            if (widthLiteral(font, slice) <= maxWidth) low = mid;
            else high = mid - 1;
        }
        return fromEnd ? text.substring(text.offsetByCodePoints(length, -low))
                       : text.substring(0, text.offsetByCodePoints(0, low));
    }

    /** Самая длинная начальная часть строки, помещающаяся в maxWidth. */
    public static String head(Font font, String text, int maxWidth) {
        if (maxWidth <= 0) {
            return "";
        }

        if (width(font, text) <= maxWidth) {
            return text;
        }

        int low = 0;
        int high = text.length();

        while (low < high) {
            int mid = (low + high + 1) >>> 1;

            if (width(font, text.substring(0, mid)) <= maxWidth) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }

        return text.substring(0, low);
    }

    /** Самая длинная конечная часть строки, помещающаяся в maxWidth. */
    public static String tail(Font font, String text, int maxWidth) {
        if (maxWidth <= 0) {
            return "";
        }

        if (width(font, text) <= maxWidth) {
            return text;
        }

        int low = 0;
        int high = text.length();

        while (low < high) {
            int mid = (low + high + 1) >>> 1;

            if (width(font, text.substring(text.length() - mid)) <= maxWidth) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }

        return text.substring(text.length() - low);
    }

    public static void draw(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow) {
        if (!text.isEmpty()) {
            if (!net.developer.chromavisuals.client.gui.components.UiTheme.menuActive) {
                text = net.developer.chromavisuals.Translations.hudText(text);
            }
            g.text(font, sequence(text, false), x, y, net.developer.chromavisuals.client.gui.components.UiTheme.readable(color), shadow);
        }
    }

    public static void drawBold(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow) {
        if (text.isEmpty()) return;
        if (!net.developer.chromavisuals.client.gui.components.UiTheme.menuActive) {
            text = net.developer.chromavisuals.Translations.hudText(text);
        }
        drawBoldLiteral(g, font, text, x, y, color, shadow);
    }

    public static void drawLiteral(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow) {
        if (!text.isEmpty()) {
            g.text(font, sequence(text, false), x, y, net.developer.chromavisuals.client.gui.components.UiTheme.readable(color), shadow);
        }
    }

    /** Draw already localized names verbatim, without applying Chroma's HUD glossary. */
    public static void drawBoldLiteral(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow) {
        if (!text.isEmpty()) {
            g.text(font, sequence(text, true), x, y, net.developer.chromavisuals.client.gui.components.UiTheme.readable(color), shadow);
        }
    }
}
