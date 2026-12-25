package net.developer.chromavisuals.module.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.developer.chromavisuals.client.render.WorldDraw;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Cached boundary of the visible VoxelShape boxes, never their enclosing bounds. */
final class FocusShape {
    private static final double EPS=1e-7, BIAS=0.0015;
    private static final int MAX_PARTS=96, MAX_FACES=768, MAX_EDGES=1536;
    private record Rect(double u0,double v0,double u1,double v1) {}
    private record Face(int axis,int sign,double plane,Rect rect) {}
    private record Key(int axis,long a,long b) {}
    private record Span(double lo,double hi,int normal,int sign) {}
    private record Interval(double lo,double hi) {}
    private record Edge(int axis,double a,double b,double lo,double hi) {}

    private final List<Face> faces;
    private final List<Edge> edges;

    private FocusShape(List<Face> faces,List<Edge> edges) {
        this.faces=faces;
        this.edges=edges;
    }

    /** Return null for unusually fragmented shapes so the caller keeps vanilla drawing. */
    static FocusShape create(List<AABB> boxes) {
        if (boxes==null || boxes.isEmpty() || boxes.size()>MAX_PARTS) return null;
        for (AABB b : boxes) {
            if (b==null || !Double.isFinite(b.minX) || !Double.isFinite(b.minY) || !Double.isFinite(b.minZ)
                    || !Double.isFinite(b.maxX) || !Double.isFinite(b.maxY) || !Double.isFinite(b.maxZ)
                    || b.maxX-b.minX<=EPS || b.maxY-b.minY<=EPS || b.maxZ-b.minZ<=EPS) return null;
        }
        List<Face> faces=new ArrayList<>();
        for (AABB box:boxes) {
            for(int axis=0;axis<3;axis++) for(int sign=-1;sign<=1;sign+=2) {
                double plane=sign<0?lo(box,axis):hi(box,axis);
                int u=first(axis), v=second(axis);
                List<Rect> open=new ArrayList<>();
                open.add(new Rect(lo(box,u),lo(box,v),hi(box,u),hi(box,v)));
                for (AABB other:boxes) {
                    if (other==box) continue;
                    // Another volume directly beyond this face hides its overlapping rectangle.
                    boolean obscured=sign>0 ? lo(other,axis)<=plane+EPS && hi(other,axis)>plane+EPS
                            : hi(other,axis)>=plane-EPS && lo(other,axis)<plane-EPS;
                    if (!obscured) continue;
                    List<Rect> next=new ArrayList<>();
                    for(Rect piece:open) subtract(piece,lo(other,u),lo(other,v),hi(other,u),hi(other,v),next);
                    if(next.size()+faces.size()>MAX_FACES) return null;
                    open=next;
                    if(open.isEmpty())break;
                }
                if(open.size()+faces.size()>MAX_FACES)return null;
                for(Rect r:open)if(r.u1-r.u0>EPS&&r.v1-r.v0>EPS)faces.add(new Face(axis,sign,plane,r));
            }
        }

        // Exterior edges are intersections of faces of different normal axes:
        // coplanar joins between boxes do not draw distracting internal seams.
        Map<Key,List<Span>> lines=new HashMap<>();
        for(Face f:faces) {
            Rect r=f.rect;
            switch(f.axis) {
                case 0 -> {
                    add(lines,1,f.plane,r.v0,r.u0,r.u1,f); add(lines,1,f.plane,r.v1,r.u0,r.u1,f);
                    add(lines,2,f.plane,r.u0,r.v0,r.v1,f); add(lines,2,f.plane,r.u1,r.v0,r.v1,f);
                }
                case 1 -> {
                    add(lines,0,f.plane,r.v0,r.u0,r.u1,f); add(lines,0,f.plane,r.v1,r.u0,r.u1,f);
                    add(lines,2,r.u0,f.plane,r.v0,r.v1,f); add(lines,2,r.u1,f.plane,r.v0,r.v1,f);
                }
                case 2 -> {
                    add(lines,0,r.v0,f.plane,r.u0,r.u1,f); add(lines,0,r.v1,f.plane,r.u0,r.u1,f);
                    add(lines,1,r.u0,f.plane,r.v0,r.v1,f); add(lines,1,r.u1,f.plane,r.v0,r.v1,f);
                }
            }
        }
        List<Edge> edges=new ArrayList<>();
        for (var entry:lines.entrySet()) {
            Key k=entry.getKey();
            List<Span> spans=entry.getValue();
            int first=first(k.axis);
            // Four possible normal-sign pairs. Store only their true overlapping line intervals.
            for (int sa=-1;sa<=1;sa+=2) for (int sb=-1;sb<=1;sb+=2) {
                List<Interval> common=new ArrayList<>();
                for(Span a:spans) {
                    if(a.normal!=first || a.sign!=sa)continue;
                    for(Span b:spans) {
                        if(b.normal==first || b.sign!=sb)continue;
                        double l=Math.max(a.lo,b.lo), h=Math.min(a.hi,b.hi);
                        if(h-l>EPS)common.add(new Interval(l,h));
                        if(common.size()>MAX_EDGES)return null;
                    }
                }
                common.sort(Comparator.comparingDouble(Interval::lo));
                double l=0,h=0;boolean begun=false;
                for(Interval i:common) {
                    if(!begun){ l=i.lo; h=i.hi; begun=true; }
                    else if(i.lo<=h+EPS)h=Math.max(h,i.hi);
                    else { edges.add(edge(k,sa,sb,l,h)); l=i.lo; h=i.hi; }
                    if(edges.size()>MAX_EDGES)return null;
                }
                if(begun)edges.add(edge(k,sa,sb,l,h));
                if(edges.size()>MAX_EDGES)return null;
            }
        }
        if (edges.isEmpty()) return null;
        return new FocusShape(List.copyOf(faces),List.copyOf(edges));
    }

    private static Edge edge(Key k,int sa,int sb,double lo,double hi) {
        return new Edge(k.axis,k.a*EPS+sa*BIAS,k.b*EPS+sb*BIAS,lo,hi);
    }
    private static void add(Map<Key,List<Span>> m,int axis,double a,double b,double lo,double hi,Face f) {
        if(hi-lo<=EPS)return;
        Key k=new Key(axis,Math.round(a/EPS),Math.round(b/EPS));
        m.computeIfAbsent(k,ignored->new ArrayList<>()).add(new Span(lo,hi,f.axis,f.sign));
    }
    private static void subtract(Rect r,double u0,double v0,double u1,double v1,List<Rect> out) {
        double a=Math.max(r.u0,u0), b=Math.max(r.v0,v0), c=Math.min(r.u1,u1), d=Math.min(r.v1,v1);
        if(c-a<=EPS || d-b<=EPS){out.add(r);return;}
        part(out,r.u0,r.v0,a,r.v1); part(out,c,r.v0,r.u1,r.v1);
        part(out,a,r.v0,c,b); part(out,a,d,c,r.v1);
    }
    private static void part(List<Rect> out,double u0,double v0,double u1,double v1) {
        if(u1-u0>EPS && v1-v0>EPS)out.add(new Rect(u0,v0,u1,v1));
    }
    private static int first(int axis){return axis==0?1:0;}
    private static int second(int axis){return axis==2?1:2;}
    private static double lo(AABB b,int axis){return axis==0?b.minX:axis==1?b.minY:b.minZ;}
    private static double hi(AABB b,int axis){return axis==0?b.maxX:axis==1?b.maxY:b.maxZ;}

    void fill(VertexConsumer v,PoseStack.Pose p,double x,double y,double z,int color) {
        for(Face f:faces) {
            Rect r=f.rect;
            double plane=f.plane+f.sign*BIAS;
            boolean forward=f.axis==1?f.sign<0:f.sign>0;
            fv(v,p,f.axis,x,y,z,plane,r.u0,r.v0,color);
            fv(v,p,f.axis,x,y,z,plane,forward?r.u1:r.u0,forward?r.v0:r.v1,color);
            fv(v,p,f.axis,x,y,z,plane,r.u1,r.v1,color);
            fv(v,p,f.axis,x,y,z,plane,forward?r.u0:r.u1,forward?r.v1:r.v0,color);
        }
    }
    private static void fv(VertexConsumer v,PoseStack.Pose p,int axis,double x,double y,double z,double plane,double u,double w,int color) {
        switch(axis) {
            case 0 -> v.addVertex(p,(float)(x+plane),(float)(y+u),(float)(z+w)).setColor(color);
            case 1 -> v.addVertex(p,(float)(x+u),(float)(y+plane),(float)(z+w)).setColor(color);
            default -> v.addVertex(p,(float)(x+u),(float)(y+w),(float)(z+plane)).setColor(color);
        }
    }
    void outline(VertexConsumer vc,PoseStack.Pose p,double x,double y,double z,int c,float width) {
        for(Edge e:edges) {
            switch(e.axis) {
                case 0 -> WorldDraw.line(vc,p,(float)(x+e.lo),(float)(y+e.a),(float)(z+e.b),
                        (float)(x+e.hi),(float)(y+e.a),(float)(z+e.b),c,width);
                case 1 -> WorldDraw.line(vc,p,(float)(x+e.a),(float)(y+e.lo),(float)(z+e.b),
                        (float)(x+e.a),(float)(y+e.hi),(float)(z+e.b),c,width);
                default -> WorldDraw.line(vc,p,(float)(x+e.a),(float)(y+e.b),(float)(z+e.lo),
                        (float)(x+e.a),(float)(y+e.b),(float)(z+e.hi),c,width);
            }
        }
    }
}
