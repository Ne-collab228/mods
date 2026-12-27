package studio.hvoya.finder.logic;

/** Координаты блока без типов игры, чтобы логику можно было проверять отдельно. */
public record Pos(int x, int y, int z) {
    public double distance(double px, double py, double pz) {
        double dx = x + 0.5 - px, dy = y + 0.5 - py, dz = z + 0.5 - pz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Меньшая из двух половин: так у двойного сундука всегда один и тот же главный блок. */
    public static boolean before(Pos a, Pos b) {
        if (a.x != b.x) return a.x < b.x;
        if (a.y != b.y) return a.y < b.y;
        return a.z < b.z;
    }
}
