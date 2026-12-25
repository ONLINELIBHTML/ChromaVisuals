package net.developer.chromavisuals.client.gui.components;

import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.api.module.Setting;
import net.developer.chromavisuals.client.WorldPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Живое превью визуалов на игроке. Переключатель сверху выбирает режим:
 * "В меню" - модель игрока прямо в окне с нарисованным эффектом (меняется вместе с настройками),
 * "В мире" - кнопка, которая закрывает меню и показывает настоящий эффект на вас в виде от третьего лица.
 */
public final class VisualPreview extends UiElement {
    public static final int H = 190;

    /** Функции, у которых есть превью. */
    private static final Set<String> SUPPORTED = Set.of("China Hat", "Aura", "Ground Aura", "Ambient Mist", "Trails",
            "Elytra Trail", "Projectile Trails", "Jump Effect", "Landing Effect", "Chroma Cape","Motion Art","Neon Studio");

    /** Пока true, модель в превью поворачивается спиной (виден плащ). Читает миксин InventoryScreen. */
    public static boolean showBack;

    private final List<Module> modules;
    private final Runnable reopen;
    private float time;
    private final int[] menuBtn = new int[4];
    private final int[] worldBtn = new int[4];
    private final int[] goBtn = new int[4];

    public VisualPreview(List<Module> modules, int width, Runnable reopen) {
        this.modules = modules;
        this.reopen = reopen;
        this.size(width, H);
    }

    public static boolean supports(Module m) {
        return SUPPORTED.contains(m.name());
    }

    public static List<Module> supported(List<Module> parts) {
        List<Module> out = new ArrayList<>();
        for (Module m : parts) {
            if (supports(m)) {
                out.add(m);
            }
        }
        return out;
    }

    /** Что рисовать: включённые части, а если ни одна не включена - все. */
    private List<Module> shown() {
        if (this.modules.size() == 1) {
            return this.modules;
        }
        List<Module> on = new ArrayList<>();
        for (Module m : this.modules) {
            if (m.isEnabled()) {
                on.add(m);
            }
        }
        return on.isEmpty() ? this.modules : on;
    }

    @Override
    public void render(GuiGraphicsExtractor g, Font font, float dt) {
        this.time += dt;
        UiTheme.rrect(g, this.x, this.y, this.w, this.h, 8, UiTheme.PANEL);
        UiTheme.rrectBorder(g, this.x, this.y, this.w, this.h, 8, UiTheme.BORDER);
        UiTheme.textBold(g, font, "PREVIEW", this.x + 12, this.y + 10, UiTheme.TEXT_DIM);

        // переключатель режима
        String a = "In menu";
        String b = "In world";
        int aw = UiTheme.width(font, a) + 16;
        int bw = UiTheme.width(font, b) + 16;
        int sx = this.x + this.w - 12 - aw - bw;
        int sy = this.y + 6;
        UiTheme.rrect(g, sx, sy, aw + bw, 16, 8, UiTheme.TRACK);
        boolean world = ModConfig.previewInWorld;
        int selX = world ? sx + aw : sx;
        UiTheme.rrect(g, selX, sy, world ? bw : aw, 16, 8, UiTheme.accent());
        UiTheme.textCentered(g, font, a, sx + aw / 2, sy + 4, world ? UiTheme.TEXT_DIM : 0xFFFFFFFF);
        UiTheme.textCentered(g, font, b, sx + aw + bw / 2, sy + 4, world ? 0xFFFFFFFF : UiTheme.TEXT_DIM);
        set(this.menuBtn, sx, sy, aw, 16);
        set(this.worldBtn, sx + aw, sy, bw, 16);

        int top = this.y + 28;
        int areaH = this.h - 28 - 8;
        if (world) {
            this.renderWorldMode(g, font, top, areaH);
        } else {
            this.renderModel(g, font, top, areaH);
        }
    }

    private void renderWorldMode(GuiGraphicsExtractor g, Font font, int top, int areaH) {
        int cx = this.x + this.w / 2;
        String hint = "The menu closes and you see the real effect on yourself from the side.";
        String hint2 = "Walk around to see trails. Press Esc to come back here.";
        UiTheme.textCentered(g, font, hint, cx, top + areaH / 2 - 30, UiTheme.TEXT_DIM);
        UiTheme.textCentered(g, font, hint2, cx, top + areaH / 2 - 18, UiTheme.TEXT_FAINT);
        String label = "Watch in world";
        int bw = UiTheme.width(font, label) + 40;
        int bx = cx - bw / 2;
        int by = top + areaH / 2;
        boolean over = this.hovered && inside(this.goBtn, this.mouseX, this.mouseY);
        UiTheme.rrect(g, bx, by, bw, 24, 6, over ? UiTheme.lerpColor(UiTheme.accent(), 0xFFFFFFFF, 0.18f) : UiTheme.accent());
        UiTheme.textCentered(g, font, label, cx, by + 8, 0xFFFFFFFF);
        set(this.goBtn, bx, by, bw, 24);
    }

    private void renderModel(GuiGraphicsExtractor g, Font font, int top, int areaH) {
        set(this.goBtn, 0, 0, 0, 0);
        int bx = this.x + 8;
        int bw = this.w - 16;
        UiTheme.gradientV(g, bx, top, bx + bw, top + areaH, 0xFF243049, 0xFF10131D);
        // пол
        UiTheme.fill(g, bx, top + areaH - 22, bx + bw, top + areaH, 0x40000000);

        float s = Math.min(46f, (areaH - 40) / 2.4f);
        int cx = bx + bw / 2;
        int fy = top + areaH - 24;
        List<Module> list = this.shown();

        g.enableScissor(bx, top, bx + bw, top + areaH);
        for (Module m : list) {
            this.drawEffect(g, m, cx, fy, s, true);
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            int half = Math.round(s * 1.2f);
            int y1 = Math.round(fy - 1.8f * s) - 10;
            int y2 = fy + 10;
            float mx = (float) (this.hovered ? this.mouseX : cx + Math.sin(this.time * 0.8f) * 60f);
            float my = (float) (this.hovered ? this.mouseY : fy - 1.4f * s);
            // модель рисуется отдельным проходом без масштаба окна меню, поэтому переводим координаты сами
            float k = UiTheme.uiScale;
            g.pose().pushMatrix();
            g.pose().scale(1f / k, 1f / k);
            boolean cape = false;
            for (Module m : list) {
                cape |= m.name().equals("Chroma Cape");
            }
            if (cape) {
                net.developer.chromavisuals.module.visuals.ChromaCapeModule.markPreview();
            }
            showBack = cape;
            InventoryScreen.extractEntityInInventoryFollowsMouse(g, Math.round((cx - half) * k), Math.round(y1 * k),
                    Math.round((cx + half) * k), Math.round(y2 * k), Math.round(s * k), 0.0625f, mx * k, my * k, mc.player);
            showBack = false;
            g.pose().popMatrix();
        }
        g.nextStratum();
        for (Module m : list) {
            this.drawEffect(g, m, cx, fy, s, false);
        }
        g.disableScissor();

        StringBuilder names = new StringBuilder();
        for (Module m : list) {
            if (names.length() > 0) {
                names.append(" + ");
            }
            names.append(m.name());
        }
        UiTheme.text(g, font, names.toString(), bx + 6, top + 5, UiTheme.withAlpha(0xFFFFFFFF, 0.7f));
    }

    // ------------------------------------------------------------------ эффекты

    private void drawEffect(GuiGraphicsExtractor g, Module m, int cx, int fy, float s, boolean back) {
        switch (m.name()) {
            case "China Hat" -> {
                if (!back) {
                    this.chinaHat(g, m, cx, fy, s);
                }
            }
            case "Neon Studio" -> {
                if (back && bool(m,"Jump Halo",true)) {
                    float t=time%1f;
                    float r=num(m,"Halo Radius",1.35f)*s*t*(2-t);
                    ellipseOutline(g,cx,fy,r,r*0.26f,UiTheme.withAlpha(NeonStudioModule.spectrum(t),1-t));
                    int style=mode(m,"Halo Style");
                    for (int i=0;i<18 && style>0;i++) {
                        double a=i*0.3491+time*3;
                        float d=style==4?(1+i%6)/6f:style==3?0.78f:0.9f;
                        dot(g,cx+(int)(r*d*Math.cos(a)),fy+(int)(r*d*0.26*Math.sin(a))-(style==2?i%3*3:0),
                                1-t,NeonStudioModule.spectrum(i/18f));
                    }
                }
            }
            case "Motion Art" -> {
                if (back && bool(m,"Footprints",true)) for (int i=0;i<5;i++)
                    dot(g,cx-(int)(i*s*0.26f),fy+i%2*4,1-i*0.18f,NeonStudioModule.spectrum(i*0.2f));
                int pet=mode(m,"Companion");
                if (!back && pet!=0) {
                    int x=cx+(int)(s*0.78), y=fy-(int)(s*(1.6+0.1*Math.sin(time*3)));
                    dot(g,x,y,1,NeonStudioModule.spectrum(0));
                    if (pet==1) for (int k : new int[]{-1,1})
                        line(g,x,y,x+k*5,y-(int)(5*Math.sin(time*12)),NeonStudioModule.spectrum(1));
                    else ellipseOutline(g,x,y,6,3,NeonStudioModule.spectrum(1));
                }
            }
            case "Aura" -> this.aura(g, m, cx, fy, s, back);
            case "Ground Aura" -> {
                if (back) {
                    this.groundAura(g, m, cx, fy, s);
                }
            }
            case "Ambient Mist" -> this.mist(g, m, cx, fy, s, back);
            case "Trails" -> {
                if (back) {
                    this.trail(g, m, cx, fy, s);
                }
            }
            case "Elytra Trail" -> {
                if (back) {
                    this.elytraTrail(g, m, cx, fy, s);
                }
            }
            case "Chroma Cape" -> {
                // плащ рисует сама модель игрока
            }
            case "Projectile Trails" -> {
                if (!back) {
                    this.projectile(g, m, cx, fy, s);
                }
            }
            default -> {
                if (back) {
                    this.pulseRing(g, cx, fy, s);
                }
            }
        }
    }

    private void chinaHat(GuiGraphicsExtractor g, Module m, int cx, int fy, float s) {
        int style = mode(m, "Style");
        int c1 = color(m, "Color", 0xFFFF468C);
        int c2 = color(m, "Second Color", 0xFF50C8FF);
        float opacity = num(m, "Opacity", 60f) / 100f;
        float r = num(m, "Size", 0.7f) * s;
        float h = num(m, "Height", 0.3f) * s;
        float spd = num(m, "Speed", 1f);
        int base = Math.round(fy - 1.95f * s);
        int apex = Math.round(base - h);
        int rows = Math.max(1, base - apex);
        for (int yy = apex; yy <= base; yy++) {
            float t = (yy - apex) / (float) rows;
            int half = Math.round(r * t);
            int col = switch (style) {
                case 1 -> UiTheme.lerpColor(c1, c2, t);
                case 2 -> rainbow(this.time * 0.3f * spd + t * 0.5f);
                case 3 -> 0xFF0A1A0A;
                case 4 -> UiTheme.lerpColor(0xFF120A2A, 0xFF3A1E6A, t);
                case 5 -> 0xFF101018;
                case 6 -> 0xFFDDEEFF;
                default -> c1;
            };
            float a = style == 6 ? opacity * 0.5f : opacity;
            UiTheme.fill(g, cx - half, yy, cx + half + 1, yy + 1, UiTheme.withAlpha(col, a));
            if (style == 3 && ((yy + (int) (this.time * 20 * spd)) % 4 == 0)) {
                for (int k = -half; k < half; k += 5) {
                    UiTheme.fill(g, cx + k, yy, cx + k + 1, yy + 1, 0xC040FF60);
                }
            }
            if (style == 4 && ((yy * 31 + (int) (this.time * 3)) % 7 == 0)) {
                UiTheme.fill(g, cx - half / 2, yy, cx - half / 2 + 1, yy + 1, 0xE0FFFFFF);
            }
        }
        // нижний край шляпы - узкий эллипс
        int er = Math.max(1, Math.round(r * 0.18f));
        for (int dy = 0; dy <= er; dy++) {
            float k = (float) Math.sqrt(Math.max(0f, 1f - (dy / (float) er) * (dy / (float) er)));
            int half = Math.round(r * k);
            int col = style == 2 ? rainbow(this.time * 0.3f * spd + 0.5f) : style == 1 ? c2 : style == 5 ? 0xFF101018 : c1;
            UiTheme.fill(g, cx - half, base + dy, cx + half + 1, base + dy + 1, UiTheme.withAlpha(col, opacity * 0.85f));
        }
        if (bool(m, "Glowing Edge", true) || style == 5) {
            int edge = style == 5 ? c2 : UiTheme.lerpColor(style == 1 ? c2 : c1, 0xFFFFFFFF, 0.4f);
            line(g, cx, apex, Math.round(cx - r), base, edge);
            line(g, cx, apex, Math.round(cx + r), base, edge);
            UiTheme.fill(g, Math.round(cx - r), base, Math.round(cx + r) + 1, base + 1, edge);
        }
    }

    private void aura(GuiGraphicsExtractor g, Module m, int cx, int fy, float s, boolean back) {
        int shape = mode(m, "Shape");
        int c = color(m, "Color", 0xFFAA5AFF);
        boolean rb = bool(m, "Rainbow", false);
        float r = num(m, "Radius", 0.8f) * s;
        float spd = num(m, "Speed", 1f);
        int n = shape==5?3:16;
        for (int i = 0; i < n; i++) {
            float a = this.time * 1.6f * spd + i * (float) (Math.PI * 2 / n);
            float depth = (float) Math.sin(a);
            if ((depth < 0) != back) {
                continue;
            }
            float px = cx + (float) Math.cos(a) * r;
            float py = switch (shape) {
                case 1 -> fy - 2.05f * s + depth * r * 0.15f;
                case 2 -> fy - ((i / (float) n + this.time * 0.25f * spd) % 1f) * 2f * s;
                case 3,5,6 -> fy - 1.0f * s + (float) Math.sin(a * 2) * s * 0.4f;
                case 4 -> fy - 1.3f * s - Math.abs((float) Math.cos(a)) * s * 0.4f;
                default -> fy - 1.0f * s + depth * r * 0.2f;
            };
            int col = rb ? rainbow(this.time * 0.2f + i / (float) n) : c;
            if (shape==5) ellipseOutline(g,Math.round(px),Math.round(py),5,2,NeonStudioModule.spectrum(1));
            if (shape==6) {
                double next=a+Math.PI*2/n;
                line(g,Math.round(px),Math.round(py),cx+(int)(Math.cos(next)*r),fy-(int)(s*(1-Math.sin(next*2)*0.4)),NeonStudioModule.spectrum(1));
            }
            dot(g, Math.round(px), Math.round(py), back ? 0.55f : 1f, col);
        }
    }

    private void groundAura(GuiGraphicsExtractor g, Module m, int cx, int fy, float s) {
        int cm = mode(m, "Color Mode");
        int c1 = color(m, "Color", 0xFFAA5AFF);
        int c2 = color(m, "Second Color", 0xFF3CC8FF);
        float r = num(m, "Radius", 0.9f) * s;
        float bright = num(m, "Brightness", 70f) / 100f;
        float pulse = 0.85f + 0.15f * (float) Math.sin(this.time * 2.5f * num(m, "Speed", 1f));
        if (cm == 3) {
            cm = 1;
            c1 = NeonStudioModule.spectrum(0);
            c2 = NeonStudioModule.spectrum(1);
        }
        if (mode(m,"Style") == 6) {
            ellipseOutline(g,cx,fy,r*0.8f,r*0.224f,c1);
            for (int i = 0; i < 4; i++) {
                float a = i*1.570796f - time;
                dot(g,cx + Math.round(r*(float)Math.cos(a)),fy+Math.round(0.28f*r*(float)Math.sin(a)),bright,c2);
            }
        }
        int rings = 14;
        for (int k = rings; k >= 1; k--) {
            float t = k / (float) rings;
            int col = cm == 2 ? rainbow(this.time * 0.2f + t) : cm == 1 ? UiTheme.lerpColor(c1, c2, t) : c1;
            ellipse(g, cx, fy, r * t * pulse, r * t * 0.28f * pulse, UiTheme.withAlpha(col, bright * 0.18f));
        }
        // светящийся край
        int edge = cm == 2 ? rainbow(this.time * 0.2f) : cm == 1 ? c2 : c1;
        ellipseOutline(g, cx, fy, r * pulse, r * 0.28f * pulse, UiTheme.withAlpha(edge, Math.min(1f, bright + 0.2f)));
    }

    private void mist(GuiGraphicsExtractor g, Module m, int cx, int fy, float s, boolean back) {
        int cm = mode(m, "Colors");
        int c1 = color(m, "Mist Color", 0xFFC8D4E8);
        int c2 = color(m, "Color 2", 0xFF785AFF);
        int n = 3 + Math.round(num(m, "Density", 4f)) * 2;
        float size = Math.max(2f, num(m, "Size", 0.2f) * s * 0.9f);
        for (int i = 0; i < n; i++) {
            float a = this.time * 0.35f + i * 2.4f;
            float depth = (float) Math.sin(a);
            if ((depth < 0) != back) {
                continue;
            }
            float px = cx + (float) Math.cos(a) * s * (1.1f + (i % 3) * 0.35f);
            float py = fy - s * (0.3f + ((i * 0.37f + this.time * 0.05f) % 1f) * 1.8f);
            int col = switch (cm) {
                case 0 -> UiTheme.accent();
                case 2 -> rainbow(this.time * 0.1f + i / (float) n);
                case 3 -> UiTheme.lerpColor(c1, c2, i / (float) Math.max(1, n - 1));
                default -> c1;
            };
            float a2 = back ? 0.5f : 0.9f;
            for (int k = 3; k >= 1; k--) {
                int rr = Math.round(size * k / 2f);
                UiTheme.fill(g, Math.round(px) - rr, Math.round(py) - rr, Math.round(px) + rr, Math.round(py) + rr,
                        UiTheme.withAlpha(col, a2 * (0.12f + 0.2f * (3 - k))));
            }
        }
    }

    private void trail(GuiGraphicsExtractor g, Module m, int cx, int fy, float s) {
        int cm = mode(m, "Colors");
        int c1 = color(m, "Color 1", 0xFF965AFF);
        int c2 = color(m, "Color 2", 0xFF3CC8FF);
        float len = num(m, "Length", 1.2f);
        float th = num(m, "Trail Height", 2f) * s * 0.5f;
        float startH = num(m, "Start Height", 0f) * s;
        float bright = num(m, "Brightness", 0.85f);
        int segs = Math.round(30 + len * 30);
        int step = 2;
        for (int i = 0; i < segs; i++) {
            float t = i / (float) segs;
            int px = cx - 4 - i * step;
            float wave = (float) Math.sin(this.time * 3f - i * 0.12f) * s * 0.12f;
            int yBottom = Math.round(fy - startH + wave);
            int yTop = Math.round(yBottom - th);
            int col = switch (cm) {
                case 0 -> rainbow(this.time * 0.25f + t);
                case 1 -> UiTheme.accent();
                case 3 -> UiTheme.lerpColor(c1, c2, t);
                case 4 -> NeonStudioModule.spectrum(t);
                default -> c1;
            };
            float a = bright * (1f - t) * 0.75f;
            if (mode(m,"Style") >= 2) {
                int off = Math.round(th * 0.36f * (float)Math.sin(this.time*4 - t*9));
                if (mode(m,"Style")==3) off=(int)(th*0.3*Math.sin(px*983.124));
                if (mode(m,"Style")==4) off=(int)(th*0.25*Math.sin(time*2-t*5));
                dot(g, px, fy - Math.round(startH + th*0.75f) + off, a, col);
                dot(g, px, fy - Math.round(startH + th*0.75f) - off, a, cm == 4 ? NeonStudioModule.spectrum(1-t) : col);
                continue;
            }
            UiTheme.gradientV(g, px, yTop, px + step, yBottom, UiTheme.withAlpha(col, a * 0.35f), UiTheme.withAlpha(col, a));
        }
    }

    private void elytraTrail(GuiGraphicsExtractor g, Module m, int cx, int fy, float s) {
        int style = mode(m, "Style");
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 40; i++) {
                float t = i / 40f;
                int px = Math.round(cx + side * (s * 0.35f + i * 1.6f));
                int py = Math.round(fy - 1.4f * s + i * 0.9f + (float) Math.sin(this.time * 4f - i * 0.3f) * 2f);
                int col = switch (style) {
                    case 0 -> 0xFFE8EEF5;
                    case 2 -> i % 6 < 2 ? 0xFFFFD060 : 0xFFFF6040;
                    case 3 -> rainbow(this.time * 0.3f + t);
                    default -> 0xFFFFF4B0;
                };
                if (style == 1 && (i + (int) (this.time * 10)) % 3 != 0) {
                    continue;
                }
                UiTheme.fill(g, px, py, px + 2, py + 2, UiTheme.withAlpha(col, 1f - t));
            }
        }
    }

    private void projectile(GuiGraphicsExtractor g, Module m, int cx, int fy, float s) {
        int style = mode(m, "Style");
        float p = (this.time * 0.6f) % 1f;
        int ax = Math.round(cx - 1.6f * s + p * 3.2f * s);
        int ay = Math.round(fy - 1.6f * s - (float) Math.sin(p * Math.PI) * s * 0.4f);
        for (int i = 0; i < 30; i++) {
            float q = p - i * 0.012f;
            if (q < 0) {
                break;
            }
            int px = Math.round(cx - 1.6f * s + q * 3.2f * s);
            int py = Math.round(fy - 1.6f * s - (float) Math.sin(q * Math.PI) * s * 0.4f);
            int col = switch (style) {
                case 1 -> 0xFFFF8A2A;
                case 2 -> 0xFF4FE3FF;
                case 3 -> 0xFFF4F0FF;
                case 4 -> 0xFFFF5A8A;
                case 5 -> 0xFFFFE070;
                default -> rainbow(i / 30f + this.time * 0.3f);
            };
            UiTheme.fill(g, px, py, px + 2, py + 2, UiTheme.withAlpha(col, 1f - i / 30f));
        }
        UiTheme.fill(g, ax - 3, ay, ax + 3, ay + 1, 0xFFD8D0C0);
        UiTheme.fill(g, ax + 3, ay - 1, ax + 4, ay + 2, 0xFFB0B0B0);
    }

    private void pulseRing(GuiGraphicsExtractor g, int cx, int fy, float s) {
        float p = (this.time * 0.8f) % 1f;
        ellipseOutline(g, cx, fy, s * (0.3f + p), s * (0.3f + p) * 0.28f, UiTheme.withAlpha(UiTheme.accent(), 1f - p));
    }

    // ------------------------------------------------------------------ рисование

    private static void dot(GuiGraphicsExtractor g, int x, int y, float a, int col) {
        UiTheme.fill(g, x - 2, y - 2, x + 3, y + 3, UiTheme.withAlpha(col, a * 0.25f));
        UiTheme.fill(g, x - 1, y - 1, x + 2, y + 2, UiTheme.withAlpha(col, a));
    }

    private static void ellipse(GuiGraphicsExtractor g, int cx, int cy, float rx, float ry, int col) {
        int h = Math.max(1, Math.round(ry));
        for (int dy = -h; dy <= h; dy++) {
            float k = (float) Math.sqrt(Math.max(0f, 1f - (dy / (float) h) * (dy / (float) h)));
            int half = Math.round(rx * k);
            UiTheme.fill(g, cx - half, cy + dy, cx + half + 1, cy + dy + 1, col);
        }
    }

    private static void ellipseOutline(GuiGraphicsExtractor g, int cx, int cy, float rx, float ry, int col) {
        int n = Math.max(24, Math.round(rx * 2));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            int px = Math.round(cx + (float) Math.cos(a) * rx);
            int py = Math.round(cy + (float) Math.sin(a) * ry);
            UiTheme.fill(g, px, py, px + 1, py + 1, col);
        }
    }

    private static void line(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int col) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i++) {
            float t = steps == 0 ? 0 : i / (float) steps;
            int px = Math.round(x0 + (x1 - x0) * t);
            int py = Math.round(y0 + (y1 - y0) * t);
            UiTheme.fill(g, px, py, px + 1, py + 1, col);
        }
    }

    private static int rainbow(float t) {
        float hue = t - (float) Math.floor(t);
        return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.7f, 1f) & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ настройки функции

    private static Setting find(Module m, String name) {
        for (Setting s : m.settings()) {
            if (s.name().equals(name)) {
                return s;
            }
        }
        return null;
    }

    private static int color(Module m, String name, int def) {
        return find(m, name) instanceof ColorSetting c ? c.argb() | 0xFF000000 : def;
    }

    private static float num(Module m, String name, float def) {
        return find(m, name) instanceof NumberSetting n ? n.get() : def;
    }

    private static int mode(Module m, String name) {
        return find(m, name) instanceof ModeSetting s ? s.index() : 0;
    }

    private static boolean bool(Module m, String name, boolean def) {
        return find(m, name) instanceof BooleanSetting b ? b.get() : def;
    }

    private static void set(int[] r, int x, int y, int w, int h) {
        r[0] = x;
        r[1] = y;
        r[2] = w;
        r[3] = h;
    }

    private static boolean inside(int[] r, double mx, double my) {
        return r[2] > 0 && mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) {
            return false;
        }
        if (inside(this.menuBtn, mx, my)) {
            ModConfig.previewInWorld = false;
            playClick();
            return true;
        }
        if (inside(this.worldBtn, mx, my)) {
            ModConfig.previewInWorld = true;
            playClick();
            return true;
        }
        if (ModConfig.previewInWorld && inside(this.goBtn, mx, my)) {
            playClick();
            WorldPreview.start(this.shown(), this.reopen);
            return true;
        }
        return false;
    }
}
