package net.developer.chromavisuals.media;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.CompletableFuture;

/**
 * Обложка текущего трека как текстура игры. Файл (JPEG/PNG) пишет {@link MediaSession};
 * здесь он читается в фоне, уменьшается до 128×128 и загружается в текстуру.
 * Также считается средний "сочный" цвет обложки - для подкрашивания виджета.
 */
public final class CoverArt {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("chromavisuals", "dynamic/cover");
    private static final int SIZE = 128;

    private static String loadedFile;
    private static String pendingFile;
    private record Decoded(String file,long generation,int[] pixels,int color) {}
    private static volatile Decoded pending;
    private static volatile long generation;
    private static String failedFile;
    private static long retryAt;
    private static final int FALLBACK=0xFF7700EE;
    private static boolean ready;
    private static int color = 0xFF7700EE;
    private static DynamicTexture texture;

    private CoverArt() {
    }

    /** Текстура обложки для файла или null (ещё грузится / нет обложки). Вызывать из потока рендера. */
    public static synchronized Identifier get(String file) {
        if(file==null){
            // A missing cover is not the previous track's album color.
            if(pendingFile!=null||loadedFile!=null||ready){generation++;pendingFile=loadedFile=null;pending=null;ready=false;color=FALLBACK;}
            return null;
        }
        if(!file.equals(loadedFile)&&!file.equals(pendingFile)&&
                (!file.equals(failedFile)||System.nanoTime()-retryAt>=0)){
            pendingFile=file;loadedFile=null;pending=null;ready=false;color=FALLBACK;
            long id=++generation;
            CompletableFuture.runAsync(()->decode(file,id));
        }
        Decoded d=pending;
        if(d!=null){
            pending=null;
            if(d.generation==generation&&file.equals(pendingFile)&&file.equals(d.file)){
                pendingFile=null;
                if(d.pixels!=null&&upload(d.pixels)){
                    color=d.color;loadedFile=file;ready=true;failedFile=null;
                }else{
                    failedFile=file;retryAt=System.nanoTime()+5_000_000_000L;ready=false;color=FALLBACK;
                }
            }
        }
        return ready&&file.equals(loadedFile)?ID:null;
    }

    /** Called on the client/render thread during shutdown. */
    public static synchronized void shutdown(){
        generation++;pending=null;pendingFile=loadedFile=failedFile=null;ready=false;color=FALLBACK;
        if(texture!=null){Minecraft.getInstance().getTextureManager().release(ID);texture=null;}
    }

    /** Средний яркий цвет текущей обложки (ARGB). */
    public static int color() {
        return color;
    }

    private static void decode(String file,long id) {
        try {
            BufferedImage src = net.developer.chromavisuals.util.SafeImage.ok(new File(file).toPath())
                    ? ImageIO.read(new File(file)) : null;
            if(src==null){publish(new Decoded(file,id,null,FALLBACK));return;}
            // квадратная середина картинки (у YouTube обложки бывают 16:9 с полями)
            int side = Math.min(src.getWidth(), src.getHeight());
            int ox = (src.getWidth() - side) / 2;
            int oy = (src.getHeight() - side) / 2;

            int[] px = new int[SIZE * SIZE];
            long r = 0, g = 0, b = 0, weight = 0;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    int argb = src.getRGB(ox + x * side / SIZE, oy + y * side / SIZE) | 0xFF000000;
                    px[y * SIZE + x] = argb;
                    int cr = (argb >> 16) & 0xFF, cg = (argb >> 8) & 0xFF, cb = argb & 0xFF;
                    int max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb));
                    int w = 1 + (max - min); // насыщенные пиксели весят больше
                    r += (long) cr * w;
                    g += (long) cg * w;
                    b += (long) cb * w;
                    weight += w;
                }
            }
            int avg = 0xFF000000 | ((int) (r / weight) << 16) | ((int) (g / weight) << 8) | (int) (b / weight);
            publish(new Decoded(file,id,px,avg));
        } catch (Exception | LinkageError ignored) {
            publish(new Decoded(file,id,null,FALLBACK));
        }
    }

    private static synchronized void publish(Decoded decoded){
        if(decoded.generation==generation)pending=decoded;
    }

    private static boolean upload(int[] px) {
        Minecraft mc = Minecraft.getInstance();
        if (texture == null) {
            texture = new DynamicTexture(() -> "chromavisuals cover", SIZE, SIZE, false);
            mc.getTextureManager().register(ID, texture);
        }
        NativeImage img = texture.getPixels();
        if(img==null){mc.getTextureManager().release(ID);texture=null;return false;}
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                img.setPixel(x, y, px[y * SIZE + x]);
            }
        }
        texture.upload();
        return true;
    }
}
