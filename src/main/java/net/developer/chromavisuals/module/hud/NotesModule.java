package net.developer.chromavisuals.module.hud;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.HudDraggable;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.TextSetting;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Заметка на экране: список дел, координаты базы, что угодно. Строки разделяются символом |. */
public class NotesModule extends Module implements HudDraggable {

    private final TextSetting text = register(new TextSetting("Text", "Your note. Use | to start a new line",
            "Get diamonds|Build a farm|Find a village", "your note", 300));
    private final net.developer.chromavisuals.api.module.ModeSetting source = register(new net.developer.chromavisuals.api.module.ModeSetting(
            "Source", "Show the text above, or the unfinished tasks from the Notepad (N)", new String[]{"Text", "Notepad To-do"}, 0));
    private final NumberSetting x = register(new NumberSetting("X", "Horizontal position", 0, 4000, 1, 6, " px"));
    private final NumberSetting y = register(new NumberSetting("Y", "Vertical position", 0, 4000, 1, 140, " px"));

    private int width = 60;
    private int height = 12;

    public NotesModule() {
        super("Notes", "Sticky note on the screen", Category.HUD, false);
        this.x.setVisible(false);
        this.y.setVisible(false);
    }

    private List<String> lines() {
        List<String> out = new ArrayList<>();
        if (this.source.index() == 1) {
            for (var todo : net.developer.chromavisuals.notepad.Notepad.todos()) {
                if (!todo.done && out.size() < 10) {
                    out.add(todo.text);
                }
            }
            return out;
        }
        for (String s : this.text.get().split("\\|")) {
            if (!s.isBlank()) {
                out.add(s.trim());
            }
        }
        return out;
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }
        List<String> lines = this.lines();
        if (lines.isEmpty()) {
            return;
        }
        int w = 0;
        for (String l : lines) {
            w = Math.max(w, ModFont.width(mc.font, "• " + l));
        }
        int rows=HudViewport.rows(g.guiHeight(),hudScale(),6,11,lines.size());
        this.width=Math.min(w+12,HudViewport.logical(g.guiWidth(),hudScale()));
        this.height=rows*11+6;
        if(rows==0||width<16)return;
        int px=hudX(),py=hudY();
        HudStyle.panel(g, px, py, this.width, this.height, 1f);
        for(int i=0;i<rows;i++) {
            String line=i==rows-1&&lines.size()>rows&&rows>1?"+"+(lines.size()-rows+1):"• "+lines.get(i);
            ModFont.draw(g,mc.font,ModFont.head(mc.font,line,width-12),px+6,py+4+i*11,0xFFF4F5FA,false);
        }
    }

    @Override
    public String hudLabel() {
        return "Notes";
    }

    @Override
    public int hudX() {
        return HudViewport.clampPosition(Math.round(x.get()),Minecraft.getInstance().getWindow().getGuiScaledWidth(),width,hudScale());
    }

    @Override
    public int hudY() {
        return HudViewport.clampPosition(Math.round(y.get()),Minecraft.getInstance().getWindow().getGuiScaledHeight(),height,hudScale());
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
    public void setHudPosition(int hx, int hy) {
        this.x.set(hx);
        this.y.set(hy);
    }
}
