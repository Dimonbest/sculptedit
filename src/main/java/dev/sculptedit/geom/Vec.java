package dev.sculptedit.geom;

/** Точка или вектор в пространстве. */
public record Vec(double x, double y, double z) {
    public static final Vec UP = new Vec(0, 1, 0);

    public Vec add(Vec o) { return new Vec(x + o.x, y + o.y, z + o.z); }
    public Vec sub(Vec o) { return new Vec(x - o.x, y - o.y, z - o.z); }
    public Vec mul(double k) { return new Vec(x * k, y * k, z * k); }
    public double length() { return Math.sqrt(x * x + y * y + z * z); }

    public Vec normalize() {
        double len = length();
        return len < 1e-9 ? UP : mul(1 / len);
    }
}
