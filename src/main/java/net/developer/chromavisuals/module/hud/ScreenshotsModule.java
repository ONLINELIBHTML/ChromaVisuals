package net.developer.chromavisuals.module.hud;

import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.Translations;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.media.MediaSession;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Скриншоты+: после F2 в углу появляется превью снимка. Пока оно видно:
 * Alt+C - скопировать картинку в буфер обмена, Alt+O - открыть папку, Alt+D - удалить снимок.
 */
public class ScreenshotsModule extends Module {

    private static final Identifier TEX = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/screenshot");
    private static final int TW = 320;
    private static final int TH = 180;

    private final ModeSetting position = register(new ModeSetting("Position", "Screen corner for the preview",
            new String[]{"Bottom Right", "Bottom Left", "Top Right", "Top Left"}, 0));
    private final NumberSetting duration = register(new NumberSetting("Duration", "How long the preview stays", 2, 15, 0.5f, 6f, " s"));
    private final NumberSetting size = register(new NumberSetting("Size", "Preview width", 80, 240, 10, 150, " px"));

    private long dirStamp;
    private long lastSeen;
    private File current;
    private long shownAt;
    private String status = "";
    private volatile int[] pending;
    private DynamicTexture texture;
    private boolean hasImage;
    private boolean wasC, wasO, wasD;
    private long deleteArmed;

    public ScreenshotsModule() {
        super("Screenshots+", "Preview after F2: copy, open, delete",
                Category.MEDIA, false);
    }

    private final net.developer.chromavisuals.api.module.FolderSetting folder = register(
            new net.developer.chromavisuals.api.module.FolderSetting("Save Folder",
                    "Where F2 screenshots end up. The game saves them as usual, then they are moved here",
                    () -> Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots")));

    /** Папка, куда игра сохраняет скриншоты по F2. */
    private File dir() {
        return new File(Minecraft.getInstance().gameDirectory, "screenshots");
    }

    /** Папка, куда скриншоты складываются (своя или стандартная). */
    private File target() {
        return this.folder.folder().toFile();
    }

    /** Переносит новый скриншот в свою папку, если она задана. */
    private File moveToTarget(File shot) {
        File target = this.target();
        try {
            if (target.getCanonicalPath().equals(shot.getParentFile().getCanonicalPath())) {
                return shot;
            }
            java.nio.file.Path dst = target.toPath().resolve(shot.getName());
            Files.move(shot.toPath(), dst, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return dst.toFile();
        } catch (Exception e) {
            return shot;
        }
    }

    @Override
    protected void onEnable() {
        this.lastSeen = System.currentTimeMillis();
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        File dir = this.dir();
        long stamp = dir.lastModified();
        if (stamp != this.dirStamp) {
            this.dirStamp = stamp;
            File newest = null;
            File[] files = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".png"));
            if (files != null) {
                for (File f : files) {
                    if (f.lastModified() > this.lastSeen && (newest == null || f.lastModified() > newest.lastModified())) {
                        newest = f;
                    }
                }
            }
            if (newest != null) {
                this.lastSeen = newest.lastModified();
                File shot = this.moveToTarget(newest);
                this.current = shot;
                this.shownAt = System.currentTimeMillis();
                this.status = "";
                this.hasImage = false;
                CompletableFuture.runAsync(() -> this.decode(shot));
            }
        }

        if (this.current == null || !this.visible()) {
            return;
        }

        boolean alt = ActionKey.altDown(mc) && mc.screen == null;
        boolean c = alt && ActionKey.isDown(mc, GLFW.GLFW_KEY_C);
        boolean o = alt && ActionKey.isDown(mc, GLFW.GLFW_KEY_O);
        boolean d = alt && ActionKey.isDown(mc, GLFW.GLFW_KEY_D);
        if (c && !this.wasC) {
            this.copy(this.current);
        }
        if (o && !this.wasO) {
            Util.getPlatform().openPath(this.target().toPath());
            this.say("Folder opened");
        }
        if (d && !this.wasD) {
            if (System.currentTimeMillis() - this.deleteArmed < 3000) {
                try {
                    Files.deleteIfExists(this.current.toPath());
                    this.say("Screenshot deleted");
                    this.shownAt = System.currentTimeMillis() - (long) (this.duration.get() * 1000) + 1200;
                } catch (Exception e) {
                    this.say("Could not delete");
                }
                this.deleteArmed = 0;
            } else {
                this.deleteArmed = System.currentTimeMillis();
                this.say("Press Alt+D again to delete");
            }
        }
        this.wasC = c;
        this.wasO = o;
        this.wasD = d;
    }

    private void say(String english) {
        this.status = Translations.description(english);
        this.shownAt = Math.max(this.shownAt, System.currentTimeMillis() - 1500);
    }

    private boolean visible() {
        return System.currentTimeMillis() - this.shownAt < this.duration.get() * 1000;
    }

    private void decode(File file) {
        try {
            // файл мог ещё дописываться - немного подождём
            Thread.sleep(150);
            BufferedImage src = ImageIO.read(file);
            if (src == null) {
                return;
            }
            BufferedImage dst = new BufferedImage(TW, TH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, TW, TH, null);
            g.dispose();
            int[] px = new int[TW * TH];
            dst.getRGB(0, 0, TW, TH, px, 0, TW);
            this.pending = px;
        } catch (Exception | LinkageError ignored) {
            // без превью
        }
    }

    private void copy(File file) {
        String path = file.getAbsolutePath();
        CompletableFuture.runAsync(() -> {
            try {
                ProcessBuilder pb;
                if (MediaSession.WINDOWS) {
                    String script = "Add-Type -AssemblyName System.Windows.Forms; Add-Type -AssemblyName System.Drawing; "
                            + "$img = [System.Drawing.Image]::FromFile('" + path.replace("'", "''") + "'); "
                            + "[System.Windows.Forms.Clipboard]::SetImage($img); $img.Dispose()";
                    pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-WindowStyle", "Hidden", "-Command", script);
                } else if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) {
                    pb = new ProcessBuilder("osascript", "-e",
                            "set the clipboard to (read (POSIX file \"" + path.replace("\"", "\\\"") + "\") as «class PNGf»)");
                } else {
                    pb = new ProcessBuilder("sh", "-c", "xclip -selection clipboard -t image/png -i \"$0\" || wl-copy < \"$0\"", path);
                }
                Process p = pb.start();
                boolean ok = p.waitFor() == 0;
                Minecraft.getInstance().execute(() -> this.say(ok ? "Copied to clipboard" : "Could not copy"));
            } catch (Exception e) {
                Minecraft.getInstance().execute(() -> this.say("Could not copy"));
            }
        });
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.current == null || mc.options.hideGui || !ModConfig.hudEnabled) {
            return;
        }

        int[] px = this.pending;
        if (px != null) {
            this.pending = null;
            if (this.texture == null) {
                this.texture = new DynamicTexture(() -> "chromavisuals screenshot", TW, TH, false);
                mc.getTextureManager().register(TEX, this.texture);
            }
            NativeImage img = this.texture.getPixels();
            if (img != null) {
                for (int y = 0; y < TH; y++) {
                    for (int x = 0; x < TW; x++) {
                        img.setPixel(x, y, px[y * TW + x] | 0xFF000000);
                    }
                }
                this.texture.upload();
                this.hasImage = true;
            }
        }

        float a = HudStyle.appear("screenshot_preview", this.visible());
        if (a <= 0.01f) {
            return;
        }

        Font font = mc.font;
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int iw = Math.round(this.size.get());
        int ih = iw * TH / TW;
        int w = iw + 8;
        int h = ih + 8 + 2 * (font.lineHeight + 2) + 2;
        int corner = this.position.index();
        boolean right = corner == 0 || corner == 2;
        boolean bottom = corner <= 1;
        int slide = Math.round((1f - a) * 24);
        int x = right ? screenW - 8 - w : 8;
        int y = bottom ? screenH - 8 - h + slide : 8 - slide;

        HudStyle.panel(g, x, y, w, h, a);
        if (this.hasImage) {
            g.blit(RenderPipelines.GUI_TEXTURED, TEX, x + 4, y + 4, 0f, 0f, iw, ih, TW, TH, TW, TH, UiTheme.withAlpha(0xFFFFFFFF, a));
        } else {
            UiTheme.fill(g, x + 4, y + 4, x + 4 + iw, y + 4 + ih, UiTheme.withAlpha(0xFF202436, a));
        }
        UiTheme.rrectBorder(g, x + 4, y + 4, iw, ih, 2, UiTheme.withAlpha(0x30FFFFFF, a));

        String line1 = this.status.isEmpty() ? Translations.description("Screenshot saved") : this.status;
        ModFont.drawBold(g, font, UiTheme.fit(font, line1, iw), x + 4, y + ih + 7, UiTheme.withAlpha(UiTheme.TEXT, a), false);
        String hint = "Alt+C  ·  Alt+O  ·  Alt+D";
        ModFont.draw(g, font, UiTheme.fit(font, hint, iw), x + 4, y + ih + 9 + font.lineHeight, UiTheme.withAlpha(UiTheme.TEXT_DIM, a), false);
    }
}
