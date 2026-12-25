package net.developer.chromavisuals.module.visuals;

/**
 * Рисует меч 32x32 по формулам. Меч лежит по диагонали (рукоять внизу слева),
 * для каждого пикселя считаем u (вдоль меча от навершия) и v (поперёк,
 * отрицательные значения смотрят на свет), по ним определяем деталь и тон.
 * Тон потом переводится в одну из 6 ступеней цвета, как в ручном пиксель-арте.
 */
public final class SwordArt {

    public static final int SIZE = 32;
    public static final String[] STYLES = {"Katana", "Night Katana", "Reaver", "Classic", "Excalibur", "Short", "Crystal", "Fang"};
    /** Порядок в меню -> номер формы внутри shape(). */
    private static final int[] ORDER = {1, 7, 5, 0, 2, 3, 4, 6};

    /** Номер из списка STYLES в номер формы для render(). */
    public static int styleId(int menuIndex) {
        return ORDER[Math.max(0, Math.min(ORDER.length - 1, menuIndex))];
    }
    public static final String[] PALETTES = {"Material", "Black & Gold", "Neon", "Sunset", "Ice", "Blood", "Emerald", "Galaxy", "Gold", "Ender", "Black", "White"};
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
            {0xc8901a, 0xffd84a, 0xffcf40, 0x3a2a10, 0xff5030, -1},
            {0x1c0f30, 0x3a1d66, 0xb45cff, 0x140a22, 0xe09cff, 0xc77dff},
            {0x121214, 0x1c1c20, 0x2c2c32, 0x0c0c0e, 0x40404a, 0x4c4c58},
            {0xdfe4ea, 0xffffff, 0xe6e9ee, 0xb4b8c2, 0xffffff, 0xffffff},
    };

    private static final int EMPTY = 0, BLADE = 1, GUARD = 2, GRIP = 3, POMMEL = 4, GEM = 5, LIGHT = 6;
    private static final double SX = 1.5, SY = 30.5;
    private static final double SQ = Math.sqrt(0.5);

    private SwordArt() {
    }

    /** Результат: ARGB-пиксели построчно. */
    public static int[] render(int style, int palette, int mat, boolean tierPommel, boolean outline) {
        return render(style, palette, mat, tierPommel, outline, true);
    }

    public static int[] render(int style, int palette, int mat, boolean tierPommel, boolean outline, boolean ribbon) {
        return render(style, palette, mat, tierPommel, outline, ribbon, SIZE);
    }

    /** n - сторона текстуры (16, 32, 64...). Формы заданы в сетке 32x32 и просто пересчитываются. */
    public static int[] render(int style, int palette, int mat, boolean tierPommel, boolean outline, boolean ribbon, int n) {
        style = Math.max(0, Math.min(STYLES.length - 1, style));
        palette = Math.max(0, Math.min(PALETTES.length - 1, palette));
        mat = Math.max(0, Math.min(MATERIALS.length - 1, mat));
        n = Math.max(16, Math.min(128, n));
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
        int lightCol = 0xece8de;
        if (style == 1 && p == null) {
            // катана в цветах материала: светлое лезвие и ромбы рукояти того же оттенка
            edge = mix(MAT_BASE[mat], 0xffffff, 0.55);
            lightCol = MAT_BASE[mat];
            grip = 0x2e2c32;
        }
        if (style == 7) {
            // ночная катана: чёрный клинок, светлые кромки, камни вдоль клинка
            edge = edge >= 0 ? edge : p == null ? 0xf2f2f4 : mix(b1, 0xffffff, 0.55);
            if (p == null) {
                gem = mat == 4 ? 0x3fd8e0 : mat == 3 ? 0xffb020 : 0x8a34e0;
            }
            grip = p == null ? 0x8a6a30 : guard;
            pommel = p != null && tierPommel ? MAT_BASE[mat] : 0x1e1c22;
            b0 = 0x141218;
            b1 = 0x1e1b24;
        }
        if (style == 5 || style == 6) {
            // тёмный клинок с цветной кромкой: цвет палитры уходит в кромку, гарду и навершие
            int accent = edge >= 0 ? edge : p == null ? MAT_BASE[mat] : (palette == 5 ? b1 : mix(b0, b1, 0.6));
            if (p == null && (mat == 5 || mat == 1)) {
                accent = mat == 5 ? 0xb04050 : 0xb8b8c0;
            }
            edge = accent;
            guard = accent;
            pommel = p != null && tierPommel ? MAT_BASE[mat] : accent;
            b0 = 0x2c2b31;
            b1 = 0x3c3b42;
            grip = 0x1c1b20;
            if (palette == 9) { // Ender: фиолетово-чёрный клинок
                b0 = 0x1a0e2c;
                b1 = 0x2c1650;
            } else if (palette == 10) { // Black: весь меч чёрный, кромка графитовая
                b0 = 0x101012;
                b1 = 0x17171a;
                grip = 0x0a0a0c;
            } else if (palette == 11) { // White: весь меч белый
                b0 = 0xc4c9d2;
                b1 = 0xdde2e8;
                grip = 0xa8adb6;
            }
        }

        int[] out = new int[n * n];
        int[][] ramps = new int[n * n][];
        double[] res = new double[3];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double dx = (x + 0.5) * 32.0 / n - SX;
                double dy = (y + 0.5) * 32.0 / n - SY;
                double u = (dx - dy) * SQ;
                double v = (dx + dy) * SQ;
                int part = shape(style, u, v, res, ribbon);
                if (part == EMPTY) {
                    continue;
                }
                double s = res[0];
                int extra = (int) res[1];
                double t = clamp01((u - 12) / 28);
                int[] r;
                if (part == LIGHT) {
                    r = ramp(lightCol);
                } else if (part == BLADE && extra == 3) {
                    r = ramp(edge >= 0 ? edge : 0xe4ecf2);
                } else if (part == BLADE && extra == 2 && edge >= 0) {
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
                ramps[y * n + x] = r;
                out[y * n + x] = 0xFF000000 | pick(r, s);
            }
        }
        if (outline) {
            int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (ramps[y * n + x] != null) {
                        continue;
                    }
                    for (int[] d : dirs) {
                        int nx = x + d[0];
                        int ny = y + d[1];
                        if (nx >= 0 && ny >= 0 && nx < n && ny < n && ramps[ny * n + nx] != null) {
                            // обводка тёмным оттенком соседней детали, а не чистым чёрным
                            out[y * n + x] = 0xFF000000 | mix(ramps[ny * n + nx][0], 0x080410, 0.55);
                            break;
                        }
                    }
                }
            }
        }
        return out;
    }

    /** res[0] = тон 0..1, res[1] = 0 обычный пиксель, 1 камень цвета клинка, 2 кромка. */
    private static int shape(int style, double u, double v, double[] res, boolean ribbon) {
        res[1] = 0;
        switch (style) {
            case 1 -> { // Katana: длинная, тонкая, обух цветной, лезвие светлое
                if (u >= -0.4 && u <= 1.9 && Math.abs(v) <= 1.75) {
                    return set(res, LIGHT, 0.55 - 0.15 * v);
                }
                if (u > 1.9 && u <= 11.8 && Math.abs(v) <= 1.6) {
                    // обмотка рукояти: светлые ромбы в просветах шнура
                    double k = mod(u - 1.9, 2.8);
                    if (Math.abs(k - 1.4) + Math.abs(v) * 0.9 < 1.05) {
                        return set(res, LIGHT, 0.6 - 0.1 * v);
                    }
                    return set(res, GRIP, (Math.abs(v) > 1.05 ? 0.3 : 0.55) - 0.1 * v);
                }
                if (u > 11.8 && u <= 13.8 && Math.abs(v) <= 3.9) {
                    return set(res, GUARD, 0.62 - 0.08 * v);
                }
                if (u > 13.8 && u <= 14.8 && Math.abs(v) <= 1.4) {
                    return set(res, POMMEL, 0.7 - 0.2 * v);
                }
                if (u > 14.6 && u <= 41.5) {
                    double t = (u - 14.6) / 27;
                    double vv = v + 1.1 * t * t;
                    double w = 1.3;
                    double top = w;
                    double bot = u < 38.5 ? -w : -w + (u - 38.5) * 0.9;
                    if (u > 40.2) {
                        top = w - (u - 40.2) * 1.6;
                    }
                    boolean inBlade = vv >= bot && vv <= top;
                    if (ribbon && u < 29 && Math.abs(vv) <= 1.95) {
                        double ph = mod(u + vv * 1.2, 4.0);
                        if (ph < 1.15 && (inBlade || Math.abs(vv) > 1.3)) {
                            return set(res, GEM, ph < 0.6 ? 0.72 : 0.45);
                        }
                    }
                    if (inBlade) {
                        if (vv < -0.05) {
                            res[1] = 3;
                            return set(res, BLADE, vv < bot + 0.6 ? 0.85 : 0.68);
                        }
                        return set(res, BLADE, 0.5 + 0.1 * t - 0.08 * vv);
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
            case 5 -> { // Reaver: широкий тёмный клинок, кромка с одной стороны, загнутая гарда
                if (Math.abs(u - 2.0) + Math.abs(v) <= 2.2) {
                    return set(res, POMMEL, 0.6 - 0.25 * v);
                }
                if (u > 3.6 && u <= 10 && Math.abs(v) <= 1.2) {
                    return set(res, GRIP, ((int) Math.floor(u * 0.8) % 2 == 0 ? 0.25 : 0.55) - 0.05 * v);
                }
                if (u > 10 && u <= 12.4 && Math.abs(v) <= 4.6) {
                    return set(res, GUARD, 0.62 - 0.1 * v - 0.1 * (u - 11));
                }
                if (u > 12.4 && u <= 16 && v >= -4.6 && v <= -3.1 + (u - 12.4) * 0.15) {
                    return set(res, GUARD, 0.75 - 0.1 * (u - 12.4));
                }
                if (u > 12.4 && u <= 39.5) {
                    double t = Math.min(1, (u - 12.4) / 23);
                    double we = 1.3 + 3.2 * Math.pow(t, 1.4);
                    double wb = u < 35.5 ? 1.3 : 1.3 - (u - 35.5) * 1.6;
                    if (v >= -we && v <= wb) {
                        if (v < -we + 0.95) {
                            res[1] = 2;
                            return set(res, BLADE, v < -we + 0.45 ? 0.9 : 0.68);
                        }
                        double k = (v + we) / (we + wb);
                        int dither = (int) Math.floor(u + v) & 1;
                        return set(res, BLADE, 0.18 + 0.45 * k + (dither == 0 ? 0.07 : -0.03));
                    }
                }
            }
            case 6 -> { // Fang: прямой тёмный клинок, цветные кромки с двух сторон
                if (Math.abs(u - 2.0) + Math.abs(v) <= 2.2) {
                    return set(res, POMMEL, 0.6 - 0.25 * v);
                }
                if (u > 3.6 && u <= 10 && Math.abs(v) <= 1.2) {
                    return set(res, GRIP, ((int) Math.floor(u * 0.8) % 2 == 0 ? 0.25 : 0.55) - 0.05 * v);
                }
                if (u > 10 && u <= 12.4) {
                    double half = 5.2 - 0.8 * Math.abs(u - 11.2);
                    if (Math.abs(v) <= half) {
                        return set(res, GUARD, 0.62 - 0.1 * v);
                    }
                }
                if (u > 12.4 && u <= 40.5) {
                    double w = u < 33 ? 2.6 : 2.6 * (40.5 - u) / 7.5;
                    if (Math.abs(v) <= w) {
                        if (Math.abs(v) > w - 0.85) {
                            res[1] = 2;
                            return set(res, BLADE, v < 0 ? 0.88 : 0.62);
                        }
                        int dither = (int) Math.floor(u + v) & 1;
                        return set(res, BLADE, 0.42 - 0.12 * v + (dither == 0 ? 0.06 : -0.04));
                    }
                }
            }
            case 7 -> { // Night Katana
                if (sq(u - 2.2) + v * v <= 2.5 * 2.5) {
                    if (sq(u - 2.2) + v * v <= 1.2) {
                        return set(res, GEM, 0.7 - 0.25 * v);
                    }
                    return set(res, POMMEL, 0.5 - 0.15 * v);
                }
                if (u > 4.4 && u <= 10.5 && Math.abs(v) <= 1.3) {
                    return set(res, GRIP, ((int) Math.floor(u * 1.2) % 2 == 0 ? 0.42 : 0.68) - 0.1 * v);
                }
                if (u > 10.5 && u <= 11.9 && Math.abs(v) <= 2.3) {
                    return set(res, POMMEL, 0.45 - 0.1 * v);
                }
                if (u > 11.9 && u <= 41.2) {
                    double t = (u - 11.9) / 29.3;
                    double vv = v + 3.2 * t * t;
                    double w = 2.6;
                    double top = u < 36 ? w : w - (u - 36) * 0.95;
                    double bot = u < 39 ? -w : -w + (u - 39) * 1.8;
                    if (vv >= bot && vv <= top) {
                        if (vv < bot + 0.6 || vv > top - 0.6) {
                            res[1] = 3;
                            return set(res, BLADE, vv < 0 ? 0.9 : 0.72);
                        }
                        if (sq(mod(u - 15, 6.0) - 0.8) + vv * vv < 0.62 && u < 37) {
                            return set(res, GEM, 0.62);
                        }
                        return set(res, BLADE, 0.45 - 0.08 * vv);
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
