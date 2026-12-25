package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.platform.NativeImage;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.FolderSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Плащ ChromaVisuals: мягкая ткань из сетки (а не жёсткая коробка, как у обычного плаща),
 * которая плавно развевается при ходьбе и слегка колышется на месте. Виден только вам:
 * у мода нет своего сервера, поэтому другим игрокам его не передать.
 * Рисует его {@link net.developer.chromavisuals.client.render.ChromaCapeLayer}.
 */
public class ChromaCapeModule extends Module {

    public static ChromaCapeModule INSTANCE;

    static final int TEX_W = 80;
    static final int TEX_H = 128;
    public static final Identifier CLOTH = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/cape_cloth");
    public static final Identifier LOGO = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/cape_logo");
    public static final Identifier IMAGE = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/cape_image");

    private final ModeSetting style = register(new ModeSetting("Style",
            "Chroma: colors flow over the cape. Theme Color: the menu accent. Custom Color: your own color. "
                    + "Image: a PNG from the cape folder (a normal 64x32 cape file or any picture)",
            new String[]{"Chroma", "Theme Color", "Custom Color", "Image"}, 0));
    private final ColorSetting color = register(new ColorSetting("Cape Color",
            "Color for the Custom Color style", 124, 92, 255, 255));
    private final NumberSetting chromaSpeed = register(new NumberSetting("Chroma Speed",
            "How fast the colors flow in the Chroma style", 0.2f, 3f, 0.1f, 1f, "x"));
    private final BooleanSetting logo = register(new BooleanSetting("Show Logo",
            "ChromaVisuals logo on the back of the cape", true));
    private final BooleanSetting glow = register(new BooleanSetting("Glowing Logo",
            "The logo shines in the dark", true));
    private final NumberSetting wind = register(new NumberSetting("Flutter",
            "How much the cape waves in the wind", 0f, 200f, 5f, 100f, "%"));
    private final ModeSetting detail = register(new ModeSetting("Detail",
            "How finely the cloth is split. More detail is a smoother cape", new String[]{"Normal", "High", "Ultra"}, 1));
    private final FolderSetting folder = register(new FolderSetting("Cape Folder",
            "Folder for the Image style. Put a PNG there, the first one by name is used",
            () -> FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("capes")));

    private boolean texturesReady;
    private String loadedImage = "";
    private boolean imageReady;
    private int checkTicks;

    private long lastNanos;

    public ChromaCapeModule() {
        super("Chroma Cape", "ChromaVisuals cape: soft detailed cloth that waves smoothly, only you see it",
                Category.VISUALS, true);
        INSTANCE = this;
    }

    /** До какого времени плащ показывается в превью меню, даже если функция выключена. */
    private static volatile long previewUntil;

    public static boolean active() {
        return INSTANCE != null && (INSTANCE.isEnabled() || System.currentTimeMillis() < previewUntil);
    }

    /** Превью в меню рисует модель с плащом (вызывается каждый кадр, пока превью видно). */
    public static void markPreview() {
        previewUntil = System.currentTimeMillis() + 250;
    }

    public int styleIndex() {
        return this.style.index() == 3 && !this.imageReady ? 0 : this.style.index();
    }

    public boolean showLogo() {
        return this.logo.get();
    }

    public boolean glowingLogo() {
        return this.glow.get();
    }

    public float flutter() {
        return this.wind.get() / 100f;
    }

    /** Сколько полос по длине и по ширине. */
    public int rows() {
        return switch (this.detail.index()) {
            case 0 -> 12;
            case 2 -> 32;
            default -> 20;
        };
    }

    public int cols() {
        return switch (this.detail.index()) {
            case 0 -> 6;
            case 2 -> 14;
            default -> 10;
        };
    }

    // ------------------------------------------------------------------ физика ткани

    /** Углы и скорости полос: назад (th) и вбок (ph). */
    private float[] th = new float[0];
    private float[] om = new float[0];
    private float[] ph = new float[0];
    private float[] pw = new float[0];
    private double lastX, lastY, lastZ;
    private float lastYaw;
    private double velX, velY, velZ;
    private float turn;
    private float simTime;
    private boolean simReady;
    private Object simOwner, simWorld;
    private float[][] chain = new float[0][];

    /**
     * Шаг симуляции раз в кадр. Плащ - цепочка полос на пружинах: верхняя держится за спину,
     * каждая следующая тянется за предыдущей с запаздыванием, поэтому движение бежит по ткани
     * волной. Встречный поток при беге и падении поднимает ткань, прыжок прижимает, повороты
     * и шаги вбок отводят её в сторону, а порывы ветра заставляют низ трепетать.
     * Возвращает {y, z, x, угол} для каждой из rows+1 точек.
     */
    public float[][] simulate(int rows) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = this.lastNanos == 0 ? 0.016f : Math.max(0f, Math.min(0.1f, (now - this.lastNanos) / 1.0e9f));
        this.lastNanos = now;
        if (this.th.length != rows + 1) {
            this.th = new float[rows + 1];
            this.om = new float[rows + 1];
            this.ph = new float[rows + 1];
            this.pw = new float[rows + 1];
            this.chain = new float[rows + 1][4];
            resetMotion();
            this.simReady = false;
        }
        if (mc.player != null) {
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            net.minecraft.world.phys.Vec3 pos = mc.player.getPosition(partial);
            float yaw = net.minecraft.util.Mth.rotLerp(partial, mc.player.yBodyRotO, mc.player.yBodyRot);
            if (!this.simReady || simOwner != mc.player || simWorld != mc.level
                    || pos.distanceToSqr(this.lastX, this.lastY, this.lastZ) > 64) {
                resetMotion();
                simOwner = mc.player; simWorld = mc.level;
                this.lastX = pos.x;
                this.lastY = pos.y;
                this.lastZ = pos.z;
                this.lastYaw = yaw;
                this.simReady = true;
            }
            if (dt > 0.0005f) {
                // скорость сглаживаем: позиция между тиками дёргается
                float k = 1f - (float) Math.exp(-dt * 12f);
                this.velX += ((pos.x - this.lastX) / dt - this.velX) * k;
                this.velY += ((pos.y - this.lastY) / dt - this.velY) * k;
                this.velZ += ((pos.z - this.lastZ) / dt - this.velZ) * k;
                this.turn += (net.minecraft.util.Mth.wrapDegrees(yaw - this.lastYaw) / dt - this.turn) * k;
            }
            this.lastX = pos.x;
            this.lastY = pos.y;
            this.lastZ = pos.z;
            this.lastYaw = yaw;

            double rad = Math.toRadians(yaw);
            double fx = -Math.sin(rad);
            double fz = Math.cos(rad);
            float forward = (float) (this.velX * fx + this.velZ * fz);
            float sideways = (float) (this.velX * fz - this.velZ * fx);
            float speed = (float) Math.sqrt(this.velX * this.velX + this.velZ * this.velZ);
            float vy = (float) this.velY;

            // подъём ткани потоком воздуха (блоки в секунду -> радианы)
            float lift = Math.max(0f, forward) * 0.12f + Math.max(0f, -vy) * 0.08f - Math.max(0f, vy) * 0.05f;
            lift = Math.max(-0.1f, Math.min(1.35f, lift));
            float side = Math.max(-0.6f, Math.min(0.6f, -sideways * 0.09f - this.turn * 0.0022f));
            float gustAmp = this.flutter() * (0.05f + Math.min(1f, speed / 6f) * 0.32f + Math.max(0f, Math.min(1f, -vy / 10f)) * 0.2f);

            int steps = Math.max(1, Math.min(24, Math.round(dt * 240f)));
            float h = dt / steps;
            for (int s = 0; s < steps; s++) {
                this.simTime += h;
                for (int i = 0; i <= rows; i++) {
                    float t = i / (float) rows;
                    float parent = i == 0 ? 0.1f : this.th[i - 1];
                    float target = 0.1f + lift * (0.55f + 0.7f * t);
                    float gust = (float) (Math.sin(this.simTime * 7.3f - t * 5.2f) * 0.6f
                            + Math.sin(this.simTime * 12.9f - t * 8.1f + 1.7f) * 0.4f) * gustAmp * t;
                    float stiff = 55f * (1f - 0.65f * t);
                    float acc = stiff * (target - this.th[i]) + 70f * (parent - this.th[i]) - 6.5f * this.om[i] + gust * 60f;
                    this.om[i] += acc * h;
                    this.th[i] += this.om[i] * h;
                    // ткань не залезает в спину и не перекидывается через голову
                    if (this.th[i] < 0.02f) {
                        this.th[i] = 0.02f;
                        this.om[i] = Math.max(0f, this.om[i]);
                    } else if (this.th[i] > 1.5f) {
                        this.th[i] = 1.5f;
                        this.om[i] = Math.min(0f, this.om[i]);
                    }
                    float pParent = i == 0 ? 0f : this.ph[i - 1];
                    float sideGust = (float) Math.sin(this.simTime * 5.1f - t * 4.0f + 0.6f) * gustAmp * 0.5f * t;
                    float pAcc = 40f * (side * t - this.ph[i]) + 60f * (pParent - this.ph[i]) - 6f * this.pw[i] + sideGust * 50f;
                    this.pw[i] += pAcc * h;
                    float next = this.ph[i] + this.pw[i] * h;
                    this.ph[i] = Math.max(-0.7f, Math.min(0.7f, next));
                    if (next > 0.7f) this.pw[i] = Math.min(0f, this.pw[i]);
                    else if (next < -0.7f) this.pw[i] = Math.max(0f, this.pw[i]);
                }
            }
        }
        float[][] out = this.chain;
        float y = 0f, z = 0f, x = 0f;
        float step = 1f / rows;
        for (int i = 0; i <= rows; i++) {
            out[i][0] = y;
            out[i][1] = z;
            out[i][2] = x;
            out[i][3] = this.th[i];
            float c = (float) Math.cos(this.ph[i]);
            y += (float) Math.cos(this.th[i]) * c * step;
            z += (float) Math.sin(this.th[i]) * c * step;
            x += (float) Math.sin(this.ph[i]) * step;
        }
        return out;
    }

    private void resetMotion() {
        java.util.Arrays.fill(th, 0.1f);
        java.util.Arrays.fill(om, 0f);
        java.util.Arrays.fill(ph, 0f);
        java.util.Arrays.fill(pw, 0f);
        velX = velY = velZ = 0;
        turn = 0;
    }

    @Override
    protected void onDisable() {
        simOwner = simWorld = null;
        simReady = false;
        lastNanos = 0;
        resetMotion();
    }

    /** Насколько плащ сейчас развевается (0..1), для ряби по ткани. */
    public float motion() {
        float speed = (float) Math.sqrt(this.velX * this.velX + this.velZ * this.velZ);
        return Math.min(1f, speed / 6f + Math.max(0f, (float) -this.velY) / 12f);
    }

    public float simTime() {
        return this.simTime;
    }

    /** Цвет ткани в точке (t - вдоль плаща сверху вниз, u - поперёк, 0..1). */
    public int clothColor(int styleIndex, float t, float u, float time) {
        return switch (styleIndex) {
            case 1 -> shade(UiTheme.lerpColor(UiTheme.accent(), UiTheme.accentLight(), u * 0.5f), t);
            case 2 -> shade(this.color.argb(), t);
            case 3 -> 0xFFFFFFFF;
            default -> {
                float hue = time * 0.008f * this.chromaSpeed.get() + t * 0.35f + u * 0.18f;
                hue -= (float) Math.floor(hue);
                yield shade(0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.72f, 1f), t * 0.6f);
            }
        };
    }

    private static int shade(int argb, float t) {
        float k = 1f - 0.28f * t;
        int r = Math.round(((argb >> 16) & 0xFF) * k);
        int g = Math.round(((argb >> 8) & 0xFF) * k);
        int b = Math.round((argb & 0xFF) * k);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    @Override
    public void onTick() {
        if (++this.checkTicks >= 40) {
            // раз в 2 секунды смотрим, не положили ли в папку новую картинку
            this.checkTicks = 0;
            if (this.style.index() == 3) {
                loadImage();
            }
        }
    }

    /** Готовит текстуры при первом рисовании (нужен поток рендера). */
    public void ensureTextures() {
        if (this.texturesReady) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        DynamicTexture cloth = new DynamicTexture(() -> "chromavisuals cape cloth", TEX_W, TEX_H, false);
        NativeImage img = cloth.getPixels();
        if (img != null) {
            paintCloth(img);
            cloth.upload();
        }
        mc.getTextureManager().register(CLOTH, cloth);

        DynamicTexture logoTex = new DynamicTexture(() -> "chromavisuals cape logo", TEX_W, TEX_H, false);
        NativeImage li = logoTex.getPixels();
        if (li != null) {
            paintLogo(li);
            logoTex.upload();
        }
        mc.getTextureManager().register(LOGO, logoTex);
        this.texturesReady = true;
        loadImage();
    }

    /** Светлая ткань с плетением и окантовкой: цвет даёт раскраска вершин. */
    private static void paintCloth(NativeImage img) {
        java.util.Random rnd = new java.util.Random(7331);
        for (int y = 0; y < TEX_H; y++) {
            for (int x = 0; x < TEX_W; x++) {
                float v = 0.84f;
                v += (x % 2 == 0 ? 0.025f : -0.015f) + (y % 3 == 0 ? 0.015f : 0f);
                v += (rnd.nextFloat() - 0.5f) * 0.05f;
                int edge = Math.min(Math.min(x, TEX_W - 1 - x), TEX_H - 1 - y);
                if (edge < 4) {
                    v = 1.0f - (edge == 3 ? 0.35f : 0f);
                } else if (y < 3) {
                    v = 0.7f;
                }
                int c = Math.max(0, Math.min(255, Math.round(v * 255)));
                img.setPixel(x, y, 0xFF000000 | c << 16 | c << 8 | c);
            }
        }
    }

    /** Логотип посередине спины, остальное прозрачное. */
    private static void paintLogo(NativeImage img) {
        for (int y = 0; y < TEX_H; y++) {
            for (int x = 0; x < TEX_W; x++) {
                img.setPixel(x, y, 0);
            }
        }
        try (InputStream in = ChromaCapeModule.class.getResourceAsStream("/assets/chromavisuals/textures/cape/logo.png")) {
            if (in == null) {
                return;
            }
            try (NativeImage src = NativeImage.read(in)) {
                int size = 60;
                int ox = (TEX_W - size) / 2;
                int oy = 22;
                for (int y = 0; y < size; y++) {
                    for (int x = 0; x < size; x++) {
                        int sx = x * src.getWidth() / size;
                        int sy = y * src.getHeight() / size;
                        img.setPixel(ox + x, oy + y, src.getPixel(sx, sy));
                    }
                }
            }
        } catch (Exception ignored) {
            // нет логотипа - плащ просто без него
        }
    }

    /** Картинка для стиля Image: первый PNG в папке плащей. */
    private void loadImage() {
        Path dir = this.folder.folder();
        Path file = null;
        try (Stream<Path> files = Files.list(dir)) {
            file = files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png"))
                    .sorted().findFirst().orElse(null);
        } catch (Exception ignored) {
            // папки нет или нет доступа
        }
        String key = "";
        if (file != null) {
            try {
                key = file + ":" + Files.getLastModifiedTime(file).toMillis();
            } catch (Exception ignored) {
                key = file.toString();
            }
        }
        if (key.equals(this.loadedImage) || !this.texturesReady) {
            return;
        }
        this.loadedImage = key;
        this.imageReady = false;
        if (file == null) {
            return;
        }
        Path chosen = file;
        String request = key;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (!request.equals(loadedImage) || !net.developer.chromavisuals.util.SafeImage.ok(chosen)) return;
            try (InputStream in = Files.newInputStream(chosen); NativeImage src = NativeImage.read(in)) {
                int w = src.getWidth();
                int h = src.getHeight();
                // обычный файл плаща (64x32 и кратные): берём его заднюю сторону
                int cx = 0, cy = 0, cw = w, ch = h;
                if (w == h * 2 && w >= 64 && w % 64 == 0) {
                    int k = w / 64;
                    cx = k;
                    cy = k;
                    cw = 10 * k;
                    ch = 16 * k;
                }
                DynamicTexture tex = new DynamicTexture(() -> "chromavisuals cape image", TEX_W, TEX_H, false);
                NativeImage out = tex.getPixels();
                if (out == null) {
                    tex.close();
                    return;
                }
                for (int y = 0; y < TEX_H; y++) {
                    for (int x = 0; x < TEX_W; x++) {
                        out.setPixel(x, y, src.getPixel(cx + x * cw / TEX_W, cy + y * ch / TEX_H));
                    }
                }
                if (!request.equals(loadedImage)) {
                    tex.close();
                    return;
                }
                tex.upload();
                mc.getTextureManager().register(IMAGE, tex);
                this.imageReady = true;
            } catch (Exception e) {
                if (request.equals(loadedImage)) this.imageReady = false;
            }
        });
    }
}
