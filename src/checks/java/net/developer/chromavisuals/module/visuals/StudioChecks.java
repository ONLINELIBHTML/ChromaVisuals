package net.developer.chromavisuals.module.visuals;

import net.developer.chromavisuals.client.gui.StudioBoard;

public final class StudioChecks {
    public static void main(String[] args) {
        LandingTracker tracker = new LandingTracker();
        assert tracker.sample(-20,true,false) == 0;
        assert tracker.sample(-18,false,false) == 0;
        assert tracker.sample(-19,false,false) == 0;
        assert tracker.sample(-23,true,false) == 5;
        assert tracker.sample(-23,true,false) == 0;
        tracker.sample(130,false,false);
        tracker.sample(-6,false,true);
        assert tracker.sample(-7,true,false) == 0;
        tracker.reset();
        assert tracker.sample(-40,true,false) == 0;
        for (int width : new int[]{170,250,317,318,359,360,480,540}) {
            StudioBoard b = new StudioBoard(width);
            int[] pixels = new int[17];
            for (int y=0;y<b.height();y++) {
                for (int x=0;x<width;x++) {
                    int id = b.hit(x,y);
                    if (id>=0) pixels[id]++;
                }
            }
            for (int area : pixels) assert area > 600;
            assert b.hit(-1,0)==-1;
            assert b.hit(width,0)==-1;
            assert b.hit(width/2,b.height())==-1;
        }
    }
}
