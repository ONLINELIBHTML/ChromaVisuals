package net.developer.chromavisuals.waypoint;

public class Waypoint {

    public String name;
    public double x;
    public double y;
    public double z;
    /** Идентификатор измерения, например "minecraft:overworld". */
    public String dimension;
    public int colorR;
    public int colorG;
    public int colorB;
    public boolean enabled = true;
    public boolean isDeathWaypoint = false;
    /** Точка, выбранная для верхней направляющей плашки. Одновременно выбрана максимум одна. */
    public boolean tracked = false;

    public Waypoint() {
    }

    public Waypoint(String name, double x, double y, double z, String dimension, int colorR, int colorG, int colorB) {
        this.name = name;
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension;
        this.colorR = colorR;
        this.colorG = colorG;
        this.colorB = colorB;
    }

    public int argb() {
        return 0xFF000000 | ((colorR & 0xFF) << 16) | ((colorG & 0xFF) << 8) | (colorB & 0xFF);
    }
}