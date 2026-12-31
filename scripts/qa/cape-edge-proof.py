#!/usr/bin/env python3
"""Source-driven cape winding regression, requiring Python 3 and a JDK >= 17.

Run from any directory:
    python3 scripts/qa/cape-edge-proof.py
    python3 scripts/qa/cape-edge-proof.py --baseline /path/to/friends18-source

Compile the actual production geometry methods into a temporary Java harness.
The recording consumer preserves every vertex attribute but does NOT invoke
Minecraft, its culling pipelines, or a GPU. No dependencies or network needed.
The optional Friends.18 baseline proves that only left edge ordering changed.
"""
import argparse
from pathlib import Path
import subprocess
import tempfile


METHODS = (
    " float ripple(", " float[] point(", " void edge(", " void bottom(",
    " void quad(", " int color(", " void vertex(", " void cloth(", " void logo(",
)
FIXTURES = [(r, c, bent) for r, c in ((12, 6), (20, 10), (32, 14)) for bent in (0, 1)]

HARNESS = """
    static class ChromaCapeModule {
        // Distinct colors per row/column make accidental attribute swaps observable.
        int clothColor(int style, float t, float u, float time) {
            return 0xff000000 | ((31 + Math.round(t * 190)) << 16)
                | ((13 + Math.round(u * 180)) << 8) | Math.round(44 + 40 * t + 20 * u);
        }
    }

    static class PoseStack { static class Pose {} }
    static class OverlayTexture { static final int NO_OVERLAY = 655360; }
    static final int LIGHT = 0xd000a0;

    record V(float x, float y, float z, float nx, float ny, float nz,
             float u, float t, int color, int light, int overlay) {
        String csv() {
            return x+","+y+","+z+","+nx+","+ny+","+nz+","+u+","+t+","+color+","+light+","+overlay;
        }
    }

    static class VertexConsumer {
        final List<V> vertices = new ArrayList<>();
        float x, y, z, u, t;
        int color, light, overlay;
        VertexConsumer addVertex(PoseStack.Pose p, float x, float y, float z) {
            this.x=x; this.y=y; this.z=z; return this;
        }
        VertexConsumer setColor(int c) {color=c; return this;}
        VertexConsumer setUv(float u, float t) {this.u=u; this.t=t; return this;}
        VertexConsumer setOverlay(int o) {overlay=o; return this;}
        VertexConsumer setLight(int l) {light=l; return this;}
        VertexConsumer setNormal(PoseStack.Pose p, float nx, float ny, float nz) {
            vertices.add(new V(x,y,z,nx,ny,nz,u,t,color,light,overlay)); return this;
        }
        void dump(String fixture, String part) {
            for (V v : vertices) System.out.println(fixture+"|"+part+"|"+v.csv());
        }
    }

    public static void main(String[] args) {
        for (int[] size : new int[][]{{12,6},{20,10},{32,14}}) {
            for (int bent : new int[]{0,1}) {
                int r=size[0], c=size[1];
                float[] y=new float[r+1], z=y.clone(), a=new float[2*(r+1)];
                // One straight and one bent, laterally shifted, fluttering chain.
                for (int i=0; i<=r; i++) {
                    a[i]=bent*(.12f+.22f*(float)Math.sin(i/(float)r));
                    a[r+1+i]=bent*.05f*i/r;
                    if (i<r) {
                        y[i+1]=y[i]+(float)Math.cos(a[i])/r;
                        z[i+1]=z[i]+(float)Math.sin(a[i])/r;
                    }
                }
                PoseStack.Pose pose=new PoseStack.Pose();
                ChromaCapeModule m=new ChromaCapeModule();
                VertexConsumer whole=new VertexConsumer(), logoVc=new VertexConsumer();
                cloth(pose,whole,m,y,z,a,r,c,3.8f,bent,.2f,2,LIGHT);
                logo(pose,logoVc,y,z,a,r,c,3.8f,bent,.2f,LIGHT);
                String fixture=r+","+c+","+bent;
                whole.dump(fixture,"cloth");
                logoVc.dump(fixture,"logo");
            }
        }
    }
"""


def method(source, marker):
    """Extract entire Java method, including its private static declaration."""
    start = source.index(marker)
    line = source.rfind("\n", 0, start) + 1
    brace = source.index("{", start)
    depth = 1
    for i in range(brace + 1, len(source)):
        depth += (source[i] == "{") - (source[i] == "}")
        if depth == 0:
            return source[line:i + 1]
    raise ValueError(f"Unterminated method {marker}")


def record(root):
    layer = root / "src/main/java/net/developer/chromavisuals/client/render/ChromaCapeLayer.java"
    source = layer.read_text(encoding="utf-8")
    constants = "\n".join(line for line in source.splitlines() if "static final float HALF_" in line)
    methods = "\n".join(method(source, name) for name in METHODS)
    with tempfile.TemporaryDirectory(prefix="chroma-cape-") as tmp:
        target = Path(tmp) / "Probe.java"
        target.write_text(
            "import java.util.*;\nclass Probe {\n" + constants + "\n" + methods + HARNESS + "}\n",
            encoding="utf-8",
        )
        result = subprocess.run(["java", str(target)], text=True, capture_output=True)
        if result.returncode:
            raise RuntimeError(result.stderr)
    output = {}
    for line in result.stdout.splitlines():
        fixture, kind, attrs = line.split("|")
        key = tuple(map(int, fixture.split(","))), kind
        output.setdefault(key, []).append(tuple(attrs.split(",")))
    return output


def groups(records, fixture):
    r, c, _ = fixture
    cloth = records[fixture, "cloth"]
    logo = records[fixture, "logo"]
    broad = cloth[:r*c*8]
    sides = cloth[r*c*8:r*c*8+r*8]
    return {
        "cloth_faces": broad,
        "left": [v for i in range(r) for v in sides[8*i:8*i+4]],
        "right": [v for i in range(r) for v in sides[8*i+4:8*i+8]],
        "bottom": cloth[r*c*8+r*8:],
        "logo": logo,
    }


def dot(a, b, c):
    p, q, r = [list(map(float, v[:6])) for v in (a, b, c)]
    x, y, z = (q[i] - p[i] for i in range(3))
    X, Y, Z = (r[i] - p[i] for i in range(3))
    return (y*Z-z*Y)*p[3] + (z*X-x*Z)*p[4] + (x*Y-y*X)*p[5]


def quads(vertices):
    if len(vertices) % 4:
        raise AssertionError("Incomplete quad")
    for i in range(0, len(vertices), 4):
        yield vertices[i:i+4]


def reversed_triangles(vertices):
    return sum(int(dot(a,b,c) <= 0) + int(dot(a,c,d) <= 0) for a,b,c,d in quads(vertices))


def require(condition, detail):
    if not condition:
        raise AssertionError(detail)


def inspect(records, fixture, baseline=False):
    r, c, bent = fixture
    parts = groups(records, fixture)
    logo_rows = sum((i+1)/r >= .15 and i/r <= .66 for i in range(r))
    counts = {"cloth_faces": r*c*8, "left": r*4, "right": r*4, "bottom": c*4, "logo": logo_rows*c*4}
    result = {}
    for name, vertices in parts.items():
        require(len(vertices) == counts[name], f"{fixture} {name}: vertex count {len(vertices)}")
        bad = reversed_triangles(vertices)
        require(bad == (r*2 if baseline and name == "left" else 0),
                f"{fixture} {name}: reversed triangles {bad}/{len(vertices)//2}")
        for v in vertices:
            require(int(v[9]) == 0xd000a0 and int(v[10]) == 655360, "Light or overlay changed")
        result[name] = bad
    # Validate each edge row's normal, seam UV and top/bottom color attachment.
    for name, nx, seam in (("left",-1,.995),("right",1,.005)):
        for i, quad in enumerate(quads(parts[name])):
            for v in quad:
                require(tuple(map(float,v[3:6])) == (nx,0,0), f"{fixture} {name}: wrong normal")
                require(abs(float(v[6])-seam) < 1e-6, f"{fixture} {name}: wrong seam UV")
            order = [i,i+1,i+1,i] if name == "left" and not baseline else [i,i,i+1,i+1]
            require(all(abs(float(v[7])-row/r)<1e-6 for v,row in zip(quad,order)),
                    f"{fixture} {name}: wrong row UV order")
            by_row = {}
            for v,row in zip(quad,order):
                by_row.setdefault(row,set()).add(v[8])
            require(all(len(colors)==1 for colors in by_row.values()),
                    f"{fixture} {name}: color detached from row")
    return parts, result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=Path(__file__).resolve().parents[2])
    parser.add_argument("--baseline", type=Path, help="Optional unmodified Friends.18 source root")
    args = parser.parse_args()
    current = record(args.source)
    previous = record(args.baseline) if args.baseline else None
    for fixture in FIXTURES:
        parts, result = inspect(current, fixture)
        r,c,bent = fixture
        old_bad = ""
        if previous is not None:
            before, before_bad = inspect(previous, fixture, baseline=True)
            for name, vertices in parts.items():
                expected = before[name]
                if name == "left":
                    # Keep a-c diagonal and every vertex attribute intact; swap b and d.
                    expected = [v for a,b,c,d in quads(expected) for v in (a,d,c,b)]
                require(vertices == expected, f"{fixture} {name}: unintended vertex/attribute change")
            old_bad = f"old_left={before_bad['left']}/{2*r} "
        print(
            f"{r}x{c} bent={bent} {old_bad}left={result['left']}/{2*r} "
            f"right={result['right']}/{2*r} bottom={result['bottom']}/{2*c} "
            f"cloth_faces={result['cloth_faces']}/{len(parts['cloth_faces'])//2} "
            f"logo={result['logo']}/{len(parts['logo'])//2} "
            f"vertices={sum(map(len,parts.values()))}"
        )
    suffix = "; all vertex attributes and other face orders match Friends.18 exactly" if previous else ""
    print(f"PASS: {len(FIXTURES)} straight/bent detail fixtures{suffix}")


if __name__ == "__main__":
    main()
