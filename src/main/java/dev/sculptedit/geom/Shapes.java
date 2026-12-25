package dev.sculptedit.geom;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Генераторы фигур. Возвращают набор блоков и ничего не знают о Minecraft. */
public final class Shapes {
    private Shapes() {
    }

    public record Pos(int x, int y, int z) {
    }

    /** Шар с центром в точке; радиус 0 даёт один блок. */
    public static void ball(Set<Pos> out, Vec c, double radius) {
        int cx = (int) Math.round(c.x()), cy = (int) Math.round(c.y()), cz = (int) Math.round(c.z());
        out.add(new Pos(cx, cy, cz));
        if (radius < 0.5) {
            return;
        }
        int r = (int) Math.ceil(radius);
        double limit = (radius + 0.25) * (radius + 0.25);
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= limit) {
                        out.add(new Pos(cx + dx, cy + dy, cz + dz));
                    }
                }
            }
        }
    }

    /** Труба вдоль ломаной, радиус плавно меняется от начала к концу. */
    public static Set<Pos> tube(List<Vec> path, double startRadius, double endRadius) {
        Set<Pos> out = new LinkedHashSet<>();
        if (path.isEmpty()) {
            return out;
        }
        double total = length(path);
        double walked = 0;
        ball(out, path.get(0), startRadius);
        for (int i = 1; i < path.size(); i++) {
            Vec a = path.get(i - 1), b = path.get(i);
            double segment = b.sub(a).length();
            int steps = Math.max(1, (int) Math.ceil(segment * 2));
            for (int s = 1; s <= steps; s++) {
                double f = (double) s / steps;
                double t = total == 0 ? 0 : (walked + segment * f) / total;
                ball(out, a.add(b.sub(a).mul(f)), startRadius + (endRadius - startRadius) * t);
            }
            walked += segment;
        }
        return out;
    }

    public static double length(List<Vec> path) {
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += path.get(i).sub(path.get(i - 1)).length();
        }
        return total;
    }

    /** Сплайн Катмулла-Рома: кривая проходит через все заданные точки. */
    public static List<Vec> spline(List<Vec> points) {
        List<Vec> out = new ArrayList<>();
        if (points.size() < 2) {
            out.addAll(points);
            return out;
        }
        out.add(points.get(0));
        for (int i = 0; i < points.size() - 1; i++) {
            Vec p0 = points.get(Math.max(0, i - 1));
            Vec p1 = points.get(i);
            Vec p2 = points.get(i + 1);
            Vec p3 = points.get(Math.min(points.size() - 1, i + 2));
            int steps = Math.max(2, (int) Math.ceil(p2.sub(p1).length()));
            for (int s = 1; s <= steps; s++) {
                double t = (double) s / steps, t2 = t * t, t3 = t2 * t;
                out.add(p1.mul(2)
                        .add(p2.sub(p0).mul(t))
                        .add(p0.mul(2).sub(p1.mul(5)).add(p2.mul(4)).sub(p3).mul(t2))
                        .add(p1.mul(3).sub(p0).sub(p2.mul(3)).add(p3).mul(t3))
                        .mul(0.5));
            }
        }
        return out;
    }

    /** Провисающая верёвка между двумя точками; sag - провис в середине в блоках. */
    public static List<Vec> rope(Vec a, Vec b, double sag) {
        int steps = Math.max(2, (int) Math.ceil(b.sub(a).length() + Math.abs(sag)));
        List<Vec> out = new ArrayList<>();
        for (int s = 0; s <= steps; s++) {
            double t = (double) s / steps;
            Vec p = a.add(b.sub(a).mul(t));
            out.add(new Vec(p.x(), p.y() - sag * 4 * t * (1 - t), p.z()));
        }
        return out;
    }

    /** Шип: конус от основания в заданном направлении, сужается в точку. */
    public static Set<Pos> spike(Vec base, Vec direction, double length, double radius) {
        return tube(List.of(base, base.add(direction.normalize().mul(length))), radius, 0);
    }

    /** Пучок шипов из одной точки; lift от 0 (во все стороны) до 1 (только вверх). */
    public static Set<Pos> burst(Vec center, int count, double length, double radius, double lift, Random random) {
        Set<Pos> out = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) {
            Vec dir = new Vec(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
            dir = dir.mul(1 - lift).add(Vec.UP.mul(lift)).normalize();
            double len = length * (0.6 + random.nextDouble() * 0.4);
            out.addAll(spike(center, dir, len, radius));
        }
        return out;
    }

    /** Валун: сфера, искажённая шумом. roughness от 0 до 1. */
    public static Set<Pos> boulder(Vec c, double radius, double roughness, long seed) {
        Set<Pos> out = new LinkedHashSet<>();
        int r = (int) Math.ceil(radius * (1 + roughness));
        int cx = (int) Math.round(c.x()), cy = (int) Math.round(c.y()), cz = (int) Math.round(c.z());
        double scale = Math.max(1.5, radius * 0.7);
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    double noise = Noise.value(dx / scale, dy / scale, dz / scale, seed);
                    if (dist <= radius * (1 + roughness * (noise * 2 - 1)) + 0.25) {
                        out.add(new Pos(cx + dx, cy + dy, cz + dz));
                    }
                }
            }
        }
        return out;
    }
}
