package net.developer.chromavisuals.util;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;

/**
 * Проверка картинки до загрузки: огромный файл (например, 30000x30000 в папке плащей или
 * присланная обложка) разворачивается в гигабайты памяти и роняет игру. Размер смотрим
 * по заголовку, не раскрывая саму картинку.
 */
public final class SafeImage {

    /** Не больше 16 МБ на диске. */
    public static final long MAX_BYTES = 16L * 1024 * 1024;
    /** Не больше 4096 x 4096 точек. */
    public static final long MAX_PIXELS = 4096L * 4096L;

    private SafeImage() {
    }

    /** true, если картинку можно спокойно загрузить. */
    public static boolean ok(Path file) {
        try {
            if (file == null || !Files.isRegularFile(file) || Files.size(file) > MAX_BYTES) {
                return false;
            }
            try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
                if (in == null) {
                    return false;
                }
                Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
                if (!readers.hasNext()) {
                    return false;
                }
                ImageReader reader = readers.next();
                try {
                    reader.setInput(in, true, true);
                    long w = reader.getWidth(0);
                    long h = reader.getHeight(0);
                    return w > 0 && h > 0 && w * h <= MAX_PIXELS;
                } finally {
                    reader.dispose();
                }
            }
        } catch (Exception e) {
            return false;
        }
    }
}
