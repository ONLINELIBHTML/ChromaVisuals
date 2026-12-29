package net.developer.chromavisuals.module.world;

import java.util.Arrays;
import java.util.Random;

/** Runs without native graphics; verify every pixel as well as the work count. */
public class MinimapPixelChecks {
    private static final int N = 128;
    private final MinimapPixels map = new MinimapPixels(N, N);
    private final int[] expected = new int[N * N];
    private final int[] image = new int[N * N];
    private final int[] uploaded = new int[N * N];
    private int writes, uploads;

    private void set(int x, int y, int c) {
        map.set(x, y, c);
        expected[y * N + x] = c;
    }
    private void write(int x, int y, int c) {
        image[y * N + x] = c;
        writes++;
    }
    private void upload() {
        System.arraycopy(image, 0, uploaded, 0, image.length);
        uploads++;
    }
    private void flush(int expectedWrites, int expectedUploads) {
        writes = uploads = 0;
        check(map.pending() == (expectedWrites > 0), "incorrect pending state");
        map.flush(this::write, this::upload);
        check(!map.pending(),"successful upload left pending");
        check(Arrays.equals(image, expected), "native image differs from full upload");
        check(Arrays.equals(uploaded, expected), "GPU image differs from full upload");
        check(writes == expectedWrites && uploads == expectedUploads,
                "wrong work: " + writes + " writes, " + uploads + " uploads");
    }
    private static void check(boolean value, String why) {
        if (!value) throw new AssertionError(why);
    }

    private void run() {
        // Full initial load: including pixels whose cache value equals a blank initialization.
        for (int y = 0; y < N; y++) for (int x = 0; x < N; x++)
            set(x, y, x == 0 ? 0 : 0xFF000000 | x << 8 | y);
        flush(N * N, 1);

        // Twenty complete ticks with the unchanged scan results.
        for (int tick = 0; tick < 20; tick++) {
            for (int row = 0; row < 16; row++) {
                int y = (tick * 16 + row) % N;
                for (int x = 0; x < N; x++) set(x, y, expected[y * N + x]);
            }
            flush(0, 0);
        }

        // One edited column of the currently scanned map.
        set(12, 3, 0xFFFF0000);
        set(12, 3, 0xFFEE1122);
        set(N - 1, N - 1, 0xFF123456);
        flush(2, 1);

        // A GPU failure must retain all pending updates, including a pixel already
        // copied into the native image, until the driver accepts the upload.
        set(5, 7, 0xFF123456);
        set(7, 5, 0xFFAABBCC);
        try {
            map.flush(this::write, () -> { throw new IllegalStateException("test GPU upload failure"); });
            throw new AssertionError("failure not propagated");
        } catch (IllegalStateException ok) {}
        set(7, 5, 0xFFEEDDCC);
        try {
            map.flush((x, y, c) -> {
                if (x == 7 && y == 5) throw new IllegalStateException("test native write failure");
                write(x, y, c);
            }, () -> { throw new AssertionError("must not submit a partially painted image"); });
            throw new AssertionError("native failure not propagated");
        } catch (IllegalStateException ok) {}
        flush(2, 1);

        // A changed backing texture/resource reload cannot omit unchanged map cells.
        Arrays.fill(image, 0);
        Arrays.fill(uploaded, 0);
        map.invalidate();
        flush(N * N, 1);

        // Simulate 128x128 terrain plus periodic re-centering, changes near row boundaries,
        // zoom/world updates, and duplicate rewrites. Compare all pixels after every flush.
        Random r = new Random(419);
        for (int t = 0; t < 150; t++) {
            boolean reset = t % 17 == 0;
            if (reset) map.invalidate();
            int[] prior = expected.clone();
            for (int y = 0; y < (reset ? N : 16); y++) for (int x = 0; x < N; x++) {
                int row = (t * 16 + y) % N;
                int i = row * N + x;
                set(x, row, r.nextInt(5) == 0 ? r.nextInt() | 0xFF000000 : prior[i]);
            }
            int count = 0;
            for (int i=0; i<expected.length; i++) if (expected[i] != prior[i]) count++;
            if (reset) count = N * N;
            flush(count, count == 0 ? 0 : 1);
        }
        System.out.println("MinimapPixelChecks: stable 20 ticks=0 pixel writes/0 uploads, 150 pixel-equivalent scan sequences passed, retry and recreation passed.");
    }

    private static void lifetime() {
        check(!MinimapLifetime.hudHidden(false, true), "visible HUD must keep scanning");
        check(MinimapLifetime.hudHidden(true, true), "F1 alone must suspend");
        check(MinimapLifetime.hudHidden(false, false), "Chroma HUD switch alone must suspend");
        check(MinimapLifetime.hudHidden(true, false), "both hidden must suspend");
        Object p=new Object(), first=new Object(), second=new Object();
        check(!MinimapLifetime.detached(p,first,true),"live map must survive");
        check(!MinimapLifetime.detached(p,second,true),"live dimension change is handled by scanner");
        check(MinimapLifetime.detached(null,first,true),"player left before level");
        check(MinimapLifetime.detached(p,null,true),"level left before player");
        check(MinimapLifetime.detached(null,null,true),"title still owns old state");
        check(!MinimapLifetime.detached(null,null,false),"already retired must not repeat work");
        check(!MinimapLifetime.detached(p,second,false),"joining world without prior state");
        System.out.println("MinimapLifetime: title, partial teardown, no double disposal, reconnect passed.");
    }
    private static void viewport() {
        // Compare both axes' shared sampling rule to a world-coordinate oracle, independent
        // of the map pixel indexing. Cover every selectable zoom and display size.
        int cases = 0;
        for (int zoomStep = 2; zoomStep <= 16; zoomStep++) {
            float zoom = zoomStep / 4f;
            int cachedRange = (int) Math.floor(15 * zoom - 1);
            for (int center : new int[] {-29_999_900, -1, 0, 29_999_900}) {
                for (int size = 48; size <= 160; size += 4) {
                    for (int delta = -cachedRange; delta <= cachedRange; delta++) {
                        for (double fraction : new double[] {0.01, 0.5, 0.99}) {
                            double player = center + delta + fraction;
                            float start = MinimapViewport.sourceStart(player, center, zoom);
                            check(start >= 0 && start + MinimapViewport.SPAN <= 128, "escaped guard band");
                            for (int screenX : new int[] {0, size / 2, size - 1}) {
                                double t = (screenX + 0.5) / size;
                                double readWorld = center + 0.5 + (start + t * MinimapViewport.SPAN - 64) * zoom;
                                double wantWorld = player + (t - 0.5) * 98 * zoom;
                                check(Math.abs(readWorld - wantWorld) < 0.00001, "terrain and marker drift");
                            }
                            cases++;
                        }
                    }
                }
            }
        }
        check(MinimapViewport.sourceStart(1234.5, 1234, 1) == 15f, "stationary crop moved");
        check(MinimapViewport.sourceStart(1248.5, 1234, 1) == 29f, "right guard not sampled");
        check(MinimapViewport.sourceStart(1220.5, 1234, 1) == 1f, "left guard not sampled");
        check(MinimapViewport.sourceStart(100_000, 0, 0.5f) == 30f, "teleport wrapped right");
        check(MinimapViewport.sourceStart(-100_000, 0, 4f) == 0f, "teleport wrapped left");
        System.out.println("MinimapViewport: " + cases + " signed movement/position/zoom/size cases passed.");
    }
    public static void main(String[] args) { viewport(); lifetime(); new MinimapPixelChecks().run(); }
}
