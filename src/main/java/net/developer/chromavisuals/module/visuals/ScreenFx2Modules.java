package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Ещё эффекты поверх экрана. */
public final class ScreenFx2Modules {

    private static final Random RANDOM = new Random();

    private ScreenFx2Modules() {
    }

    /** Короткая красная вспышка по краям, когда вы получаете урон. */
    public static final class HurtFlashModule extends Module {
        private final ColorSetting color = register(new ColorSetting("Color", "Flash color", 255, 30, 30, 255));
        private final NumberSetting strength = register(new NumberSetting("Strength", "How strong the flash is", 0.1f, 1.0f, 0.05f, 0.5f, ""));
        private int lastHurt;
        private float flash;

        public HurtFlashModule() {
            super("Hurt Flash", "The screen edges flash red when you take damage", Category.VISUALS, false);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null || mc.options.hideGui) {
                return;
            }
            if (p.hurtTime > this.lastHurt) {
                this.flash = 1f;
            }
            this.lastHurt = p.hurtTime;
            this.flash = Math.max(0f, this.flash - 0.04f);
            if (this.flash <= 0f) {
                return;
            }
            int w = g.guiWidth();
            int h = g.guiHeight();
            int band = Math.round(Math.min(w, h) * 0.22f);
            float a = this.flash * this.strength.get();
            for (int i = 0; i < band; i += 2) {
                int c = this.color.argbWithAlpha01(a * (1f - i / (float) band));
                g.fill(0, i, w, i + 2, c);
                g.fill(0, h - i - 2, w, h - i, c);
                g.fill(i, 0, i + 2, h, c);
                g.fill(w - i - 2, 0, w - i, h, c);
            }
        }
    }

    /** Белая вспышка экрана, когда рядом бьёт молния. */
    public static final class LightningFlashModule extends Module {
        private final NumberSetting strength = register(new NumberSetting("Strength", "How bright the flash is", 0.1f, 1.0f, 0.05f, 0.45f, ""));
        private final Set<Integer> seen = new HashSet<>();
        private float flash;

        public LightningFlashModule() {
            super("Lightning Flash", "A bright flash on the screen when lightning strikes nearby", Category.VISUALS, false);
        }

        @Override
        public void onTick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                this.seen.clear();
                return;
            }
            Set<Integer> now = new HashSet<>();
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof LightningBolt) {
                    now.add(e.getId());
                    if (!this.seen.contains(e.getId())) {
                        double d = Math.sqrt(e.distanceToSqr(mc.player));
                        this.flash = Math.max(this.flash, (float) Math.max(0.2, 1.0 - d / 160.0));
                    }
                }
            }
            this.seen.clear();
            this.seen.addAll(now);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (this.flash <= 0.01f) {
                return;
            }
            // мерцание, как у настоящей молнии
            float f = this.flash * (RANDOM.nextFloat() < 0.25f ? 0.5f : 1f);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), UiTheme.withAlpha(0xFFF4F7FF, f * this.strength.get()));
            this.flash *= 0.9f;
        }
    }

    /** Зернистость плёнки. */
    public static final class FilmGrainModule extends Module {
        private final NumberSetting amount = register(new NumberSetting("Amount", "How much grain", 0.1f, 1.0f, 0.05f, 0.4f, ""));

        public FilmGrainModule() {
            super("Film Grain", "Subtle film grain over the picture for a cinematic look", Category.VISUALS, false);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (Minecraft.getInstance().player == null) {
                return;
            }
            int w = g.guiWidth();
            int h = g.guiHeight();
            int n = Math.round(w * h / 60f * this.amount.get());
            for (int i = 0; i < n; i++) {
                int x = RANDOM.nextInt(w);
                int y = RANDOM.nextInt(h);
                int c = RANDOM.nextBoolean() ? 0x000000 : 0xFFFFFF;
                g.fill(x, y, x + 1, y + 1, (Math.round(20 + RANDOM.nextInt(30) * this.amount.get()) << 24) | c);
            }
        }
    }

    /** Полосы как на старом мониторе. */
    public static final class ScanlinesModule extends Module {
        private final NumberSetting strength = register(new NumberSetting("Strength", "How dark the lines are", 0.05f, 0.6f, 0.05f, 0.2f, ""));

        public ScanlinesModule() {
            super("Scanlines", "Retro CRT monitor lines over the screen", Category.VISUALS, false);
        }

        @Override
        public void renderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
            if (Minecraft.getInstance().player == null) {
                return;
            }
            int w = g.guiWidth();
            int h = g.guiHeight();
            int c = UiTheme.withAlpha(0xFF000000, this.strength.get());
            for (int y = 0; y < h; y += 2) {
                g.fill(0, y, w, y + 1, c);
            }
            // лёгкое затемнение углов, как у выпуклого экрана
            int band = Math.min(w, h) / 6;
            for (int i = 0; i < band; i += 2) {
                int v = UiTheme.withAlpha(0xFF000000, this.strength.get() * 0.8f * (1f - i / (float) band));
                g.fill(i, 0, i + 2, h, v);
                g.fill(w - i - 2, 0, w - i, h, v);
            }
        }
    }
}
