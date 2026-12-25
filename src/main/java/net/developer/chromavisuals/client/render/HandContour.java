package net.developer.chromavisuals.client.render;

import java.util.Arrays;

/** Merge straight exposed silhouette edges on a rectangular occupancy grid. */
final class HandContour {
    static final int TOP=1,BOTTOM=2,LEFT=3,RIGHT=4;
    private HandContour() {}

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


    static short[] runs(boolean[] solid,int cols,int rows) {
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
        return Arrays.copyOf(runs,k);
    }
}
