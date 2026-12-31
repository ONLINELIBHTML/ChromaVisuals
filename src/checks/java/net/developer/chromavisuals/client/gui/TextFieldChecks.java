package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.TextField;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.FormattedText;
import org.lwjgl.glfw.GLFW;

/** Exercises the actual menu widget without requiring a window or GPU. */
public final class TextFieldChecks {
    private static void equal(String expected, TextField field, String what) {
        if (!expected.equals(field.value()))
            throw new AssertionError(what + ": expected " + expected + ", got " + field.value());
    }

    private static void key(TextField field, int key) {
        field.keyPressed(new KeyEvent(key, 0, 0));
    }

    public static void run() {
        Font font = new Font(null) {
            @Override public int width(FormattedText text) {
                return 6 * text.getString().length();
            }
        };
        TextField field = new TextField("Search");
        field.w = 34; // Three six-pixel characters plus the field padding.
        field.setFocused(true);

        field.setValue("ABCDEFGHIJ");
        key(field, GLFW.GLFW_KEY_HOME);
        field.placeCursorAt(font, 8); // first pixel of the visible ABC
        field.charTyped(new CharacterEvent('X'));
        equal("XABCDEFGHIJ", field, "click on clipped prefix");

        field.setValue("ABCDEFGHIJ");
        key(field, GLFW.GLFW_KEY_HOME);
        field.placeCursorAt(font, 28); // after visible ABC, not after J
        field.charTyped(new CharacterEvent('X'));
        equal("ABCXDEFGHIJ", field, "end of clipped prefix");

        field.setValue("ABCDEFGHIJ");
        for (int i = 0; i < 4; i++) key(field, GLFW.GLFW_KEY_LEFT);
        field.placeCursorAt(font, 14); // DEF currently visible; click between D and E
        field.charTyped(new CharacterEvent('X'));
        equal("ABCDXEFGHIJ", field, "click on clipped middle");

        field.setValue("ABCDEFGHIJ");
        field.placeCursorAt(font, 20); // HIJ visible; click before J
        field.charTyped(new CharacterEvent('X'));
        equal("ABCDEFGHIXJ", field, "click on clipped suffix");

        String glyph = "\uD83C\uDF0C";
        field.setValue("A" + glyph + "B");
        key(field, GLFW.GLFW_KEY_LEFT);
        key(field, GLFW.GLFW_KEY_BACKSPACE);
        equal("AB", field, "backspace removes whole code point");
        field.setValue("A" + glyph + "B");
        key(field, GLFW.GLFW_KEY_HOME);
        key(field, GLFW.GLFW_KEY_RIGHT);
        key(field, GLFW.GLFW_KEY_DELETE);
        equal("AB", field, "delete removes whole code point");
        field.maxLength(2);
        field.setValue("A" + glyph);
        equal("A", field, "length limit never stores half a surrogate pair");
        field.charTyped(new CharacterEvent(0x1F30C));
        equal("A", field, "typed glyph that cannot fit is rejected intact");

        // Non-label values must use literal metrics even when mouse input happens
        // outside the menu render pass. "Thunderstorm" is a real HUD glossary key.
        boolean oldLanguage = ModConfig.descriptionsRussian, oldMenu = UiTheme.menuActive;
        try {
            ModConfig.descriptionsRussian = true;
            UiTheme.menuActive = false;
            if (!"Гроза".equals(Translations.hudText("Thunderstorm")))
                throw new AssertionError("Missing RU HUD fixture");
            if (ModFont.widthLiteral(font, "Thunderstorm") != 72
                    || !ModFont.tailLiteral(font, "Thunderstorm", 30).equals("storm"))
                throw new AssertionError("Literal clipping used translated width");
            TextField raw = new TextField("Search");
            raw.w = 46; // five six-pixel glyphs
            raw.setFocused(true);
            raw.setValue("Thunderstorm");
            raw.placeCursorAt(font, 8);
            raw.charTyped(new CharacterEvent('X'));
            equal("ThunderXstorm", raw, "literal clipped value during click outside menu pass");
        } finally {
            ModConfig.descriptionsRussian = oldLanguage;
            UiTheme.menuActive = oldMenu;
        }

        TextField number = new TextField("X").numeric();
        number.setValue("42");
        number.setFocused(true);
        number.keyPressed(new KeyEvent(GLFW.GLFW_KEY_A, 0, GLFW.GLFW_MOD_CONTROL));
        number.charTyped(new CharacterEvent('x'));
        equal("42", number, "filtered input must not clear selected numeric value");
        number.charTyped(new CharacterEvent('7'));
        equal("7", number, "valid replacement still uses the selection");
    }
}
