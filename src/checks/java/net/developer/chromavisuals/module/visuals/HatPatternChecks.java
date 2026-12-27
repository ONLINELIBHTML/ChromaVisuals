package net.developer.chromavisuals.module.visuals;

/** CPU material-space invariants. The separate client capture checks actual rasterization. */
public final class HatPatternChecks {
    public static void main(String[] args) {
        int n = HatPattern.SEGMENTS, bands = HatPattern.RINGS, anchors = 0;
        int[] expectedBodyQuads = {32, 32, 192, 192, 192, 32, 32};
        for (int style=0; style<expectedBodyQuads.length; style++) {
            assert n * HatPattern.rows(style) == expectedBodyQuads[style];
        }
        boolean[] visited = new boolean[n];
        int col = 0;
        for (int i=0; i<n; i++, col=HatPattern.next(col)) {
            assert !visited[col];
            visited[col] = true;
            for (int row=0; row<=bands; row++) {
                float first = HatPattern.starlight(col,row,0), prev=first, min=first, max=first;
                if (row==0) assert first==0f;
                for (int frame=1; frame<=240; frame++) {
                    float now = HatPattern.starlight(col,row,frame/60.0);
                    assert (first>0f) == (now>0f) : "star anchor moved";
                    assert now>=0f && now<=1f;
                    assert Math.abs(now-prev)<0.05f : "brightness cut";
                    min=Math.min(min,now); max=Math.max(max,now); prev=now;
                }
                if (first>0f) { anchors++; assert max-min>0.75f; }
            }
        }
        assert col==0 && anchors>=6 && anchors<=35 : "empty, overfilled, or open cone: "+anchors;
        System.out.println("HatPatternChecks: 7 styles, closed 32-column loop, "+anchors+" fixed stars, 240 continuous frames");
    }
}
