package studio.hvoya.hud.logic;

/** Прочность: остаток, цвет и порог предупреждения. */
public final class Wear {
    private Wear() {
    }

    public static int left(int max, int damage) {
        return Math.max(0, max - damage);
    }

    /** Остаток в процентах не больше порога. */
    public static boolean isLow(int max, int damage, int percent) {
        return max > 0 && left(max, damage) * 100L <= (long) max * percent;
    }

    /** От зелёного через жёлтый к красному, непрозрачный ARGB. */
    public static int color(int max, int damage) {
        double part = max <= 0 ? 1 : Math.min(1.0, (double) left(max, damage) / max);
        int red = (int) Math.round(255 * Math.min(1.0, 2 * (1 - part)));
        int green = (int) Math.round(255 * Math.min(1.0, 2 * part));
        return 0xFF000000 | red << 16 | green << 8 | 0x40;
    }
}
