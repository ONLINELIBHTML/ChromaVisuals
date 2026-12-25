package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Screen overlays with bounded HUD draw work and real-time animation. */
public final class ScreenFx2Modules {
    private ScreenFx2Modules() {}

    /** A single gentle, continuous pulse around the screen when the local player is hurt. */
    public static final class HurtFlashModule extends Module {
        private final ColorSetting color = register(new ColorSetting("Color", "Flash color", 255, 30, 30, 255));
        private final NumberSetting strength = register(new NumberSetting("Strength", "How strong the flash is", 0.1f, 1.0f, 0.05f, 0.5f, ""));
        private final ScreenFxPolish.Pulse pulse = new ScreenFxPolish.Pulse(0.045f, 0.025f, 0.46f);
        private LocalPlayer owner;
        private Object world;
        private int lastHurt;

        public HurtFlashModule() {
            super("Hurt Flash", "Red screen edges when hurt", Category.VISUALS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.level == null) { reset(); return; }
            if (p != owner || mc.level != world) {
                reset();
                owner = p; world = mc.level; lastHurt = p.hurtTime;
                return;
            }
            if (p.hurtTime > lastHurt) pulse.fire(System.nanoTime(), 1);
            lastHurt = p.hurtTime;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.player != owner || mc.level != world || mc.options.hideGui) return;
            float alpha = pulse.value(System.nanoTime()) * strength.get();
            int w = g.guiWidth(), h = g.guiHeight();
            ScreenFxPolish.edges(g, w, h, Math.round(Math.min(w, h) * 0.22f), color.argb(), alpha);
        }

        @Override
        protected void onDisable() { reset(); }

        private void reset() {
            owner = null; world = null; lastHurt = 0;
            pulse.clear();
        }
    }

    /** One slow, distance-weighted pulse: no random flashes, no strobe. */
    public static final class LightningFlashModule extends Module {
        private final NumberSetting strength = register(new NumberSetting("Strength", "How bright the flash is", 0.1f, 1.0f, 0.05f, 0.45f, ""));
        private final BooleanSetting centerGlow = register(new BooleanSetting("Center Glow", "Opt in to a subtle whole-screen glow", false));
        private final ScreenFxPolish.Pulse pulse = new ScreenFxPolish.Pulse(0.09f, 0.045f, 0.60f);
        private Set<Integer> seen = new HashSet<>(), current = new HashSet<>();
        private LocalPlayer owner;
        private Object world;
        private boolean fired;
        private long lastPulse;

        public LightningFlashModule() {
            super("Lightning Flash", "Screen flash from lightning", Category.VISUALS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) { reset(); return; }
            if (owner != mc.player || world != mc.level) {
                reset(); owner = mc.player; world = mc.level;
            }
            current.clear();
            float incoming = 0;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof LightningBolt)) continue;
                int id = e.getId();
                current.add(id);
                if (!seen.contains(id)) {
                    double distance2 = e.distanceToSqr(mc.player);
                    if (distance2 < 160 * 160) {
                        float power = ScreenFxPolish.smooth(1 - (float)Math.sqrt(distance2) / 160f);
                        incoming = Math.max(incoming, power);
                    }
                }
            }
            Set<Integer> swap = seen; seen = current; current = swap;
            long now = System.nanoTime();
            // Nearby simultaneous bolts collapse into one pulse; frequent bolts never retrigger it rapidly.
            if (incoming > 0.015f && (!fired || now - lastPulse >= 650_000_000L)) {
                pulse.fire(now, incoming);
                lastPulse = now;
                fired = true;
            }
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.player != owner || mc.level != world || mc.options.hideGui) return;
            float alpha = pulse.value(System.nanoTime()) * strength.get();
            if (alpha < 0.004f) return;
            int w = g.guiWidth(), h = g.guiHeight();
            if (centerGlow.get()) {
                g.fill(0, 0, w, h, UiTheme.withAlpha(0xFFDCEAFF, alpha * 0.14f));
            }
            ScreenFxPolish.edges(g, w, h, Math.round(Math.min(w, h) * 0.26f),
                    0xFFC7DFFF, alpha * 0.64f);
        }

        @Override
        protected void onDisable() { reset(); }

        private void reset() {
            seen.clear(); current.clear(); pulse.clear();
            fired = false; owner = null; world = null;
        }
    }

    /** Reusable film texture, deliberately updated at film-like cadence rather than the monitor FPS. */
    public static final class FilmGrainModule extends Module {
        private final NumberSetting amount = register(new NumberSetting("Amount", "How much grain", 0.1f, 1.0f, 0.05f, 0.4f, ""));
        private final BooleanSetting staticGrain = register(new BooleanSetting("Static Grain", "Reduced motion: keep the grain still", false));

        public FilmGrainModule() {
            super("Film Grain", "Film grain over the screen", Category.VISUALS, false);
        }

        private static final int TILE = 128;
        private static final Identifier GRAIN = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/film_grain");
        private static DynamicTexture texture;

        private static boolean ensureTexture() {
            if (texture != null) return true;
            Random r = new Random(1337);
            texture = ScreenFxPolish.mask(GRAIN, TILE, TILE, (x, y) -> {
                if (r.nextFloat() > 0.38f) return 0;
                int a = 18 + r.nextInt(74);
                return (a << 24) | (r.nextBoolean() ? 0x000000 : 0xFFFFFF);
            });
            return texture != null;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || !ensureTexture()) return;
            int w = g.guiWidth(), h = g.guiHeight();
            if (w <= 0 || h <= 0) return;
            int tier = ScreenFxPolish.tier();
            long period = tier == 0 ? 83_333_334L : tier == 1 ? 55_555_556L : 41_666_667L;
            long sample = staticGrain.get() ? 0 : Math.floorDiv(System.nanoTime(), period);
            long noise = ScreenFxPolish.mix(sample);
            int maxTiles = tier == 0 ? 48 : tier == 1 ? 96 : 128;
            int step = TILE;
            // Even on an unusually large GUI surface, never submit hundreds of noise tiles.
            while (((long)(w + step - 1) / step + 1) * ((long)(h + step - 1) / step + 1) > maxTiles) {
                step *= 2;
            }
            int ox = -(int)(noise & (TILE - 1)) * step / TILE;
            int oy = -(int)((noise >>> 16) & (TILE - 1)) * step / TILE;
            int tint = UiTheme.withAlpha(0xFFFFFFFF, this.amount.get() * 0.9f);
            for (int y = oy; y < h; y += step) {
                for (int x = ox; x < w; x += step) {
                    g.blit(RenderPipelines.GUI_TEXTURED, GRAIN, x, y, 0f, 0f,
                            step, step, TILE, TILE, TILE, TILE, tint);
                }
            }
        }
    }

    /** CRT lines are a static tiled mask and two side gradients, not hundreds of fills. */
    public static final class ScanlinesModule extends Module {
        private final NumberSetting strength = register(new NumberSetting("Strength", "How dark the lines are", 0.05f, 0.6f, 0.05f, 0.2f, ""));
        private static final Identifier LINES = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/scanlines");
        private static final int WIDTH = 2, HEIGHT = 128;
        private static DynamicTexture texture;

        public ScanlinesModule() {
            super("Scanlines", "Retro CRT lines", Category.VISUALS, false);
        }

        private static boolean ensureTexture() {
            if (texture != null) return true;
            texture = ScreenFxPolish.mask(LINES, WIDTH, HEIGHT, (x, y) -> (y & 1) == 0 ? 0xFF000000 : 0);
            return texture != null;
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || !ensureTexture()) return;
            int w = g.guiWidth(), h = g.guiHeight();
            if (w <= 0 || h <= 0) return;
            int tint = UiTheme.withAlpha(0xFFFFFFFF, this.strength.get());
            for (int y = 0; y < h; y += HEIGHT) {
                int part = Math.min(HEIGHT, h - y);
                g.blit(RenderPipelines.GUI_TEXTURED, LINES, 0, y, 0f, 0f,
                        w, part, WIDTH, part, WIDTH, HEIGHT, tint);
            }
            ScreenFxPolish.sides(g, w, h, Math.min(w, h) / 6, 0xFF000000, this.strength.get() * 0.66f);
        }
    }
}
