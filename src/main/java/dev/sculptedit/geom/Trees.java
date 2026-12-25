package dev.sculptedit.geom;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Генератор деревьев. Основание ствола в точке (0, 0, 0). */
public final class Trees {
    private Trees() {
    }

    public static final List<String> STYLES = List.of("oak", "cherry", "willow", "spruce");

    /** trunk - низ ствола и корни, branches - верх и ветки, leaves - крона. */
    public record Tree(Set<Shapes.Pos> trunk, Set<Shapes.Pos> branches, Set<Shapes.Pos> leaves) {
    }

    public static Tree grow(String style, int height, long seed) {
        Tree tree = new Tree(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
        Random random = new Random(seed);
        if (style.equals("spruce")) {
            spruce(tree, height, random, seed);
        } else {
            broadleaf(tree, style, height, random, seed);
        }
        tree.branches().removeAll(tree.trunk());
        tree.leaves().removeAll(tree.trunk());
        tree.leaves().removeAll(tree.branches());
        return tree;
    }

    /** Наклоняет дерево: верхушка смещается в сторону toward на height * tan(угла), основание на месте. */
    public static Tree lean(Tree tree, Vec toward, double degrees, int height) {
        Vec flat = new Vec(toward.x(), 0, toward.z());
        if (degrees == 0 || flat.length() < 1e-6) {
            return tree;
        }
        Vec shift = flat.normalize().mul(height * Math.tan(Math.toRadians(degrees)));
        Set<Shapes.Pos> wood = new LinkedHashSet<>(tree.trunk());
        wood.addAll(tree.branches());
        Set<Shapes.Pos> trunk = bend(tree.trunk(), shift, height);
        Set<Shapes.Pos> branches = bend(tree.branches(), shift, height);
        // Тонкие ветки могли разорваться при сдвиге - заполняем такие разрывы.
        for (Shapes.Pos p : wood) {
            for (int i = 0; i < 27; i++) {
                Shapes.Pos n = new Shapes.Pos(p.x() + i % 3 - 1, p.y() + i / 3 % 3 - 1, p.z() + i / 9 - 1);
                if (!wood.contains(n)) {
                    continue;
                }
                Shapes.Pos a = move(p, shift, height), b = move(n, shift, height);
                if (Math.abs(a.x() - b.x()) > 1 || Math.abs(a.z() - b.z()) > 1) {
                    branches.add(new Shapes.Pos((a.x() + b.x()) / 2, a.y(), (a.z() + b.z()) / 2));
                }
            }
        }
        branches.removeAll(trunk);
        Set<Shapes.Pos> leaves = bend(tree.leaves(), shift, height);
        leaves.removeAll(trunk);
        leaves.removeAll(branches);
        return new Tree(trunk, branches, leaves);
    }

    private static Set<Shapes.Pos> bend(Set<Shapes.Pos> blocks, Vec shift, int height) {
        Set<Shapes.Pos> out = new LinkedHashSet<>();
        for (Shapes.Pos p : blocks) {
            out.add(move(p, shift, height));
        }
        return out;
    }

    private static Shapes.Pos move(Shapes.Pos p, Vec shift, int height) {
        // Степень 1.5 даёт плавный изгиб: внизу ствол почти прямой.
        double f = Math.pow(Math.max(0, Math.min(1, (double) p.y() / height)), 1.5);
        return new Shapes.Pos(p.x() + (int) Math.round(shift.x() * f), p.y(),
                p.z() + (int) Math.round(shift.z() * f));
    }

    private static void broadleaf(Tree tree, String style, int h, Random random, long seed) {
        double thickness = Math.max(0.9, h / 13.0);
        double turn = random.nextDouble() * Math.PI * 2;
        Vec side = new Vec(Math.cos(turn), 0, Math.sin(turn));
        double forkHeight = h * (style.equals("willow") ? 0.42 : 0.36);
        Vec fork = new Vec(0, forkHeight, 0).add(side.mul(h * 0.02));
        List<Vec> trunk = Shapes.spline(List.of(
                new Vec(0, 0, 0),
                new Vec(0, forkHeight * 0.5, 0).add(side.mul(-h * 0.04)),
                fork));
        tree.trunk().addAll(Shapes.tube(trunk, thickness * 1.25, thickness * 0.8));
        roots(tree, h, thickness, random);

        boolean cherry = style.equals("cherry");
        int limbs = cherry ? 4 : 3;
        for (int i = 0; i < limbs; i++) {
            double angle = turn + Math.PI * 2 * i / limbs + (random.nextDouble() - 0.5) * 0.7;
            Vec out = new Vec(Math.cos(angle), 0, Math.sin(angle));
            // Первая ветка самая высокая - крона получается несимметричной, как у живого дерева.
            double top = i == 0 ? 0.82 : 0.60 + random.nextDouble() * 0.12;
            double reach = h * (i == 0 ? 0.22 : 0.34 + random.nextDouble() * 0.08);
            Vec end = out.mul(reach).add(new Vec(0, h * top, 0));
            Vec bend = out.mul(reach * 0.35).add(new Vec(0, forkHeight + (end.y() - forkHeight) * 0.55, 0));
            List<Vec> limb = Shapes.spline(List.of(fork, bend, end));
            tree.branches().addAll(Shapes.tube(limb, thickness * 0.7, 0));

            // Боковая веточка.
            Vec across = new Vec(-out.z(), 0, out.x()).mul(random.nextBoolean() ? 1 : -1);
            Vec twig = bend.add(across.mul(h * 0.18)).add(out.mul(h * 0.08)).add(new Vec(0, h * 0.14, 0));
            tree.branches().addAll(Shapes.tube(List.of(bend, twig), thickness * 0.35, 0));

            double wide = h * (cherry ? 0.22 : 0.25);
            double tall = h * (cherry ? 0.16 : 0.15);
            foliage(tree.leaves(), end.add(Vec.UP), wide, tall, seed + i);
            foliage(tree.leaves(), twig.add(Vec.UP), wide * 0.7, tall * 0.8, seed + 20 + i);
        }
        foliage(tree.leaves(), new Vec(0, h * 0.84, 0), h * 0.25, h * 0.16, seed + 50);

        if (style.equals("willow")) {
            hang(tree, 0.45, (int) (h * 0.45), random);
        } else if (cherry) {
            hang(tree, 0.14, Math.max(2, h / 7), random);
        }
    }

    private static void roots(Tree tree, int h, double thickness, Random random) {
        int count = 5 + random.nextInt(2);
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count + random.nextDouble() * 0.6;
            Vec out = new Vec(Math.cos(angle), 0, Math.sin(angle));
            double reach = thickness + h * (0.08 + random.nextDouble() * 0.07);
            tree.trunk().addAll(Shapes.tube(Shapes.spline(List.of(
                    new Vec(0, h * 0.13, 0),
                    out.mul(reach * 0.55).add(new Vec(0, 0.8, 0)),
                    out.mul(reach))), thickness * 0.6, 0));
        }
    }

    /** Облако листвы: выпуклый верх, плоский низ, рваный край. */
    private static void foliage(Set<Shapes.Pos> out, Vec c, double wide, double tall, long seed) {
        int cx = (int) Math.round(c.x()), cy = (int) Math.round(c.y()), cz = (int) Math.round(c.z());
        int r = (int) Math.ceil(wide * 1.4);
        int up = (int) Math.ceil(tall * 1.4);
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -up; dy <= up; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    double vertical = dy < 0 ? tall * 0.5 : tall;
                    double d = Math.sqrt((dx * dx + dz * dz) / (wide * wide) + dy * dy / (vertical * vertical));
                    int x = cx + dx, y = cy + dy, z = cz + dz;
                    double ragged = (Noise.value(x / 2.5, y / 2.0, z / 2.5, seed) - 0.5) * 0.75;
                    boolean hole = d > 0.65 && Noise.hash(x, y, z, seed) < 0.13;
                    if (d <= 1 + ragged && !hole) {
                        out.add(new Shapes.Pos(x, y, z));
                    }
                }
            }
        }
    }

    /** Свисающие пряди из нижней стороны кроны. */
    private static void hang(Tree tree, double chance, int maxLength, Random random) {
        List<Shapes.Pos> bottoms = new ArrayList<>();
        for (Shapes.Pos p : tree.leaves()) {
            if (!tree.leaves().contains(new Shapes.Pos(p.x(), p.y() - 1, p.z()))) {
                bottoms.add(p);
            }
        }
        for (Shapes.Pos p : bottoms) {
            if (random.nextDouble() >= chance) {
                continue;
            }
            int length = 1 + random.nextInt(Math.max(1, maxLength));
            for (int i = 1; i <= length && p.y() - i > 2; i++) {
                tree.leaves().add(new Shapes.Pos(p.x(), p.y() - i, p.z()));
            }
        }
    }

    private static void spruce(Tree tree, int h, Random random, long seed) {
        double thickness = Math.max(0.6, h / 18.0);
        tree.trunk().addAll(Shapes.tube(List.of(new Vec(0, 0, 0), new Vec(0, h * 0.4, 0)), thickness * 1.2, thickness));
        tree.branches().addAll(Shapes.tube(List.of(new Vec(0, h * 0.4, 0), new Vec(0, h - 2, 0)), thickness, 0));
        roots(tree, h, thickness, random);
        int start = Math.max(3, (int) (h * 0.22));
        for (int y = start; y < h; y++) {
            double left = (double) (h - y) / (h - start);
            // Каждый третий слой широкий - получаются ярусы.
            double tier = (y - start) % 3 == 0 ? 1.0 : (y - start) % 3 == 1 ? 0.72 : 0.45;
            double radius = 0.8 + h * 0.27 * left * tier;
            int r = (int) Math.ceil(radius + 1);
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    double jitter = (Noise.hash(x, y, z, seed) - 0.5) * 1.2;
                    if (Math.sqrt(x * x + z * z) <= radius + jitter) {
                        tree.leaves().add(new Shapes.Pos(x, y, z));
                    }
                }
            }
        }
        tree.leaves().add(new Shapes.Pos(0, h, 0));
        tree.leaves().add(new Shapes.Pos(0, h + 1, 0));
    }
}
