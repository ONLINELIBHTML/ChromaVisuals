package net.developer.chromavisuals.module.visuals;

/**
 * Рисует меч 32x32 по формулам. Меч лежит по диагонали (рукоять внизу слева),
 * для каждого пикселя считаем u (вдоль меча от навершия) и v (поперёк,
 * отрицательные значения смотрят на свет), по ним определяем деталь и тон.
 * Тон потом переводится в одну из 6 ступеней цвета, как в ручном пиксель-арте.
 */
public final class SwordArt {

    public static final int SIZE = 32;
    public static final String[] STYLES = {"Classic", "Katana", "Excalibur", "Short", "Crystal"};
    public static final String[] PALETTES = {"Material", "Black & Gold", "Neon", "Sunset", "Ice", "Blood", "Emerald", "Galaxy"};
    public static final String[] MATERIALS = {"wooden", "stone", "iron", "golden", "diamond", "netherite", "copper"};

    private static final int[] MAT_BASE = {0x9a6b3e, 0x9a9a9a, 0xd8dde3, 0xf8d548, 0x4fe0d6, 0x5a4f55, 0xe58a5c};
    private static final int[] MAT_DARK = {0x6b4826, 0x5e5e5e, 0x9c9c9c, 0xb8891c, 0x2a9c94, 0x2a2426, 0xa0512e};

    // клинок у рукояти, клинок у острия, гарда, рукоять, камень, кромка (-1 = нет)
    private static final int[][] PAL = {
            null,
            {0x2a2730, 0x3a3442, 0xf0c040, 0x221d24, 0xff4050, 0xffcf40},
            {0x8a2cff, 0x22e0ff, 0xd0d0ff, 0x2a1840, 0xff3cd0, -1},
            {0xff6a3d, 0xff3d9a, 0xffd166, 0x40202a, 0xfff0a0, -1},
            {0x8fd8ff, 0xe8faff, 0xb8c8ff, 0x2c3a5a, 0x6fe8ff, -1},
            {0x7a0a18, 0xd01c30, 0x2a2226, 0x1c1014, 0xff2040, -1},
            {0x0f9a48, 0x52f08a, 0xe8c050, 0x1c2a1e, 0x7dffb0, -1},
            {0x3a1a8a, 0xb04cff, 0x9090c0, 0x1a1430, 0x80f0ff, -1},
    };

    private static final int EMPTY = 0, BLADE = 1, GUARD = 2, GRIP = 3, POMMEL = 4, GEM = 5;
    private static final double SX = 1.5, SY = 30.5;
    private static final double SQ = Math.sqrt(0.5);

    private SwordArt() {
    }

    /** Результат: ARGB-пиксели построчно. */
    public static int[] render(int style, int palette, int mat, boolean tierPommel, boolean outline) {
        int[] p = PAL[palette];
        int b0, b1, guard, grip, gem, edge;
        if (p == null) {
            b0 = b1 = MAT_BASE[mat];
            guard = (mat == 2 || mat == 4 || mat == 5) ? 0xd4a640 : MAT_DARK[mat];
            grip = 0x4a2f1c;
            gem = 0x6ad0ff;
            edge = -1;
        } else {
            b0 = p[0];
            b1 = p[1];
            guard = p[2];
            grip = p[3];
            gem = p[4];
            edge = p[5];
        }
        int pommel = p != null && tierPommel ? MAT_BASE[mat] : guard;

        int[] out = new int[SIZE * SIZE];
        int[][] ramps = new int[SIZE * SIZE][];
        double[] res = new double[3];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = x + 0.5 - SX;
                double dy = y + 0.5 - SY;
                double u = (dx - dy) * SQ;
                double v = (dx + dy) * SQ;
                int part = shape(style, u, v, res);
                if (part == EMPTY) {
                    continue;
                }
                double s = res[0];
                int extra = (int) res[1];
                double t = clamp01((u - 12) / 28);
                int[] r;
                if (part == BLADE && extra == 2 && edge >= 0) {
                    r = ramp(edge);
                } else if (part == BLADE) {
                    r = ramp(mix(b0, b1, t));
                } else if (part == GUARD) {
                    r = ramp(guard);
                } else if (part == GRIP) {
                    r = ramp(grip);
                } else if (part == POMMEL) {
                    r = ramp(pommel);
                } else {
                    r = ramp(extra == 0 ? gem : mix(b0, b1, t));
                }
                ramps[y * SIZE + x] = r;
                out[y * SIZE + x] = 0xFF000000 | pick(r, s);
            }
        }
        if (outline) {
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    if (ramps[y * SIZE + x] != null) {
                        continue;
                    }
                    for (int[] d : dirs) {
                        int nx = x + d[0];
                        int ny = y + d[1];
                        if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && ramps[ny * SIZE + nx] != null) {
                            // обводка тёмным оттенком соседней детали, а не чистым чёрным
                            out[y * SIZE + x] = 0xFF000000 | mix(ramps[ny * SIZE + nx][0], 0x080410, 0.55);
                            break;
                        }
                    }
                }
            }
        }
        return out;
    }

    /** res[0] = тон 0..1, res[1] = 0 обычный пиксель, 1 камень цвета клинка, 2 кромка. */
    private static int shape(int style, double u, double v, double[] res) {
        res[1] = 0;
        switch (style) {
            case 1 -> { // Katana
                double c = -3.6 * Math.pow(Math.max(0, u - 12) / 28, 2);
                double vv = v - c;
                if (Math.abs(u - 1.6) <= 1.4 && Math.abs(v) <= 1.4) {
                    return set(res, POMMEL, 0.5 - 0.2 * v);
                }
                if (u >= 2.8 && u <= 11 && Math.abs(v) <= 1.3) {
                    boolean d1 = mod(u + v, 2.8) < 1.4;
                    boolean d2 = mod(u - v, 2.8) < 1.4;
                    return set(res, GRIP, (d1 != d2 ? 0.75 : 0.3) - 0.08 * v);
                }
                if (u >= 11 && u <= 12.8 && sq(Math.abs(v) / 3.4) + sq((u - 11.9) / 1.2) <= 1) {
                    return set(res, GUARD, 0.6 - 0.15 * v);
                }
                if (u > 12.8 && u <= 40) {
                    double w = 1.75;
                    double top = u < 36 ? w : w - (u - 36);
                    double bot = u < 38.5 ? -w : -w + (u - 38.5) * 1.6;
                    if (vv >= bot && vv <= top) {
                        if (vv < bot + 0.8) {
                            res[1] = 2;
                            return set(res, BLADE, 0.95);
                        }
                        double s = 0.5 - 0.15 * vv;
                        if (vv < -0.1 && Math.sin(u * 1.3) * 0.4 + 0.15 > vv) {
                            s = 0.82; // линия закалки
                        }
                        return set(res, BLADE, s + 0.08 * (u - 12) / 28);
                    }
                }
            }
            case 2 -> { // Excalibur
                if (sq(u - 1.8) + v * v <= 2.6 * 2.6) {
                    if (sq(u - 1.8) + v * v <= 1.0) {
                        return set(res, GEM, 0.7 - 0.3 * v);
                    }
                    return set(res, POMMEL, 0.55 - 0.2 * v);
                }
                if (u >= 4.2 && u <= 10.2 && Math.abs(v) <= 1.2) {
                    return set(res, GRIP, 0.4 - 0.2 * v + ((int) u % 2 == 0 ? 0.2 : 0));
                }
                if (u >= 10.2 && u <= 13.4) {
                    double up = 0.9 * Math.pow(Math.abs(v) / 7.6, 3) * 3;
                    if (Math.abs(v) <= 7.6 && u >= 10.2 + up && u <= 12.6 + up + (Math.abs(v) < 2 ? 0.6 : 0)) {
                        if (sq(u - 11.8) + v * v <= 1.6) {
                            return set(res, GEM, 0.75 - 0.3 * v - 0.2 * (u - 11.8));
                        }
                        return set(res, GUARD, 0.65 - 0.06 * v - 0.2 * (u - 11.6));
                    }
                }
                if (u > 12.6 && u <= 40.5) {
                    double w = u < 35 ? 3.3 - 0.6 * (u - 13) / 22 : 2.7 * (40.5 - u) / 5.5;
                    if (Math.abs(v) <= w) {
                        if (Math.abs(v) < 0.7 && u < 33) {
                            return set(res, GUARD, 0.5 - 0.2 * v);
                        }
                        double s = 0.55 - 0.18 * v;
                        if (Math.abs(v) > w - 0.8) {
                            s += v < 0 ? 0.33 : 0.1;
                            res[1] = 2;
                        }
                        return set(res, BLADE, s + 0.1 * (u - 12) / 28);
                    }
                }
            }
            case 3 -> { // Short
                if (Math.abs(u - 2) + Math.abs(v) <= 2.4) {
                    return set(res, POMMEL, 0.62 - 0.22 * v);
                }
                if (u >= 3.8 && u <= 9.5 && Math.abs(v) <= 1.3) {
                    return set(res, GRIP, 0.42 - 0.2 * v + ((int) u % 3 == 1 ? 0.16 : 0));
                }
                if (u >= 9.5 && u <= 12.2 && Math.abs(v) <= 5.0) {
                    return set(res, GUARD, 0.6 - 0.1 * v - 0.15 * (u - 10.8));
                }
                if (u > 12.2 && u <= 34) {
                    double w = u < 28 ? 3.4 : 3.4 * (34 - u) / 6;
                    if (Math.abs(v) <= w) {
                        double s = 0.56 - 0.15 * v;
                        if (Math.abs(v) > w - 0.85) {
                            s += v < 0 ? 0.3 : 0.1;
                            res[1] = 2;
                        }
                        if (v > -0.2 && v < 0.6 && u < 27) {
                            s -= 0.18;
                        }
                        return set(res, BLADE, s + 0.1 * (u - 12) / 22);
                    }
                }
            }
            case 4 -> { // Crystal
                if (Math.abs(u - 2) + Math.abs(v) <= 2.3) {
                    return set(res, GEM, 0.7 - 0.25 * v);
                }
                if (u >= 3.6 && u <= 10 && Math.abs(v) <= 1.2) {
                    return set(res, GRIP, 0.42 - 0.2 * v + ((int) u % 3 == 0 ? 0.15 : 0));
                }
                if (u >= 10 && u <= 12.5 && Math.abs(v) <= 4.6 - Math.abs(u - 11.2) * 0.8) {
                    return set(res, GUARD, 0.6 - 0.1 * v);
                }
                if (u > 12.5 && u <= 41) {
                    double w = 3.0 * (1 - Math.pow((u - 12.5) / 28.5, 1.6)) + 0.4;
                    if (Math.abs(v) <= w) {
                        int seg = (int) ((u - 12.5) / 4.5);
                        double s = (v < 0 ? 0.78 : 0.38) + (seg % 2 == 0 ? 0.14 : -0.12);
                        if (Math.abs(v) > w - 0.7) {
                            s += 0.25;
                        }
                        res[1] = 1;
                        return set(res, GEM, s + 0.1 * (u - 12) / 28);
                    }
                }
            }
            default -> { // Classic
                if (Math.abs(u - 1.8) + Math.abs(v) * 1.1 <= 2.3) {
                    return set(res, POMMEL, 0.6 - 0.25 * v - 0.1 * (u - 1.8));
                }
                if (u >= 3.5 && u <= 10 && Math.abs(v) <= 1.25) {
                    return set(res, GRIP, 0.45 - 0.2 * v + ((int) u % 3 == 0 ? 0.15 : 0));
                }
                if (u >= 10 && u <= 12.6) {
                    double half = 6.2 - 0.6 * Math.abs(u - 11.3);
                    if (Math.abs(v) <= half) {
                        return set(res, GUARD, 0.62 - 0.08 * v - 0.125 * (u - 11.3));
                    }
                }
                if (u > 12.6 && u <= 40.5) {
                    double w = u < 33 ? 2.7 : 2.7 * (40.5 - u) / 7.5;
                    if (Math.abs(v) <= w) {
                        boolean e = Math.abs(v) > w - 0.75;
                        double s = 0.55 - 0.16 * v;
                        if (Math.abs(v) < 0.55 && u < 31) {
                            s -= 0.22; // дол
                        }
                        if (e) {
                            s += v < 0 ? 0.32 : 0.12;
                            res[1] = 2;
                        }
                        return set(res, BLADE, s + 0.12 * (u - 12) / 28);
                    }
                }
            }
        }
        return EMPTY;
    }

    private static int set(double[] res, int part, double s) {
        res[0] = s;
        return part;
    }

    private static double sq(double a) {
        return a * a;
    }

    private static double mod(double a, double m) {
        double r = a % m;
        return r < 0 ? r + m : r;
    }

    private static double clamp01(double a) {
        return a < 0 ? 0 : a > 1 ? 1 : a;
    }

    private static int pick(int[] ramp, double s) {
        double c = Math.max(0, Math.min(0.999, s));
        return ramp[(int) (c * ramp.length)];
    }

    /** 6 ступеней от тени к блику: тени холоднее, блики теплее. */
    private static int[] ramp(int base) {
        int br = (base >> 16) & 255;
        int bg = (base >> 8) & 255;
        int bb = base & 255;
        double lum = (0.3 * br + 0.59 * bg + 0.11 * bb) / 255.0;
        int dark = mix(base, 0x140c28, 0.72);
        int light = mix(base, 0xfffaeb, 0.3 + 0.45 * Math.min(1, lum * 1.6));
        int[] out = new int[6];
        for (int i = 0; i < 6; i++) {
            double t = i / 5.0;
            out[i] = t < 0.5 ? mix(dark, base, t * 2) : mix(base, light, (t - 0.5) * 2);
        }
        return out;
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
