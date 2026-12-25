package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.Category;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/**
 * Своя обводка блока под прицелом: цвет (или перелив), толщина, полупрозрачная заливка граней
 * и плавное "перетекание" рамки между блоками.
 */
public class BlockOutlineModule extends Module {

    public static BlockOutlineModule INSTANCE;

    private final ModeSetting colorMode = register(new ModeSetting("Color Mode",
            "Static color, rainbow that changes over time, or the HUD accent color",
            new String[]{"Static", "Chroma", "Accent"}, 0));
    private final ColorSetting color = register(new ColorSetting("Color", "Outline color", 255, 255, 255, 230));
    private final NumberSetting width = register(new NumberSetting("Width", "Line thickness", 1, 10, 0.5f, 3, " px"));
    private final BooleanSetting fill = register(new BooleanSetting("Fill", "Fill the block faces with a light tint", true));
    private final NumberSetting fillOpacity = register(new NumberSetting("Fill Opacity", "How visible the fill is", 2, 80, 1, 14, "%"));
    private final BooleanSetting smooth = register(new BooleanSetting("Smooth Move",
            "The outline glides to the next block instead of jumping", true));

    private final BooleanSetting contrast = register(new BooleanSetting("Contrast Outline",
            "Underlay for legible outlines against both light and dark blocks", true));
    private Object shapeRef, world, owner;
    private List<AABB> cachedBoxes=List.of();
    private FocusShape geometry;
    private double shownX,shownY,shownZ;
    private int targetX,targetY,targetZ;
    private long lastNanos, moveUntil, fadeStart;
    private long retryAt, lastWarning;
    private boolean warned;

    public BlockOutlineModule() {
        super("Block Outline", "Custom outline of the aimed block",
                Category.VISUALS, false);
        INSTANCE = this;
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register(this::onOutline);
    }

    private int outlineColor() {
        int a = this.color.a();
        return switch (this.colorMode.index()) {
            case 1 -> WorldDraw.chroma(1.5f, 0f, a);
            case 2 -> WorldDraw.withAlpha(net.developer.chromavisuals.client.gui.components.UiTheme.hudAccent(), a);
            default -> this.color.argb();
        };
    }

    @Override
    protected void onDisable() {
        shapeRef=world=owner=null;
        geometry=null;
        cachedBoxes=List.of();
        lastNanos=moveUntil=fadeStart=0;
    }

    private boolean onOutline(LevelRenderContext context, BlockOutlineRenderState state) {
        if (!this.isEnabled() || context == null || state == null || state.shape() == null) return true;
        long now=System.nanoTime();
        if (retryAt!=0 && now-retryAt<0) return true;
        try {
            return drawOutline(context, state);
        } catch (RuntimeException failure) {
            // Keep vanilla's outline rather than taking down the full level renderer.
            retryAt=now+1_000_000_000L;
            if (!warned || now-lastWarning>=30_000_000_000L) {
                warned=true;
                lastWarning=now;
                System.err.println("[ChromaVisuals] Block Outline failed; retrying in 1 s: " + failure);
            }
            return true;
        }
    }

    private boolean drawOutline(LevelRenderContext context, BlockOutlineRenderState state) {
        PoseStack poseStack=context.poseStack();
        MultiBufferSource buffers=context.bufferSource();
        if(poseStack==null || !(buffers instanceof MultiBufferSource.BufferSource source) || state.shape().isEmpty()) return true;
        Minecraft mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null)return true;
        if(world!=mc.level || owner!=mc.player) {
            onDisable();
            world=mc.level;
            owner=mc.player;
        }
        boolean changedShape=false;
        if(shapeRef!=state.shape()) {
            List<AABB> parts=state.shape().toAabbs();
            changedShape=!cachedBoxes.equals(parts);
            if(changedShape || shapeRef==null) {
                cachedBoxes=List.copyOf(parts);
                geometry=FocusShape.create(cachedBoxes);
            }
            shapeRef=state.shape();
        }
        // For exceptional shape complexity, leave the real vanilla outline intact.
        if(geometry==null) return true;
        if (context.levelState()==null || context.levelState().cameraRenderState==null) return true;
        Vec3 cam=context.levelState().cameraRenderState.pos;
        BlockPos pos=state.pos();
        if (cam==null || pos==null || !Double.isFinite(cam.x) || !Double.isFinite(cam.y) || !Double.isFinite(cam.z)) return true;
        int nx=pos.getX(),ny=pos.getY(),nz=pos.getZ();
        long now=System.nanoTime(),dt=now-lastNanos;
        boolean changedPos=nx!=targetX||ny!=targetY||nz!=targetZ;
        double dx=nx-shownX,dy=ny-shownY,dz=nz-shownZ;
        boolean snap=!smooth.get()||lastNanos==0||dt<0||dt>350_000_000L
                ||changedShape||dx*dx+dy*dy+dz*dz>16;
        if(snap) {
            shownX=nx;shownY=ny;shownZ=nz;
            moveUntil=now;
            fadeStart=now;
        } else {
            if(changedPos) {
                moveUntil=now+180_000_000L;
                fadeStart=now;
            }
            if(now-moveUntil>=0 || dx*dx+dy*dy+dz*dz<1e-6) {
                shownX=nx;shownY=ny;shownZ=nz;
            } else {
                double k=1-Math.exp(-22*Math.min(0.1,dt/1e9));
                shownX+=dx*k;shownY+=dy*k;shownZ+=dz*k;
            }
        }
        targetX=nx;targetY=ny;targetZ=nz;
        lastNanos=now;
        // Short transition, never fade to invisible. A different shape snaps rather than smearing its bounds.
        float fade=smooth.get()?0.72f+0.28f*Math.max(0,Math.min(1,(now-fadeStart)/140_000_000f)):1f;
        int raw=outlineColor();
        int alpha=Math.round((raw>>>24)*fade);
        int col=WorldDraw.withAlpha(raw,alpha);
        PoseStack.Pose pose=poseStack.last();
        double x=shownX-cam.x, y=shownY-cam.y, z=shownZ-cam.z;
        if(fill.get()) {
            int fa=Math.round(fillOpacity.get()*2.55f*fade);
            VertexConsumer quads=source.getBuffer(RenderTypes.debugQuads());
            geometry.fill(quads,pose,x,y,z,WorldDraw.withAlpha(raw,fa));
            source.endBatch(RenderTypes.debugQuads());
        }
        VertexConsumer lines=source.getBuffer(RenderTypes.linesTranslucent());
        float thick=width.get();
        if(contrast.get() && alpha>0) {
            int luma=(54*((raw>>16)&255)+183*((raw>>8)&255)+19*(raw&255))>>8;
            int edge=luma>=128?0xFF10151C:0xFFF5F8FF;
            geometry.outline(lines,pose,x,y,z,WorldDraw.withAlpha(edge,Math.round(alpha*0.80f)),thick+2f);
        }
        if(alpha>0) geometry.outline(lines,pose,x,y,z,col,thick);
        source.endBatch(RenderTypes.linesTranslucent());
        return false;
    }
}
