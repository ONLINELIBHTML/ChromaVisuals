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
import java.util.Set;
import java.util.Collections;
import java.util.IdentityHashMap;
import net.developer.chromavisuals.module.hud.HudViewport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
    private static Object connection, world, player;
    private static final Logger LOG=LoggerFactory.getLogger("ChromaVisuals/HudPanels");
    private static final Set<AssistModule> failed=Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<String> drawFailed=new java.util.HashSet<>();
    private static final List<String> scratch=new ArrayList<>();
    private static final List<String> translated=new ArrayList<>();

    static {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> client.execute(() -> releaseDisconnected(handler)));
        // The title screen never invokes the world HUD. Also handle unloaded worlds even
        // when a disconnect callback was delayed or the HUD was hidden on the last frame.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if ((connection != null || world != null || player != null)
                    && (client.getConnection() == null || client.level == null || client.player == null)) {
                releaseSession();
            }
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(
                client -> releaseSession());
    }

    private HudPanels() {
    }

    // Runs on the client thread. A late IO event must not retire a newer world's rows.
    private static void releaseDisconnected(Object handler) {
        if (handler != null && connection == handler) releaseSession();
    }

    private static void releaseSession() {
        clearSession();
        connection = world = player = null;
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
        int visibleRows;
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
            return HudViewport.clampPosition(hudX(),screenW,width,hudScale());
        }

        @Override
        public int hudDrawY() {
            int screenH = Minecraft.getInstance().getWindow().getGuiScaledHeight();
            return HudViewport.clampPosition(hudY(),screenH,height,hudScale());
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
        float scale=HudViewport.scale(panel.hudScale());
        if(mouseX<panel.hudDrawX()||mouseX>=panel.hudDrawX()+panel.width*scale)return null;
        int lineH=HudStyle.style()==HudStyle.GLASS?LINE_H+1:LINE_H;
        int index=HudViewport.rowAt((mouseY-panel.hudDrawY())/scale,HudStyle.padY(),lineH,panel.visibleRows);
        return index>=0 && index<panel.shownOwners.size()?panel.shownOwners.get(index):null;
    }

    /** Экранный прямоугольник строки функции в панели: {y, h} или null. */
    public static int[] lineBounds(HudDraggable element, AssistModule owner) {
        if (!(element instanceof Panel panel)) {
            return null;
        }
        int lineH = HudStyle.style() == HudStyle.GLASS ? LINE_H + 1 : LINE_H;
        int first = panel.shownOwners.indexOf(owner);
        int last = Math.min(panel.visibleRows-1,panel.shownOwners.lastIndexOf(owner));
        if (first < 0 || first>last) {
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

    private static void clearSession() {
        failed.clear();drawFailed.clear();
        scratch.clear();translated.clear();
        for(Panel panel:PANELS.values()) {
            panel.active=false; panel.visibleRows=0;
            panel.lines.clear();panel.colors.clear();panel.owners.clear();
            panel.shownLines.clear();panel.shownColors.clear();panel.shownOwners.clear();
            panel.width=panel.height=0;
        }
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft client=Minecraft.getInstance();
        if(client.getConnection()==null||client.level==null||client.player==null) {
            releaseSession();
            return;
        }
        if(connection!=client.getConnection()||world!=client.level||player!=client.player) {
            releaseSession();
            connection=client.getConnection();world=client.level;player=client.player;
        }
        if(client.options.hideGui||!ModConfig.hudEnabled) {
            clearSession();
            return;
        }

        for (Panel panel : PANELS.values()) {
            panel.lines.clear();
            panel.colors.clear();
            panel.owners.clear();
        }

        // One broken data source must not suppress unrelated HUD modules, and don't publish partial rows.
        for(Module module:ModuleManager.all()) {
            if(!module.isEnabled()||!(module instanceof AssistModule assist))continue;
            scratch.clear();translated.clear();
            try {
                assist.collectLines(scratch);
                net.developer.chromavisuals.module.overview.StreamerModeModule.filter(module,scratch);
                int color=assist.color();
                for(String line:scratch) {
                    if(line!=null&&!line.isBlank())translated.add(net.developer.chromavisuals.Translations.hudLine(line));
                }
                if(!translated.isEmpty()) {
                    Panel panel=panelFor(assist);
                    for(String line:translated) {
                        if(line==null||line.isEmpty())continue;
                        panel.lines.add(line);panel.colors.add(color);panel.owners.add(assist);
                    }
                }
                failed.remove(assist);
            } catch(RuntimeException ex) {
                if(failed.add(assist))LOG.warn("HUD data provider failed: "+assist.name(),ex);
            }
        }

        Font font = client.font;
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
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

            if(appear<=0.01f||panel.shownLines.isEmpty()) {
                panel.visibleRows=0;
                continue;
            }
            float scale=HudViewport.scale(panel.hudScale());
            int availableW=HudViewport.logical(screenW,scale);
            int rows=HudViewport.rows(screenH,scale,padY*2,lineH,panel.shownLines.size());
            if(availableW<padX*2+15||rows==0) {panel.active=false;panel.visibleRows=0;continue;}
            int hidden=panel.shownLines.size()-rows;
            // Reserve one row for an overflow notice when at least two rows fit.
            int contentRows=hidden>0&&rows>1?rows-1:rows;
            panel.visibleRows=contentRows;
            hidden=panel.shownLines.size()-contentRows;
            boolean overflow=hidden>0&&rows>contentRows;
            String notice=overflow?"+"+hidden+(ModConfig.descriptionsRussian?" строк":" more"):"";
            int width=overflow?ModFont.width(font,notice):0;
            for(int i=0;i<contentRows;i++) {
                String line=panel.shownLines.get(i);
                int cut=iconEnd(line);
                width=Math.max(width,cut<0?ModFont.width(font,line):ModFont.width(font,line.substring(cut+1))+11);
            }
            int target=Math.min(availableW,width+padX*2+4);
            panel.width=Math.min(availableW,panel.width<=0?target:Math.max(target,panel.width-1));
            panel.height=(contentRows+(overflow?1:0))*lineH+padY*2-1;
            int x=panel.hudDrawX(),y=panel.hudDrawY();
            var pose=graphics.pose();
            pose.pushMatrix();
            try {
                pose.translate(x,y);pose.scale(scale,scale);pose.translate(-x,-y);
                HudStyle.panel(graphics,x,y,panel.width,panel.height,appear);
                boolean rightSide=x+panel.width*scale/2>screenW/2f;
                int textX=x+padX+(HudStyle.style()==HudStyle.GLASS&&!rightSide?2:0);
                int maxText=Math.max(0,x+panel.width-padX-textX);
                int ty=y+padY+1;
                for(int i=0;i<contentRows;i++) {
                    String line=panel.shownLines.get(i);
                    int cut=iconEnd(line), inset=0;
                    if(cut>=0) {
                        net.minecraft.resources.Identifier sprite=net.minecraft.resources.Identifier.tryParse(line.substring(1,cut));
                        if(sprite!=null&&maxText>=11) {
                            if(line.charAt(0)==AssistModule.ITEM) {
                                var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(sprite);
                                if(item!=null) {
                                    pose.pushMatrix();
                                    try {
                                        pose.translate(textX-0.5f,ty-1.5f);pose.scale(0.625f,0.625f);
                                        graphics.item(new net.minecraft.world.item.ItemStack(item),0,0);
                                    } finally {pose.popMatrix();}
                                }
                            } else {
                                graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,sprite,textX,ty-1,9,9,
                                        UiTheme.withAlpha(0xFFFFFFFF,appear));
                            }
                            inset=11;
                        }
                        line=line.substring(cut+1);
                    }
                    HudStyle.labeledLine(graphics,font,ModFont.head(font,line,maxText-inset),textX+inset,ty,panel.shownColors.get(i),appear);
                    ty+=lineH;
                }
                if(overflow)HudStyle.text(graphics,font,ModFont.head(font,notice,maxText),textX,ty,HudStyle.LABEL,appear);
                drawFailed.remove(panel.id);
            } catch(RuntimeException ex) {
                // Restore the pose even if a custom item renderer fails; continue with other panels.
                if(drawFailed.add(panel.id))LOG.warn("HUD panel draw failed: "+panel.id,ex);
            } finally {pose.popMatrix();}

        }
    }
}
