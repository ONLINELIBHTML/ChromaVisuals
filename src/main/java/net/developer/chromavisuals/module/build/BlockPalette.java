package net.developer.chromavisuals.module.build;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockPalette {
    private static volatile List<BlockPalette.Entry> entries;
    private static volatile boolean loading;
    private static volatile float progress;

    private BlockPalette() {
    }

    public static boolean ready() {
        return entries != null;
    }

    public static boolean loading() {
        return loading;
    }

    public static float progress() {
        return progress;
    }

    public static void invalidate() {
        entries = null;
    }

    public static void ensureLoaded() {
        if (entries == null && !loading) {
            Minecraft mc = Minecraft.getInstance();

            record Job(Block block, Item item, BlockState state, Identifier texture, int tint, boolean full) {
            }

            List<Job> jobs = new ArrayList<>();

            for (Block block : BuiltInRegistries.BLOCK) {
                Item item = block.asItem();
                if (item != Items.AIR) {
                    BlockState state = block.defaultBlockState();

                    try {
                        TextureAtlasSprite sprite = mc.getModelManager().getBlockStateModelSet().getParticleMaterial(state).sprite();
                        Identifier name = sprite.contents().name();
                        if (!name.getPath().contains("missingno")) {
                            Identifier tex = Identifier.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png");
                            int tint = -1;
                            BlockTintSource source = mc.getBlockColors().getTintSource(state, 0);
                            if (source != null) {
                                tint = source.color(state);
                            }

                            boolean full;
                            try {
                                full = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && state.canOcclude();
                            } catch (RuntimeException ignored) {
                                full = false;
                            }

                            jobs.add(new Job(block, item, state, tex, tint, full));
                        }
                    } catch (RuntimeException ignored) {
                    }
                }
            }

            loading = true;
            progress = 0.0F;
            Thread t = new Thread(() -> {
                List<BlockPalette.Entry> out = new ArrayList<>();
                int done = 0;

                for (Job job : jobs) {
                    done++;
                    progress = (float)done / jobs.size();
                    int[] avg = average(mc, job.texture);
                    if (avg != null) {
                        int r = avg[0];
                        int g = avg[1];
                        int b = avg[2];
                        if (job.tint != -1) {
                            r = r * (job.tint >> 16 & 0xFF) / 255;
                            g = g * (job.tint >> 8 & 0xFF) / 255;
                            b = b * (job.tint & 0xFF) / 255;
                        }

                        float[] lab = lab(r, g, b);
                        out.add(new BlockPalette.Entry(job.block, job.item, r << 16 | g << 8 | b, lab[0], lab[1], lab[2], job.full, avg[3] / 255.0F));
                    }
                }

                entries = Collections.unmodifiableList(out);
                loading = false;
            }, "ChromaVisuals block palette");
            t.setDaemon(true);
            t.start();
        }
    }

    private static int[] average(Minecraft mc, Identifier texture) {
        try {
            Optional<Resource> res = mc.getResourceManager().getResource(texture);
            if (res.isEmpty()) {
                return null;
            }
            try (InputStream in = res.get().open();
                 NativeImage img = NativeImage.read(in)) {
                int w = img.getWidth();
                int h = Math.min(img.getHeight(), w);
                double sr = 0.0;
                double sg = 0.0;
                double sb = 0.0;
                double sw = 0.0;
                int opaque = 0;

                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int c = img.getPixel(x, y);
                        int a = c >>> 24 & 0xFF;
                        if (a >= 32) {
                            if (a > 200) {
                                opaque++;
                            }

                            double wt = a / 255.0;
                            sr += lin(c >> 16 & 0xFF) * wt;
                            sg += lin(c >> 8 & 0xFF) * wt;
                            sb += lin(c & 0xFF) * wt;
                            sw += wt;
                        }
                    }
                }

                if (sw <= 0.0) {
                    return null;
                }
                return new int[]{srgb(sr / sw), srgb(sg / sw), srgb(sb / sw),
                        Math.round(opaque * 255.0F / (w * h))};
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static double lin(int c) {
        double v = c / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static int srgb(double v) {
        double c = v <= 0.0031308 ? v * 12.92 : 1.055 * Math.pow(v, 0.4166666666666667) - 0.055;
        return Math.max(0, Math.min(255, (int)Math.round(c * 255.0)));
    }

    public static float[] lab(int r, int g, int b) {
        double rl = lin(r);
        double gl = lin(g);
        double bl = lin(b);
        double x = (rl * 0.4124 + gl * 0.3576 + bl * 0.1805) / 0.95047;
        double y = rl * 0.2126 + gl * 0.7152 + bl * 0.0722;
        double z = (rl * 0.0193 + gl * 0.1192 + bl * 0.9505) / 1.08883;
        x = f(x);
        y = f(y);
        z = f(z);
        return new float[]{(float)(116.0 * y - 16.0), (float)(500.0 * (x - y)), (float)(200.0 * (y - z))};
    }

    private static double f(double t) {
        return t > 0.008856 ? Math.cbrt(t) : 7.787 * t + 0.13793103448275862;
    }

    private static float dist(BlockPalette.Entry e, float l, float a, float b) {
        float dl = e.l - l;
        float da = e.a - a;
        float db = e.b - b;
        return dl * dl + da * da + db * db;
    }

    public static BlockPalette.Entry find(Block block) {
        List<BlockPalette.Entry> list = entries;
        if (list == null) {
            return null;
        } else {
            for (BlockPalette.Entry e : list) {
                if (e.block == block) {
                    return e;
                }
            }

            return null;
        }
    }

    private static boolean allowed(BlockPalette.Entry e, boolean onlyFull) {
        return !onlyFull || e.full && e.coverage > 0.9F;
    }

    public static List<BlockPalette.Entry> similar(BlockPalette.Entry base, int count, boolean onlyFull) {
        List<BlockPalette.Entry> list = entries;
        if (list != null && base != null) {
            List<BlockPalette.Entry> out = new ArrayList<>();

            for (BlockPalette.Entry e : list) {
                if (e != base && allowed(e, onlyFull)) {
                    out.add(e);
                }
            }

            out.sort(Comparator.comparingDouble(ex -> dist(ex, base.l, base.a, base.b)));
            return out.subList(0, Math.min(count, out.size()));
        } else {
            return List.of();
        }
    }

    public static List<BlockPalette.Entry> gradient(BlockPalette.Entry from, BlockPalette.Entry to, int steps, boolean onlyFull) {
        List<BlockPalette.Entry> list = entries;
        if (list != null && from != null && to != null) {
            List<BlockPalette.Entry> out = new ArrayList<>();
            Set<Block> used = new HashSet<>();
            out.add(from);
            used.add(from.block);

            for (int i = 1; i < steps - 1; i++) {
                float t = (float)i / (steps - 1);
                float l = from.l + (to.l - from.l) * t;
                float a = from.a + (to.a - from.a) * t;
                float b = from.b + (to.b - from.b) * t;
                BlockPalette.Entry best = null;
                float bestD = Float.MAX_VALUE;

                for (BlockPalette.Entry e : list) {
                    if (allowed(e, onlyFull) && !used.contains(e.block) && e != to) {
                        float d = dist(e, l, a, b);
                        if (d < bestD) {
                            bestD = d;
                            best = e;
                        }
                    }
                }

                if (best != null) {
                    out.add(best);
                    used.add(best.block);
                }
            }

            out.add(to);
            return out;
        } else {
            return List.of();
        }
    }

    public record Entry(Block block, Item item, int rgb, float l, float a, float b, boolean full, float coverage) {
    }
}
