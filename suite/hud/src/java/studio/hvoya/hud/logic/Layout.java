package studio.hvoya.hud.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Где на экране стоят блоки. Все числа — в точках интерфейса, масштаб уже учтён в размерах. */
public final class Layout {
    /** Отступ от края экрана и между блоками. */
    public static final int MARGIN = 4;
    public static final int GAP = 2;
    /** Ближе этого блок в редакторе прилипает. */
    public static final int SNAP = 6;
    /** Полоса внизу по центру: хотбар, левая рука, сердца, броня и название предмета. */
    public static final int HOTBAR_HALF = 122;
    public static final int HOTBAR_HEIGHT = 62;

    public enum Anchor {
        TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, FREE;

        public boolean right() {
            return this == TOP_RIGHT || this == BOTTOM_RIGHT;
        }

        public boolean bottom() {
            return this == BOTTOM_LEFT || this == BOTTOM_RIGHT;
        }
    }

    /** x и y — доли свободного места (0 — левый или верхний край); нужны только для FREE. */
    public record Placement(Anchor anchor, double x, double y) {
        public static Placement corner(Anchor anchor) {
            return new Placement(anchor, 0, 0);
        }
    }

    public record Box(Placement placement, int width, int height) {
    }

    public record Rect(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    private Layout() {
    }

    /** Мельче этой доли своего размера блок не ужимаем, а прячем. */
    private static final double SMALLEST = 0.5;
    private static final Rect HIDDEN = new Rect(0, 0, 0, 0);

    /**
     * Где нарисовать блоки. Одного угла — стопкой в порядке списка; не помещающийся над хотбаром
     * ужимается или прячется (ширина 0). Наезжающие друг на друга раздвигаются, сохранённое не меняется.
     * Угловой блок, которому совсем нет места, тоже прячется.
     */
    public static List<Rect> arrange(List<Box> boxes, int screenW, int screenH) {
        int[] used = new int[Anchor.values().length];
        List<Rect> result = new ArrayList<>(Collections.nCopies(boxes.size(), HIDDEN));
        List<Rect> placed = new ArrayList<>();
        // Сначала углы, потом свободные: двигаться в случае чего приходится свободным.
        for (boolean free : new boolean[] {false, true}) {
            for (int i = 0; i < boxes.size(); i++) {
                Box box = boxes.get(i);
                Placement p = box.placement();
                if ((p.anchor() == Anchor.FREE) != free) continue;
                Rect rect = free
                        ? new Rect(clamp(fromShare(p.x(), box.width(), screenW), screenW - box.width()),
                                clamp(fromShare(p.y(), box.height(), screenH), screenH - box.height()),
                                box.width(), box.height())
                        : corner(box, used[p.anchor().ordinal()], screenW, screenH);
                if (rect.width() == 0) continue;
                rect = apart(rect, placed, screenW, screenH);
                Rect moved = rect;
                // Подвинуть некуда: угловой блок лучше спрятать, чем нарисовать поверх другого.
                if (!free && placed.stream().anyMatch(other -> overlap(moved, other))) continue;
                if (!free) {
                    int end = p.anchor().bottom() ? screenH - MARGIN - rect.y() : rect.y() + rect.height() - MARGIN;
                    used[p.anchor().ordinal()] = end + GAP;
                }
                placed.add(rect);
                result.set(i, rect);
            }
        }
        return result;
    }

    private static Rect corner(Box box, int offset, int screenW, int screenH) {
        Anchor anchor = box.placement().anchor();
        int w = box.width();
        int h = box.height();
        int x = anchor.right() ? screenW - MARGIN - w : MARGIN;
        // Узкий экран: блок в углу задел бы хотбар — тогда он кончается над ним.
        boolean over = x < screenW / 2 + HOTBAR_HALF && x + w > screenW / 2 - HOTBAR_HALF;
        int floor = over ? screenH - HOTBAR_HEIGHT : screenH;
        int bottom = Math.min(screenH - MARGIN - offset, floor);
        int top = MARGIN + offset;
        int room = anchor.bottom() ? bottom : floor - top;
        if (h > room) {
            double part = (double) room / h;
            if (part < SMALLEST) return HIDDEN;
            w = (int) (w * part);
            h = room;
            x = anchor.right() ? screenW - MARGIN - w : MARGIN;
        }
        int y = anchor.bottom() ? bottom - h : top;
        return new Rect(clamp(x, screenW - w), clamp(y, screenH - h), w, h);
    }

    public static boolean overlap(Rect a, Rect b) {
        return a.x() < b.x() + b.width() && b.x() < a.x() + a.width()
                && a.y() < b.y() + b.height() && b.y() < a.y() + a.height();
    }

    private static Rect hotbar(int screenW, int screenH) {
        return new Rect(screenW / 2 - HOTBAR_HALF, screenH - HOTBAR_HEIGHT, 2 * HOTBAR_HALF, HOTBAR_HEIGHT);
    }

    /** Ближайшее свободное место вплотную к соседям; нет такого — остаётся где был. */
    private static Rect apart(Rect rect, List<Rect> placed, int screenW, int screenH) {
        if (placed.stream().noneMatch(other -> overlap(rect, other))) return rect;
        List<Integer> xs = new ArrayList<>(List.of(rect.x()));
        List<Integer> ys = new ArrayList<>(List.of(rect.y()));
        for (Rect other : placed) {
            xs.add(other.x() - GAP - rect.width());
            xs.add(other.x() + other.width() + GAP);
            ys.add(other.y() - GAP - rect.height());
            ys.add(other.y() + other.height() + GAP);
        }
        Rect hotbar = hotbar(screenW, screenH);
        boolean wasOver = overlap(rect, hotbar);
        Rect best = rect;
        int distance = Integer.MAX_VALUE;
        for (int x : xs) {
            for (int y : ys) {
                Rect moved = new Rect(x, y, rect.width(), rect.height());
                if (x < 0 || y < 0 || x + rect.width() > screenW || y + rect.height() > screenH) continue;
                if (!wasOver && overlap(moved, hotbar)) continue;
                int shift = Math.abs(x - rect.x()) + Math.abs(y - rect.y());
                if (shift < distance && placed.stream().noneMatch(other -> overlap(moved, other))) {
                    best = moved;
                    distance = shift;
                }
            }
        }
        return best;
    }

    /**
     * Новое место после выбора в настройках. «Свободно» возвращает запомненное место, а если такого нет —
     * оставляет блок там, где он стоит сейчас (now; null, если его не видно).
     */
    public static Placement switchTo(Anchor target, Placement current, Placement remembered, Rect now,
                                     int screenW, int screenH) {
        if (target != Anchor.FREE) return Placement.corner(target);
        if (remembered != null) return remembered;
        if (now == null || now.width() == 0) {
            return new Placement(Anchor.FREE, current.anchor().right() ? 1 : 0, current.anchor().bottom() ? 1 : 0);
        }
        return new Placement(Anchor.FREE, toShare(now.x(), now.width(), screenW),
                toShare(now.y(), now.height(), screenH));
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }

    private static int fromShare(double share, int size, int screen) {
        return MARGIN + (int) Math.round(share * Math.max(0, screen - size - 2 * MARGIN));
    }

    private static double toShare(int position, int size, int screen) {
        int free = screen - size - 2 * MARGIN;
        return free <= 0 ? 0 : (double) (position - MARGIN) / free;
    }

    /** Притягивает перетаскиваемый блок к краям и середине экрана и к краям других блоков. */
    public static Rect snap(Rect moving, List<Rect> others, int screenW, int screenH) {
        List<Integer> xs = new ArrayList<>(List.of(MARGIN, screenW - MARGIN - moving.width(),
                (screenW - moving.width()) / 2));
        List<Integer> ys = new ArrayList<>(List.of(MARGIN, screenH - MARGIN - moving.height(),
                (screenH - moving.height()) / 2));
        for (Rect other : others) {
            xs.add(other.x());
            xs.add(other.x() + other.width() - moving.width());
            ys.add(other.y());
            ys.add(other.y() + other.height() + GAP);
            ys.add(other.y() - GAP - moving.height());
        }
        return new Rect(clamp(nearest(moving.x(), xs), screenW - moving.width()),
                clamp(nearest(moving.y(), ys), screenH - moving.height()), moving.width(), moving.height());
    }

    private static int nearest(int value, List<Integer> targets) {
        int best = value;
        int distance = SNAP + 1;
        for (int target : targets) {
            if (Math.abs(target - value) < distance) {
                distance = Math.abs(target - value);
                best = target;
            }
        }
        return best;
    }

    /** Что запомнить после перетаскивания: прижатый в угол блок привязывается к углу. */
    public static Placement placementOf(Rect rect, int screenW, int screenH) {
        boolean left = rect.x() <= MARGIN;
        boolean right = rect.x() >= screenW - MARGIN - rect.width();
        boolean top = rect.y() <= MARGIN;
        boolean bottom = rect.y() >= screenH - MARGIN - rect.height();
        if ((left || right) && (top || bottom)) {
            return Placement.corner(top ? (left ? Anchor.TOP_LEFT : Anchor.TOP_RIGHT)
                    : (left ? Anchor.BOTTOM_LEFT : Anchor.BOTTOM_RIGHT));
        }
        return new Placement(Anchor.FREE, toShare(rect.x(), rect.width(), screenW),
                toShare(rect.y(), rect.height(), screenH));
    }
}
