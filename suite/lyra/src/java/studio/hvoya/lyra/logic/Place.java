package studio.hvoya.lyra.logic;

/** Где стоит мини-плеер. Числа — в точках интерфейса. */
public final class Place {
    public static final int MARGIN = 4;
    public static final int SNAP = 6;

    public enum Anchor {
        TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT, FREE
    }

    /** x и y — доли свободного места; нужны только для FREE. */
    public record Spot(Anchor anchor, double x, double y) {
        public static Spot corner(Anchor anchor) {
            return new Spot(anchor, 0, 0);
        }
    }

    public record Rect(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }

        public boolean overlaps(Rect o) {
            return x < o.x + o.width && o.x < x + width && y < o.y + o.height && o.y < y + height;
        }
    }

    private Place() {
    }

    /**
     * Прямоугольник на экране. effects — сколько рядов значков эффектов справа сверху (0–2):
     * в этом углу игра рисует их сама, и плеер опускается под них.
     */
    public static Rect resolve(Spot spot, int width, int height, int screenW, int screenH, int effects) {
        int x, y;
        switch (spot.anchor()) {
            case FREE -> {
                x = MARGIN + (int) Math.round(spot.x() * Math.max(0, screenW - width - 2 * MARGIN));
                y = MARGIN + (int) Math.round(spot.y() * Math.max(0, screenH - height - 2 * MARGIN));
            }
            case TOP_LEFT -> {
                x = MARGIN;
                y = MARGIN;
            }
            case TOP_RIGHT -> {
                x = screenW - MARGIN - width;
                // Значки эффектов: ряд полезных с y=1, ряд вредных с y=27, каждый высотой 24.
                y = effects == 0 ? MARGIN : effects == 1 ? 28 : 54;
            }
            case BOTTOM_LEFT -> {
                x = MARGIN;
                y = screenH - MARGIN - height;
            }
            default -> {
                x = screenW - MARGIN - width;
                y = screenH - MARGIN - height;
            }
        }
        return new Rect(clamp(x, screenW - width), clamp(y, screenH - height), width, height);
    }

    /** Притягивает к краям и середине. */
    public static Rect snap(Rect r, int screenW, int screenH) {
        return new Rect(clamp(near(r.x(), MARGIN, (screenW - r.width()) / 2, screenW - MARGIN - r.width()),
                screenW - r.width()),
                clamp(near(r.y(), MARGIN, (screenH - r.height()) / 2, screenH - MARGIN - r.height()),
                        screenH - r.height()), r.width(), r.height());
    }

    /** Что запомнить после перетаскивания: прижатый в угол привязывается к углу. */
    public static Spot spotOf(Rect r, int screenW, int screenH) {
        boolean left = r.x() <= MARGIN, right = r.x() >= screenW - MARGIN - r.width();
        boolean top = r.y() <= MARGIN, bottom = r.y() >= screenH - MARGIN - r.height();
        if ((left || right) && (top || bottom)) {
            return Spot.corner(top ? (left ? Anchor.TOP_LEFT : Anchor.TOP_RIGHT)
                    : (left ? Anchor.BOTTOM_LEFT : Anchor.BOTTOM_RIGHT));
        }
        return new Spot(Anchor.FREE, share(r.x(), r.width(), screenW), share(r.y(), r.height(), screenH));
    }

    private static double share(int position, int size, int screen) {
        int free = screen - size - 2 * MARGIN;
        return free <= 0 ? 0 : Math.max(0, Math.min(1, (double) (position - MARGIN) / free));
    }

    private static int near(int value, int... targets) {
        for (int target : targets) {
            if (Math.abs(target - value) <= SNAP) return target;
        }
        return value;
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }
}
