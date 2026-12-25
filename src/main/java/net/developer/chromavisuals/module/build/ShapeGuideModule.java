package net.developer.chromavisuals.module.build;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.ActionKey;
import net.developer.chromavisuals.client.HudStyle;
import net.developer.chromavisuals.client.ModFont;
import net.developer.chromavisuals.client.WorldProjector;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.client.render.WorldDraw.Frame;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public class ShapeGuideModule extends Module {
    private static final String[] SHAPES = new String[]{"Circle", "Sphere", "Dome", "Cylinder", "Square", "Diamond"};
    private final KeybindSetting centerKey = register(new KeybindSetting("Center Key", 78));
    private final ModeSetting shape = register(new ModeSetting("Shape", "Which shape to show", SHAPES, 0));
    private final NumberSetting radius = register(new NumberSetting("Radius", "Radius of the shape", 1.0F, 64.0F, 0.5F, 8.0F, " bl."));
    private final NumberSetting height = register(new NumberSetting("Height", "Height of the cylinder", 1.0F, 64.0F, 1.0F, 6.0F, " bl."));
    private final BooleanSetting filled = register(new BooleanSetting("Filled", "Show all blocks inside, not only the outline", false));
    private final BooleanSetting layerOnly = register(
        new BooleanSetting("Only My Layer", "Show only the layer at your feet height (handy for big spheres and domes)", false)
    );
    private final ColorSetting color = register(new ColorSetting("Color", "Color of the guide blocks", 80, 200, 255, 255));
    private BlockPos center;
    private Object world;
    private final List<BlockPos> blocks = new ArrayList<>();
    private String signature = "";
    private final double[] proj = new double[3];

    public ShapeGuideModule() {
        super("Shape Guide", "Guides for circles, spheres, domes", Category.BUILD, false);
        WorldDraw.add(this::render);
    }

    @Override
    protected void onDisable() {
        clearGuide();
        this.world = null;
    }

    private void clearGuide() {
        this.center = null;
        this.blocks.clear();
        this.signature = "";
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (world != mc.level) {
            world = mc.level;
            clearGuide();
        }
        if (mc.level == null || mc.player == null) return;
        if (ActionKey.pressed(this.centerKey)) {
            HitResult hit = Minecraft.getInstance().hitResult;
            if (hit instanceof BlockHitResult bh && hit.getType() == Type.BLOCK) {
                BlockPos p = bh.getBlockPos().above();
                this.center = p.equals(this.center) ? null : p;
            }
        }

        this.rebuild();
    }

    private void rebuild() {
        if (this.center == null) {
            this.blocks.clear();
            this.signature = "";
        } else {
            String sig = this.center + "|" + this.shape.index() + "|" + this.radius.get() + "|" + this.height.get() + "|" + this.filled.get();
            if (!sig.equals(this.signature)) {
                this.signature = sig;
                this.blocks.clear();
                double r = this.radius.get();
                int ri = (int)Math.ceil(r);
                int shapeIdx = this.shape.index();
                int h = Math.round(this.height.get());
                boolean fill = this.filled.get();
                int yMin = 0;
                int yMax = 0;
                switch (shapeIdx) {
                    case 1:
                        yMin = -ri;
                        yMax = ri;
                        break;
                    case 2:
                        yMax = ri;
                        break;
                    case 3:
                        yMax = h - 1;
                }

                for (int y = yMin; y <= yMax; y++) {
                    for (int x = -ri; x <= ri; x++) {
                        for (int z = -ri; z <= ri; z++) {
                            if (this.inside(shapeIdx, x, y, z, r)) {
                                boolean edge = fill
                                    || !this.inside(shapeIdx, x + 1, y, z, r)
                                    || !this.inside(shapeIdx, x - 1, y, z, r)
                                    || !this.inside(shapeIdx, x, y, z + 1, r)
                                    || !this.inside(shapeIdx, x, y, z - 1, r)
                                    || (shapeIdx == 1 || shapeIdx == 2)
                                        && (!this.inside(shapeIdx, x, y + 1, z, r) || !this.inside(shapeIdx, x, y - 1, z, r) && (shapeIdx == 1 || y > 0));
                                if (edge) {
                                    this.blocks.add(this.center.offset(x, y, z));
                                    if (this.blocks.size() >= 20000) {
                                        return;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean inside(int shapeIdx, int x, int y, int z, double r) {
        double rr = (r + 0.45) * (r + 0.45);

        return switch (shapeIdx) {
            case 1 -> x * x + y * y + z * z <= rr;
            case 2 -> y >= 0 && x * x + y * y + z * z <= rr;
            default -> x * x + z * z <= rr;
            case 4 -> Math.max(Math.abs(x), Math.abs(z)) <= Math.round(r);
            case 5 -> Math.abs(x) + Math.abs(z) <= Math.round(r);
        };
    }

    private final AABB[] outlines = new AABB[3000];

    private void render(Frame f) {
        if (this.isEnabled() && !this.blocks.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            if (this.world != mc.level || mc.level == null || mc.player == null) return;
            int footY = mc.player.blockPosition().getY();
            int col = this.color.argb();
            VertexConsumer quads = f.quads();
            int drawn = 0;
            double maxDist = 9216.0;

            for (BlockPos p : this.blocks) {
                if ((!this.layerOnly.get() || p.getY() == footY)
                    && !(p.distToCenterSqr(f.cam) > maxDist)
                    && (mc.level.getBlockState(p).isAir() || mc.level.getBlockState(p).canBeReplaced())) {
                    AABB box = WorldDraw.rel(new AABB(p).deflate(0.12), f.cam);
                    WorldDraw.boxFaces(quads, f.pose, box, WorldDraw.withAlpha(col, 60));
                    if (drawn < outlines.length) outlines[drawn]=box;

                    if (++drawn > 8000) {
                        break;
                    }
                }
            }

            VertexConsumer lines = f.lines();
            for (int i=0;i<Math.min(drawn,outlines.length);i++) {
                WorldDraw.boxEdges(lines,f.pose,outlines[i],WorldDraw.withAlpha(col,200),1.5F);
                outlines[i]=null;
            }
            WorldDraw.boxEdges(lines, f.pose, WorldDraw.rel(new AABB(this.center).inflate(0.02), f.cam), -1, 2.5F);
        }
    }

    @Override
    public void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (this.center != null && this.world == mc.level && !mc.options.hideGui && ModConfig.hudEnabled && WorldProjector.begin(mc)) {
            if (WorldProjector.project(this.center.getX() + 0.5, this.center.getY() + 1.6, this.center.getZ() + 0.5, this.proj)) {
                Font font = mc.font;
                String text = SHAPES[this.shape.index()] + "  r=" + this.radius.get() + "  ·  " + this.blocks.size() + " bl.";
                int w = ModFont.width(font, text) + 12;
                int x = (int)this.proj[0] - w / 2;
                int y = (int)this.proj[1] - 14;
                HudStyle.island(g, x, y, w, 13, 1.0F);
                ModFont.draw(g, font, text, x + 6, y + 3, this.color.argb(), false);
            }
        }
    }
}
