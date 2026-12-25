package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.util.SafeImage;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Iterator;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * One bounded, local-only image job at a time. No Minecraft, native image or GPU access.
 * A newer selection invalidates the result even if an old ImageReader cannot be interrupted.
 */
final class InventoryPhotoLoader implements AutoCloseable {
    private static final int DECODE_SIDE = 1024;
    private static final int OUTPUT_SIDE = 512;
    private static final long POLL_OK = 2_000_000_000L;
    private static final long POLL_ERROR = 5_000_000_000L;

    enum State { READY, UNCHANGED, ERROR }
    record Stamp(Path path, long size, FileTime modified, Object fileKey) {}
    record Result(long generation, State state, Stamp stamp, int width, int height, int[] pixels,
                  String error, boolean permanent) {}

    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ChromaVisuals-InventoryPhoto");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    private String selected = "";
    private volatile long generation;
    private volatile boolean closed;
    private Stamp checked;
    private boolean busy;
    private boolean parked;
    private boolean lastError;
    private long nextCheck;
    private Result pending;

    synchronized boolean select(String name) {
        if (Objects.equals(this.selected, name)) return false;
        this.selected = name;
        this.generation++;
        this.pending = null;
        this.checked = null;
        this.parked = false;
        this.lastError = false;
        this.nextCheck = 0;
        return true;
    }

    long generation() { return this.generation; }

    /** Prepare the user's folder without touching the filesystem from the client/render thread. */
    synchronized void prepare(Path root) {
        if (this.closed || this.busy) return;
        this.busy = true;
        this.worker.execute(() -> {
            try {
                Files.createDirectories(root);
            } catch (IOException | RuntimeException ignored) {
            } finally {
                synchronized (this) { this.busy = false; }
            }
        });
    }

    synchronized void request(Path root) {
        if (this.closed || this.selected.isEmpty() || this.busy || this.pending != null || this.parked
                || this.nextCheck != 0 && System.nanoTime() - this.nextCheck < 0) return;
        this.busy = true;
        String name = this.selected;
        long gen = this.generation;
        Stamp previous = this.checked;
        this.worker.execute(() -> {
            Result result = null;
            try {
                result = this.read(root, name, previous, gen);
            } finally {
                synchronized (this) {
                    if (!this.closed && this.generation == gen && result != null) this.pending = result;
                    this.busy = false;
                }
            }
        });
    }

    synchronized Result take() {
        Result out = this.pending;
        this.pending = null;
        if (out == null) return null;
        this.checked = out.stamp();
        if (out.state() != State.UNCHANGED) this.lastError = out.state() == State.ERROR;
        this.parked = out.permanent();
        this.nextCheck = System.nanoTime() + (this.lastError ? POLL_ERROR : POLL_OK);
        return out;
    }

    private boolean obsolete(long gen) {
        return this.closed || this.generation != gen || Thread.currentThread().isInterrupted();
    }

    private Result read(Path requestedRoot, String name, Stamp previous, long gen) {
        Stamp stamp = null;
        if (obsolete(gen)) return null;
        try {
            Path root = requestedRoot.toAbsolutePath().normalize();
            Path candidate;
            try {
                candidate = root.resolve(name).normalize();
            } catch (RuntimeException invalid) {
                return failure(gen, null, "Invalid image file name", true);
            }
            if (!candidate.startsWith(root)) return failure(gen, null, "Image must be inside backgrounds", true);
            Files.createDirectories(root);
            Path realRoot = root.toRealPath();
            Path realFile = candidate.toRealPath();
            // Resolve symlinks before decoding: the file must remain inside the user's background folder.
            if (!realFile.startsWith(realRoot)) return failure(gen, null, "Image must be inside backgrounds", false);
            BasicFileAttributes attributes = Files.readAttributes(realFile, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            stamp = new Stamp(realFile, attributes.size(), attributes.lastModifiedTime(), attributes.fileKey());
            if (!attributes.isRegularFile()) return failure(gen, stamp, "Not a regular image file", false);
            if (stamp.equals(previous)) return new Result(gen, State.UNCHANGED, stamp, 0, 0, null, null, false);
            if (attributes.size() <= 0 || attributes.size() > SafeImage.MAX_BYTES)
                return failure(gen, stamp, "Image exceeds 16 MB or is empty", false);

            if (obsolete(gen)) return null;
            try (FileImageInputStream in = new FileImageInputStream(realFile.toFile())) {
                Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
                if (!readers.hasNext()) return failure(gen, stamp, "Not a PNG or JPEG image", false);
                ImageReader reader = readers.next();
                try {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    if (!format.equals("png") && !format.equals("jpeg") && !format.equals("jpg"))
                        return failure(gen, stamp, "Only PNG and JPEG images are supported", false);
                    reader.setInput(in, true, true);
                    int sw = reader.getWidth(0), sh = reader.getHeight(0);
                    if (sw <= 0 || sh <= 0 || (long)sw * sh > SafeImage.MAX_PIXELS || Math.max(sw, sh) > 16384)
                        return failure(gen, stamp, "Image dimensions are too large", false);
                    if (obsolete(gen)) return null;
                    int step = Math.max(1, (Math.max(sw, sh) + DECODE_SIDE - 1) / DECODE_SIDE);
                    ImageReadParam param = reader.getDefaultReadParam();
                    param.setSourceSubsampling(step, step, 0, 0);
                    // Decode a bounded raster directly instead of allocating the full 4096² image.
                    BufferedImage source = reader.read(0, param);
                    if (source == null) return failure(gen, stamp, "Could not decode image", false);
                    try {
                        int dw = source.getWidth(), dh = source.getHeight();
                        if (dw <= 0 || dh <= 0 || dw > DECODE_SIDE || dh > DECODE_SIDE)
                            return failure(gen, stamp, "Image decoder exceeded preview limits", false);
                        if (obsolete(gen)) return null;
                        double k = Math.min(1d, OUTPUT_SIDE / (double)Math.max(sw, sh));
                        int w = Math.max(1, (int)Math.round(sw * k));
                        int h = Math.max(1, (int)Math.round(sh * k));
                        int[] pixels;
                        BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                        try {
                            Graphics2D g = scaled.createGraphics();
                            try {
                                g.setComposite(AlphaComposite.Src);
                                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                                g.drawImage(source, 0, 0, w, h, null);
                            } finally {
                                g.dispose();
                            }
                            pixels = scaled.getRGB(0, 0, w, h, null, 0, w);
                        } finally {
                            scaled.flush();
                        }
                        if (obsolete(gen)) return null;
                        BasicFileAttributes end = Files.readAttributes(realFile, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                        Stamp after = new Stamp(realFile, end.size(), end.lastModifiedTime(), end.fileKey());
                        if (!stamp.equals(after)) return failure(gen, null, "Image changed while loading", false);
                        return new Result(gen, State.READY, stamp, w, h, pixels, null, false);
                    } finally {
                        source.flush();
                    }
                } finally {
                    reader.dispose();
                }
            }
        } catch (java.nio.file.NoSuchFileException e) {
            return failure(gen, null, "Image file not found: " + name, false);
        } catch (IOException | RuntimeException e) {
            return failure(gen, stamp, "Could not read image: " + name, false);
        } catch (OutOfMemoryError e) {
            return failure(gen, stamp, "Not enough memory to decode image", false);
        }
    }

    private static Result failure(long gen, Stamp stamp, String error, boolean permanent) {
        return new Result(gen, State.ERROR, stamp, 0, 0, null, error, permanent);
    }

    @Override
    public synchronized void close() {
        this.closed = true;
        this.generation++;
        this.selected = "";
        this.pending = null;
        this.checked = null;
        this.worker.shutdownNow();
    }
}
