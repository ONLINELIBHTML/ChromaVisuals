package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.developer.chromavisuals.client.gui.components.UiTheme;
import net.developer.chromavisuals.client.render.LightMesh;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.developer.chromavisuals.module.visuals.NeonStudioModule;

/** One local cosmetic; no new particle emitters, textures or entities. */
final class CompanionMesh {
    private static final float[] CX = new float[9], CY = new float[9];
    static {
        for (int i=0;i<=8;i++) {
            CX[i]=(float)Math.cos(i*Math.PI/4);
            CY[i]=(float)Math.sin(i*Math.PI/4);
        }
    }

    private VertexConsumer buffer;
    private PoseStack.Pose pose;
    private float x,y,z,c,s;
    private int base,tip,ink,edge,glint;

    void render(WorldDraw.Frame f,int style,int tier,float x,float y,float z,float yaw,float time) {
        this.x=x; this.y=y; this.z=z;
        float a=yaw*0.017453293f;
        c=(float)Math.cos(a); s=(float)Math.sin(a);
        base=NeonStudioModule.spectrum(0);
        tip=NeonStudioModule.spectrum(1);
        ink=UiTheme.withAlpha(base,0.63f);
        edge=UiTheme.withAlpha(tip,0.35f);
        glint=UiTheme.withAlpha(UiTheme.lerpColor(tip,0xFFFFFFFF,0.65f),0.78f);
        buffer=f.glow();
        pose=f.pose;
        try {
            switch (style) {
                case 1 -> butterfly(tier,time);
                case 2 -> wisp(f,tier,time);
                case 3 -> koi(tier,time);
                default -> {}
            }
        } finally {
            buffer=null;
            pose=null;
        }
    }

    private void v(float u,float h,float d,int col) {
        buffer.addVertex(pose,x+c*u-s*d,y+h,z+s*u+c*d).setColor(col);
    }

    private void butterfly(int tier,float time) {
        // Folding wings: a broad, notched upper membrane and a trailing swallowtail.
        float fold=0.52f+0.39f*(float)Math.sin(time*0.78f);
        float cs=(float)Math.cos(fold),sn=(float)Math.sin(fold);
        diamond(0,0,0,0.035f,0.105f,0.024f,glint);
        for (int side=-1;side<=1;side+=2) {
            for (int k=0;k<=1;k++) {
                float h=k==0?0.14f:-0.145f;
                float span=k==0?0.25f:0.18f;
                // Radius and angle distinguish upper/lower lobes at every detail level.
                wing(side,cs,sn,0.018f,0,0.06f,h*0.82f,span*0.66f,h,span,h*0.58f,ink,glint);
                wing(side,cs,sn,0.018f,0,span,h*0.58f,span*0.76f,h*0.12f,span*0.30f,-h*0.16f,
                        UiTheme.withAlpha(tip,0.63f),edge);
                if (tier>0) {
                    wing(side,cs,sn,span*0.12f,h*0.2f,span*0.63f,h*0.81f,span*0.72f,h*0.72f,span*0.20f,h*0.11f,
                            glint,UiTheme.withAlpha(base,0.2f));
                    wing(side,cs,sn,span*0.50f,h*0.32f,span*0.92f,h*0.55f,span*0.81f,h*0.25f,span*0.64f,h*0.18f,
                            glint,edge);
                }
                if (tier>1 && k==1) {
                    wing(side,cs,sn,span*0.58f,h*0.48f,span*0.92f,h*0.65f,span*1.05f,h*1.21f,span*0.70f,h*0.91f,
                            UiTheme.withAlpha(tip,0.76f),edge);
                }
            }
        }
    }

    /** Rotate membrane vertices around the miniature's vertical body. */
    private void wing(int side,float cs,float sn,float a,float b,float d,float e,float g,float h,float j,float k,int inner,int outer) {
        wv(side,cs,sn,a,b,inner); wv(side,cs,sn,d,e,inner);
        wv(side,cs,sn,g,h,outer); wv(side,cs,sn,j,k,outer);
    }
    private void wv(int side,float cs,float sn,float u,float h,int col) {
        v(side*u*cs,h,u*sn,col);
    }

    private void wisp(WorldDraw.Frame f,int tier,float time) {
        float r=0.052f+0.01f*(float)Math.sin(time*0.2f);
        LightMesh.crystal(f,x,y,z,r,glint);
        // Two tilted ribbons around the pearl, each with a short transparent comet end.
        int segments=6+3*tier;
        for (int lane=0;lane<2;lane++) {
            float dir=lane==0?1:-1;
            for (int i=0;i<segments;i++) {
                float u=i/(float)segments,t=(i+1)/(float)segments;
                float a=dir*time*0.13f+lane*3.141593f+u*4.7f;
                float b=dir*time*0.13f+lane*3.141593f+t*4.7f;
                float ca=(float)Math.cos(a),sa=(float)Math.sin(a),cb=(float)Math.cos(b),sb=(float)Math.sin(b);
                float ha=dir*ca*0.055f,hb=dir*cb*0.055f;
                int col=UiTheme.withAlpha(UiTheme.lerpColor(base,tip,u),0.10f+0.62f*u);
                int next=UiTheme.withAlpha(UiTheme.lerpColor(base,tip,t),0.10f+0.62f*t);
                v(ca*0.105f,ha,sa*0.105f,col); v(cb*0.105f,hb,sb*0.105f,next);
                v(cb*0.137f,hb,sb*0.137f,next&0xFFFFFF); v(ca*0.137f,ha,sa*0.137f,col&0xFFFFFF);
            }
        }
    }

    private void koi(int tier,float time) {
        // Faceted luminous carp: a tapered head, broad swimming body and bifurcated silk tail.
        float sway=0.085f*(float)Math.sin(time*0.40f), rootSway=sway*0.30f;
        float pitch=0.013f*(float)Math.sin(time*0.25f);
        int step=tier==0?2:1;
        for (int i=0;i<8;i+=step) {
            int j=i+step;
            ringPanel(i,j,0,0.020f,0.14f,0.026f,0.031f,base,
                    0,pitch,0.025f,0.078f,0.067f,glint);
            ringPanel(i,j,0,pitch,0.025f,0.078f,0.067f,glint,
                    rootSway,0,-0.13f,0.030f,0.025f,tip);
            if (tier>0)
                ringPanel(i,j,rootSway,0,-0.13f,0.030f,0.025f,tip,
                        sway*0.55f,0,-0.17f,0.012f,0.014f,base);
        }
        for(int side=-1;side<=1;side+=2) {
            float fin=0.021f*(float)Math.sin(time*0.54f+side*0.38f);
            v(side*0.044f,0,0.06f,glint); v(side*0.118f,fin,-0.055f,ink);
            v(side*0.072f,fin-0.029f,-0.105f,edge); v(side*0.034f,-0.024f,-0.05f,tip);
            // Vertical tail petals at different heights overlap at the central spine only.
            v(sway*0.55f,0,-0.16f,glint); v(sway,side*0.081f,-0.26f,ink);
            v(sway,side*0.105f,-0.39f,edge); v(sway,side*0.018f,-0.30f,tip);
            if (tier>0) {
                v(sway*0.55f,0,-0.16f,glint); v(sway,side*0.052f,-0.28f,glint);
                v(sway,side*0.093f,-0.378f,edge); v(sway,side*0.018f,-0.30f,tip);
            }
            // Small bright eye on either side: visible even when the mesh is set to Eco.
            v(side*0.054f,0.028f,0.079f,glint); v(side*0.049f,0.028f,0.101f,glint);
            v(side*0.049f,0.008f,0.101f,glint); v(side*0.054f,0.008f,0.079f,glint);
        }
        if (tier>1) {
            v(0,0.052f,0.070f,glint); v(rootSway,0.11f,-0.025f,ink);
            v(rootSway,0.075f,-0.105f,edge); v(rootSway,0.028f,-0.13f,tip);
        }
    }

    private void ringPanel(int i,int j,float ax,float ay,float az,float aw,float ah,int a,
                           float bx,float by,float bz,float bw,float bh,int b) {
        v(ax+CX[i]*aw,ay+CY[i]*ah,az,a); v(ax+CX[j]*aw,ay+CY[j]*ah,az,a);
        v(bx+CX[j]*bw,by+CY[j]*bh,bz,b); v(bx+CX[i]*bw,by+CY[i]*bh,bz,b);
    }

    private void diamond(float x,float y,float z,float w,float h,float d,int col) {
        v(x-w,y,z,col);v(x,y+h,z,col);v(x+w,y,z,col);v(x,y-h,z,col);
        v(x,y,z-d,col);v(x,y+h,z,col);v(x,y,z+d,col);v(x,y-h,z,col);
    }
}
