package dev.sculptedit.geom;

/** Детерминированные шумы: один и тот же seed даёт один и тот же рисунок. */
public final class Noise {
    private Noise() {
    }

    /** Псевдослучайное число [0, 1) для целой ячейки. */
    public static double hash(int x, int y, int z, long seed) {
        long h = seed;
        h = mix(h ^ (x * 0x9E3779B97F4A7C15L));
        h = mix(h ^ (y * 0xC2B2AE3D27D4EB4FL));
        h = mix(h ^ (z * 0x165667B19E3779F9L));
        return (h >>> 11) * 0x1.0p-53;
    }

    private static long mix(long v) {
        v = (v ^ (v >>> 30)) * 0xBF58476D1CE4E5B9L;
        v = (v ^ (v >>> 27)) * 0x94D049BB133111EBL;
        return v ^ (v >>> 31);
    }

    /** Плавный шум [0, 1). */
    public static double value(double x, double y, double z, long seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        double tx = smooth(x - x0), ty = smooth(y - y0), tz = smooth(z - z0);
        double[] c = new double[8];
        for (int i = 0; i < 8; i++) {
            c[i] = hash(x0 + (i & 1), y0 + ((i >> 1) & 1), z0 + (i >> 2), seed);
        }
        double a = lerp(lerp(c[0], c[1], tx), lerp(c[2], c[3], tx), ty);
        double b = lerp(lerp(c[4], c[5], tx), lerp(c[6], c[7], tx), ty);
        return lerp(a, b, tz);
    }

    /** Результат ячеистого шума: расстояния до двух ближайших центров и номер ближайшей ячейки. */
    public record Cell(double first, double second, double id) {
    }

    public static Cell cell(double x, double y, double z, long seed) {
        int cx = (int) Math.floor(x), cy = (int) Math.floor(y), cz = (int) Math.floor(z);
        double first = Double.MAX_VALUE, second = Double.MAX_VALUE, id = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int ix = cx + dx, iy = cy + dy, iz = cz + dz;
                    double px = ix + hash(ix, iy, iz, seed + 1) - x;
                    double py = iy + hash(ix, iy, iz, seed + 2) - y;
                    double pz = iz + hash(ix, iy, iz, seed + 3) - z;
                    double d = Math.sqrt(px * px + py * py + pz * pz);
                    if (d < first) {
                        second = first;
                        first = d;
                        id = hash(ix, iy, iz, seed + 4);
                    } else if (d < second) {
                        second = d;
                    }
                }
            }
        }
        return new Cell(first, second, id);
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
