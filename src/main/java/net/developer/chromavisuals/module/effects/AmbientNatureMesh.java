package net.developer.chromavisuals.module.effects;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.gui.components.UiTheme;

/** Small, depth-tested ambient billboards. No textures or per-frame mesh allocations. */
final class AmbientNatureMesh {
    private AmbientNatureMesh() {}

    static float smooth(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x*x*(3f-2f*x);
    }

    static float lifetime(float age, float life) {
        return smooth(age / Math.max(0.01f, life * 0.18f))
                * smooth((life-age) / Math.max(0.01f, life * 0.27f));
    }

    static float clockPhase(long millis, int period) {
        return (float)(Math.PI * 2 * Math.floorMod(millis, period) / period);
    }

    /** Four soft, radial sectors, fading to alpha zero at the entire octagonal perimeter. */
    static void halo(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z,
                     float radius, int rgb, float alpha,
                     float rx, float ry, float rz, float ux, float uy, float uz) {
        int center = UiTheme.withAlpha(0xFF000000 | (rgb & 0xFFFFFF), alpha);
        int edge = rgb & 0xFFFFFF;
        final float diagonal = 0.70710678f;
        float rX=rx*radius, rY=ry*radius, rZ=rz*radius;
        float uX=ux*radius, uY=uy*radius, uZ=uz*radius;
        for (int horizontal=-1; horizontal<=1; horizontal+=2) {
            for (int vertical=-1; vertical<=1; vertical+=2) {
                float aX=horizontal*rX, aY=horizontal*rY, aZ=horizontal*rZ;
                float bX=vertical*uX, bY=vertical*uY, bZ=vertical*uZ;
                v.addVertex(pose,x,y,z).setColor(center);
                v.addVertex(pose,x+aX,y+aY,z+aZ).setColor(edge);
                v.addVertex(pose,x+(aX+bX)*diagonal,y+(aY+bY)*diagonal,z+(aZ+bZ)*diagonal).setColor(edge);
                v.addVertex(pose,x+bX,y+bY,z+bZ).setColor(edge);
            }
        }
    }

    /** A tapered, curled ribbon behind a luminous point. The two translucent halves
     * meet on a bright centerline. Segments cost exactly two quads each. */
    static void wisp(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z,
                     float size, float angle, float ripple, int rgb, float alpha, int steps,
                     float rx, float ry, float rz, float ux, float uy, float uz) {
        float cos=(float)Math.cos(angle), sin=(float)Math.sin(angle);
        float ax=rx*cos+ux*sin, ay=ry*cos+uy*sin, az=rz*cos+uz*sin;
        float bx=ux*cos-rx*sin, by=uy*cos-ry*sin, bz=uz*cos-rz*sin;
        int edge=rgb & 0xFFFFFF;
        float px=x,py=y,pz=z;
        float prevWidth=size*0.22f;
        int previous=UiTheme.withAlpha(0xFF000000 | edge,alpha);
        for (int i=1;i<=steps;i++) {
            float t=i/(float)steps;
            float length=size*(3.5f*t);
            float bend=size*0.53f*t*(float)Math.sin(t*2.6f+ripple);
            float cx=x-ax*length+bx*bend,cy=y-ay*length+by*bend,cz=z-az*length+bz*bend;
            float width=size*(0.22f*(1f-t)+0.025f);
            int current=UiTheme.withAlpha(0xFF000000 | edge,alpha*(1f-t)*(1f-t));
            for (int side=-1;side<=1;side+=2) {
                float sw=side*width,pw=side*prevWidth;
                v.addVertex(pose,px,py,pz).setColor(previous);
                v.addVertex(pose,cx,cy,cz).setColor(current);
                v.addVertex(pose,cx+bx*sw,cy+by*sw,cz+bz*sw).setColor(edge);
                v.addVertex(pose,px+bx*pw,py+by*pw,pz+bz*pw).setColor(edge);
            }
            px=cx;py=cy;pz=cz;prevWidth=width;previous=current;
        }
    }
}
