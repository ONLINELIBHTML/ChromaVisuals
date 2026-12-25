package net.developer.chromavisuals.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.ChromaEngine;
import net.developer.chromavisuals.client.mixin.ItemStackRenderStateAccessor;
import net.developer.chromavisuals.client.mixin.LayerRenderStateAccessor;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.joml.Matrix4f;
import org.joml.Vector3fc;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The held-item halo follows the exposed sprite contour rather than expanding every filled pixel.
 * Contiguous edges are merged; only the narrow feathered strips outside the contour are submitted.
 */
public final class HandGlow {
    private static final int[] GRIDS={6,12,20,32};
    private static final int[] QUAD_BUDGET={128,384,960};
    private static final Map<SpriteContents,Outline[]> CACHE=new WeakHashMap<>();
    private static final int TOP=1,BOTTOM=2,LEFT=3,RIGHT=4;

    private record Outline(int cols,int rows,short[] runs) {
        int count() { return runs.length/5; }
    }

    private HandGlow() {
    }

    public static void clearCache() { CACHE.clear(); }

    private static Outline outline(SpriteContents sprite,int lod) {
        Outline[] levels=CACHE.computeIfAbsent(sprite,key -> new Outline[GRIDS.length]);
        if (levels[lod]==null) levels[lod]=build(sprite,GRIDS[lod]);
        return levels[lod];
    }

    private static boolean occupied(boolean[] solid,int cols,int rows,int x,int y) {
        return x>=0 && y>=0 && x<cols && y<rows && solid[y*cols+x];
    }

    private static int horizontal(boolean[] solid,int cols,int rows,int x,int y) {
        boolean above=occupied(solid,cols,rows,x,y-1),below=occupied(solid,cols,rows,x,y);
        return above==below?0:below?TOP:BOTTOM;
    }

    private static int vertical(boolean[] solid,int cols,int rows,int x,int y) {
        boolean left=occupied(solid,cols,rows,x-1,y),right=occupied(solid,cols,rows,x,y);
        return left==right?0:right?LEFT:RIGHT;
    }

    private static int run(short[] out,int k,int x0,int y0,int x1,int y1,int direction) {
        out[k++]=(short)x0;out[k++]=(short)y0;out[k++]=(short)x1;out[k++]=(short)y1;out[k++]=(short)direction;
        return k;
    }

    private static Outline build(SpriteContents sprite,int max) {
        int w=sprite.width(),h=sprite.height();
        if (w<=0 || h<=0) return new Outline(1,1,new short[0]);
        float ratio=Math.min(1f,max/(float)Math.max(w,h));
        int cols=Math.max(1,Math.round(w*ratio)),rows=Math.max(1,Math.round(h*ratio));
        boolean[] solid=new boolean[cols*rows];
        for (int gy=0;gy<rows;gy++) for (int gx=0;gx<cols;gx++) {
            int x0=gx*w/cols,x1=Math.max(x0+1,(gx+1)*w/cols);
            int y0=gy*h/rows,y1=Math.max(y0+1,(gy+1)*h/rows);
            int sx=Math.min(4,x1-x0),sy=Math.min(4,y1-y0);
            // Even large resource packs get at most 16 alpha reads per cell.
            boolean filled=false;
            for (int iy=0;iy<sy && !filled;iy++) for (int ix=0;ix<sx && !filled;ix++) {
                int x=x0+(2*ix+1)*(x1-x0)/(2*sx);
                int y=y0+(2*iy+1)*(y1-y0)/(2*sy);
                filled=!sprite.isTransparent(0,x,y);
            }
            solid[gy*cols+gx]=filled;
        }
        short[] runs=new short[cols*rows*4*5];
        int k=0;
        for (int y=0;y<=rows;y++) {
            for (int x=0;x<cols;) {
                int direction=horizontal(solid,cols,rows,x,y);
                if (direction==0) { x++; continue; }
                int end=x+1;
                while (end<cols && horizontal(solid,cols,rows,end,y)==direction) end++;
                k=run(runs,k,x,y,end,y,direction);
                x=end;
            }
        }
        for (int x=0;x<=cols;x++) {
            for (int y=0;y<rows;) {
                int direction=vertical(solid,cols,rows,x,y);
                if (direction==0) { y++; continue; }
                int end=y+1;
                while (end<rows && vertical(solid,cols,rows,x,end)==direction) end++;
                k=run(runs,k,x,y,x,end,direction);
                y=end;
            }
        }
        return new Outline(cols,rows,Arrays.copyOf(runs,k));
    }

    public static void submit(ItemStackRenderState state, PoseStack pose, SubmitNodeCollector collector,
                              int color, float size, int rings) {
        if (!Float.isFinite(size) || size<=0 || rings<=0) return;
        int tier=Math.max(0,Math.min(2,NeonStudioModule.detailLevel()));
        int remaining=QUAD_BUDGET[tier];
        if (ChromaEngine.lowMemory()) remaining=Math.min(remaining,384);
        int ringLimit=Math.min(rings,tier==0?1:tier==1?3:6);
        int submitted=0;
        ItemStackRenderStateAccessor acc=(ItemStackRenderStateAccessor)state;
        ItemStackRenderState.LayerRenderState[] layers=acc.chromavisuals$layers();
        int count=Math.min(8,Math.min(acc.chromavisuals$activeLayerCount(),layers.length));
        for (int i=0;i<count && remaining>0 && submitted<1+tier;i++) {
            LayerRenderStateAccessor layer=(LayerRenderStateAccessor)layers[i];
            List<BakedQuad> quads=layer.chromavisuals$quads();
            if (quads==null || quads.isEmpty() || quads.size()>1024) continue;
            float minX=Float.MAX_VALUE,minY=Float.MAX_VALUE,minZ=Float.MAX_VALUE;
            float maxX=-Float.MAX_VALUE,maxY=-Float.MAX_VALUE,maxZ=-Float.MAX_VALUE;
            for (BakedQuad q:quads) for (int v=0;v<4;v++) {
                Vector3fc p=q.position(v);
                minX=Math.min(minX,p.x());minY=Math.min(minY,p.y());minZ=Math.min(minZ,p.z());
                maxX=Math.max(maxX,p.x());maxY=Math.max(maxY,p.y());maxZ=Math.max(maxZ,p.z());
            }
            float w=maxX-minX,h=maxY-minY,depth=maxZ-minZ;
            if (!Float.isFinite(w+h+depth) || w<=0.001f || h<=0.001f || depth>Math.max(0.04f,Math.min(w,h)*0.3f)) continue;
            SpriteContents sprite=quads.get(0).materialInfo().sprite().contents();
            int lod=tier+1;
            Outline mesh=outline(sprite,lod);
            while (mesh.count()>remaining && lod>0) mesh=outline(sprite,--lod);
            if (mesh.count()==0 || mesh.count()>remaining) continue;
            int effectiveRings=Math.max(1,Math.min(ringLimit,remaining/mesh.count()));
            remaining-=mesh.count()*effectiveRings;
            submitted++;
            final Outline selected=mesh;
            final float fx=minX,fy=maxY,z=(minZ+maxZ)/2f;
            final float cw=w/selected.cols,ch=h/selected.rows;
            final float ext=Math.max(Math.min(cw,ch)*0.25f,size*Math.max(w,h));
            pose.pushPose();
            try {
                layer.chromavisuals$applyTransform(pose.last());
                collector.submitCustomGeometry(pose,WorldDraw.glowType(),
                        (p,vc) -> draw(p,vc,selected,fx,fy,z,cw,ch,ext,color,effectiveRings));
            } finally {
                pose.popPose();
            }
        }
    }

    private static void draw(PoseStack.Pose pose,VertexConsumer vc,Outline mesh,float fx,float fy,float z,
                             float cw,float ch,float ext,int color,int rings) {
        Matrix4f m=pose.pose();
        int r=(color>>16)&255,g=(color>>8)&255,b=color&255;
        float intensity=((color>>>24)==0?255:color>>>24)*0.67f;
        for (int ring=0;ring<rings;ring++) {
            float t0=ring/(float)rings,t1=(ring+1)/(float)rings;
            float e0=ext*t0,e1=ext*t1;
            int a0=Math.round(intensity*(1f-t0)*(1f-t0));
            int a1=Math.round(intensity*(1f-t1)*(1f-t1));
            for (int k=0;k<mesh.runs.length;k+=5) {
                float x0=fx+mesh.runs[k]*cw,y0=fy-mesh.runs[k+1]*ch;
                float x1=fx+mesh.runs[k+2]*cw,y1=fy-mesh.runs[k+3]*ch;
                int dir=mesh.runs[k+4];
                float nx=dir==LEFT?-1f:dir==RIGHT?1f:0f;
                float ny=dir==TOP?1f:dir==BOTTOM?-1f:0f;
                float tx=(dir==TOP||dir==BOTTOM)?1f:0f;
                float ty=(dir==TOP||dir==BOTTOM)?0f:-1f;
                // Taper the alpha outward and flare the ends slightly to join adjacent corners.
                vc.addVertex(m,x0+(nx-tx)*e0,y0+(ny-ty)*e0,z).setColor(r,g,b,a0);
                vc.addVertex(m,x1+(nx+tx)*e0,y1+(ny+ty)*e0,z).setColor(r,g,b,a0);
                vc.addVertex(m,x1+(nx+tx)*e1,y1+(ny+ty)*e1,z).setColor(r,g,b,a1);
                vc.addVertex(m,x0+(nx-tx)*e1,y0+(ny-ty)*e1,z).setColor(r,g,b,a1);
            }
        }
    }
}
