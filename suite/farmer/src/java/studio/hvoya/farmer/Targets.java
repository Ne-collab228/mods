package studio.hvoya.farmer;

import java.util.ArrayList;
import java.util.List;

/** Какие зоны обходить вместе и что откуда достаётся. Про игру не знает. */
final class Targets {
    /** Урожай отлетает за край поля: настолько за зону ещё ходим. Одно правило для обхода и переходов. */
    static final int MARGIN = 2;
    /** Всё, что ближе этого по горизонтали и в пределах руки, с места точно достаётся. */
    private static final double WORK_RADIUS = 3.5;
    /** С такого расстояния до середины клетки предмет подбирается сам, даже из воды по соседству. */
    static final double PICKUP = 1.05;
    private static final double EYE = 1.62;
    /** Встаём не точно в середину клетки: запас руки. */
    private static final double SPARE = 0.3;

    /** Участок зоны: углы — блоки земли. */
    record Rect(int x1, int y1, int z1, int x2, int y2, int z2) {
        boolean covers(int x, int z, int margin) {
            return x >= x1 - margin && x <= x2 + margin && z >= z1 - margin && z <= z2 + margin;
        }

        /** Уровень ступней, с которого эту зону обходят. */
        boolean level(int feet) {
            return feet > y1 - 1 && feet <= y2 + 2;
        }

        private boolean joins(Rect other) {
            return x1 - MARGIN <= other.x2 + MARGIN && other.x1 - MARGIN <= x2 + MARGIN
                    && z1 - MARGIN <= other.z2 + MARGIN && other.z1 - MARGIN <= z2 + MARGIN
                    && y1 <= other.y2 + 1 && other.y1 <= y2 + 1;
        }
    }

    record Spot(double x, double y, double z) {
    }

    private Targets() {
    }

    /** Зона seed и все, что соединяются с ней кромками: одно поле, разделённое каналом, обходим целиком. */
    static List<Rect> area(Rect seed, List<Rect> all) {
        List<Rect> area = new ArrayList<>(List.of(seed));
        for (int i = 0; i < area.size(); i++) {
            for (Rect other : all) {
                if (!area.contains(other) && area.get(i).joins(other)) area.add(other);
            }
        }
        return area;
    }

    /** Достанет ли рука до растения, если встать в клетку stand. */
    static boolean canWork(Route.Cell stand, Route.Cell plant, double reach) {
        double dx = plant.x() - stand.x();
        double dz = plant.z() - stand.z();
        if (dx * dx + dz * dz > WORK_RADIUS * WORK_RADIUS) return false;
        double eye = stand.y() + EYE;
        // Расстояние от глаз до коробки блока, как считает игра.
        double x = Math.max(0, Math.abs(dx) - 0.5);
        double y = Math.max(0, Math.max(plant.y() - eye, eye - plant.y() - 1));
        double z = Math.max(0, Math.abs(dz) - 0.5);
        double far = reach - SPARE;
        return x * x + y * y + z * z <= far * far;
    }

    /** Подберётся ли предмет сам: рядом по горизонтали и не в яме и не высоко над головой. */
    static boolean canPick(Route.Cell stand, Spot drop) {
        double dx = drop.x - stand.x() - 0.5;
        double dz = drop.z - stand.z() - 0.5;
        double rise = drop.y - stand.y();
        return dx * dx + dz * dz <= PICKUP * PICKUP && rise > -0.75 && rise < 2.2;
    }

    /** Сколько дел решится, если встать в эту клетку. */
    static int value(Route.Cell stand, List<Route.Cell> work, List<Spot> drops, double reach) {
        int value = 0;
        for (Route.Cell plant : work) {
            if (canWork(stand, plant, reach)) value++;
        }
        for (Spot drop : drops) {
            if (canPick(stand, drop)) value++;
        }
        return value;
    }

    /** Годится ли клетка, чтобы вернуться из неё к работе: там, где обход не откажется работать. */
    static boolean worksFrom(Rect zone, Route.Cell stand, List<Route.Cell> work, List<Spot> drops, double reach) {
        if (stand.y() <= zone.y1 || stand.y() > zone.y2 + 1 || !zone.covers(stand.x(), stand.z(), MARGIN)) return false;
        return zone.covers(stand.x(), stand.z(), 0) && value(stand, work, drops, reach) > 0
                || value(stand, List.of(), drops, reach) > 0;
    }
}
