package studio.hvoya.lyra.logic;

/** Значки из фигур в квадрате 24×24. */
public enum Icon {
    PLAY, PAUSE, NEXT, PREVIOUS, SHUFFLE, REPEAT, REPEAT_ONE, LIKE, LIKE_FILLED, DISLIKE, DISLIKE_FILLED,
    VOLUME, MUTE, SEARCH, SETTINGS, CLOSE, BACK, OPEN, NOTE, DRAG, DISC;

    private static final double[] THUMB_HAND = {
        8.5, 10, 12.6, 3.4, 14.4, 3.2, 15.4, 4.6, 14.4, 9.2, 20, 9.2, 21.4, 10.6, 21.2, 12.4, 18.6, 19.2, 17, 20.4,
        8.5, 20.4};
    private static final double[] THUMB_CUFF = {2.6, 10, 5.8, 10, 5.8, 20.4, 2.6, 20.4};

    boolean inside(double x, double y) {
        return switch (this) {
            case PLAY -> polygon(x, y, 7.5, 4.5, 20, 12, 7.5, 19.5);
            case PAUSE -> box(x, y, 6, 4.5, 10, 19.5, 1) || box(x, y, 14, 4.5, 18, 19.5, 1);
            case NEXT -> polygon(x, y, 5, 5.5, 15, 12, 5, 18.5) || box(x, y, 16, 5.5, 19, 18.5, 1);
            case PREVIOUS -> polygon(x, y, 19, 5.5, 9, 12, 19, 18.5) || box(x, y, 5, 5.5, 8, 18.5, 1);
            case SHUFFLE -> line(x, y, 1.9, 3.5, 7, 7.5, 7, 15.5, 17, 19, 17) || line(x, y, 1.9, 3.5, 17, 7.5, 17, 15.5, 7, 19, 7)
                    || polygon(x, y, 18, 3.8, 22, 7, 18, 10.2) || polygon(x, y, 18, 13.8, 22, 17, 18, 20.2);
            case REPEAT -> loop(x, y);
            case REPEAT_ONE -> loop(x, y) || line(x, y, 1.7, 10.8, 10.2, 12.4, 9.2, 12.4, 15);
            case LIKE -> outline(x, y, THUMB_HAND) || outline(x, y, THUMB_CUFF);
            case LIKE_FILLED -> filled(x, y, THUMB_HAND) || filled(x, y, THUMB_CUFF);
            case DISLIKE -> LIKE.inside(24 - x, 24 - y);
            case DISLIKE_FILLED -> LIKE_FILLED.inside(24 - x, 24 - y);
            case VOLUME -> speaker(x, y) || arc(x, y, 11.5, 12, 4.5, 1.9, 50) || arc(x, y, 11.5, 12, 8.8, 1.9, 50);
            case MUTE -> speaker(x, y) || line(x, y, 1.9, 15, 9, 21, 15) || line(x, y, 1.9, 21, 9, 15, 15);
            case SEARCH -> ring(x, y, 10.5, 10.5, 6.5, 2.2) || line(x, y, 2.4, 15.3, 15.3, 20, 20);
            case SETTINGS -> {
                double d = Math.hypot(x - 12, y - 12);
                double tooth = Math.cos(Math.atan2(y - 12, x - 12) * 8);
                yield d >= 3.4 && d <= 8 + 2 * Math.max(0, Math.min(1, tooth * 2.5 + 0.5));
            }
            case CLOSE -> line(x, y, 2.2, 6, 6, 18, 18) || line(x, y, 2.2, 18, 6, 6, 18);
            case BACK -> line(x, y, 2.4, 14.5, 5.5, 8, 12, 14.5, 18.5);
            case OPEN -> line(x, y, 2, 10, 5, 5, 5, 5, 19, 19, 19, 19, 14) || line(x, y, 2, 14, 5, 19, 5, 19, 10)
                    || line(x, y, 2, 19, 5, 11, 13);
            case NOTE -> Math.hypot((x - 8.5) / 1.15, y - 17.5) <= 3.4 || line(x, y, 2.2, 11.5, 17, 11.5, 4.5)
                    || polygon(x, y, 11, 3.5, 19, 6, 19, 10, 11, 7.8);
            case DRAG -> line(x, y, 1.8, 5, 9, 19, 9) || line(x, y, 1.8, 5, 15, 19, 15);
            case DISC -> ring(x, y, 12, 12, 8.5, 2) || Math.hypot(x - 12, y - 12) <= 2.6;
        };
    }

    private static boolean loop(double x, double y) {
        return line(x, y, 2, 4.5, 11.5, 4.5, 9.5, 6.5, 7, 17, 7) || line(x, y, 2, 19.5, 12.5, 19.5, 14.5, 17.5, 17, 7, 17)
                || polygon(x, y, 16, 3.5, 21.5, 7, 16, 10.5) || polygon(x, y, 8, 13.5, 2.5, 17, 8, 20.5);
    }

    private static boolean speaker(double x, double y) {
        return polygon(x, y, 3, 9, 7, 9, 12.5, 4.5, 12.5, 19.5, 7, 15, 3, 15);
    }

    private static boolean box(double x, double y, double x0, double y0, double x1, double y1, double r) {
        double dx = Math.max(Math.max(x0 + r - x, x - (x1 - r)), 0);
        double dy = Math.max(Math.max(y0 + r - y, y - (y1 - r)), 0);
        return x >= x0 && x <= x1 && y >= y0 && y <= y1 && dx * dx + dy * dy <= r * r;
    }

    private static boolean polygon(double x, double y, double... p) {
        return filled(x, y, p);
    }

    private static boolean filled(double x, double y, double[] p) {
        boolean in = false;
        for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
            if (p[i + 1] > y != p[j + 1] > y
                    && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) {
                in = !in;
            }
        }
        return in;
    }

    private static boolean outline(double x, double y, double[] p) {
        for (int i = 0, j = p.length - 2; i < p.length; j = i, i += 2) {
            if (distance(x, y, p[j], p[j + 1], p[i], p[i + 1]) <= 0.85) return true;
        }
        return false;
    }

    /** Ломаная толщиной width с круглыми концами. */
    private static boolean line(double x, double y, double width, double... p) {
        for (int i = 2; i < p.length; i += 2) {
            if (distance(x, y, p[i - 2], p[i - 1], p[i], p[i + 1]) <= width / 2) return true;
        }
        return false;
    }

    private static boolean ring(double x, double y, double cx, double cy, double r, double width) {
        return Math.abs(Math.hypot(x - cx, y - cy) - r) <= width / 2;
    }

    /** Дуга вправо от центра, ±half градусов. */
    private static boolean arc(double x, double y, double cx, double cy, double r, double width, double half) {
        return ring(x, y, cx, cy, r, width) && Math.abs(Math.toDegrees(Math.atan2(y - cy, x - cx))) <= half;
    }

    private static double distance(double x, double y, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay;
        double length = dx * dx + dy * dy;
        double t = length == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / length));
        return Math.hypot(x - ax - t * dx, y - ay - t * dy);
    }
}
