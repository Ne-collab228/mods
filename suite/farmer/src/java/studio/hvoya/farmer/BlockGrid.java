package studio.hvoya.farmer;

import java.util.List;

/**
 * Где можно стоять и пройти, по формам блоков. Высоты настоящие: плиты, ступени, ковры и тропинки
 * — тоже пол. Сами блоки даёт наследник, поэтому проверяется без игры.
 */
abstract class BlockGrid implements Route.Grid {
    /** Коробка столкновения внутри блока, от 0 до 1 (у заборов выше). */
    record Box(double x1, double y1, double z1, double x2, double y2, double z2) {
    }

    /** Ступни игрока занимают середину клетки. */
    private static final double LOW = 0.2;
    private static final double HIGH = 0.8;
    private static final double TALL = 1.8;
    private static final double EPS = 1.0e-4;

    protected abstract List<Box> boxes(int x, int y, int z);

    /** Вредит или проваливается: внутрь и на такое не встаём. */
    protected abstract boolean harmful(int x, int y, int z);

    /** Обжигает и колет даже из соседней клетки. */
    protected abstract boolean burns(int x, int y, int z);

    protected abstract boolean farmlandBlock(int x, int y, int z);

    /** В блоке вода, но сам он не вредный: на его верхней грани во всю высоту ноги сухие. */
    protected abstract boolean waterlogged(int x, int y, int z);

    /** Дверь (любая половина) или калитка, которую можно открыть. */
    protected abstract boolean opening(int x, int y, int z);

    private static boolean underFeet(Box box) {
        return box.x1 < HIGH - EPS && box.x2 > LOW + EPS && box.z1 < HIGH - EPS && box.z2 > LOW + EPS;
    }

    private boolean covered(int x, int y, int z) {
        return boxes(x, y, z).stream().anyMatch(BlockGrid::underFeet);
    }

    /**
     * Высота, на которой блок держит игрока, или NaN. Опора должна быть под всей ступнёй, а вокруг —
     * ничего выше: в котёл, компостницу и воронку проваливаются внутрь, это не пол.
     */
    static double support(List<Box> boxes) {
        return support(boxes, 0);
    }

    /** rim — насколько края могут быть выше места, куда встают ноги. */
    private static double support(List<Box> boxes, double rim) {
        double top = Double.NaN;
        double highest = 0;
        for (Box box : boxes) {
            highest = Math.max(highest, box.y2);
            if (underFeet(box) && !(box.y2 <= top)) top = box.y2;
        }
        if (Double.isNaN(top) || highest > top + rim + EPS) return Double.NaN;
        for (int i = 0; i <= 4; i++) {
            for (int j = 0; j <= 4; j++) {
                double px = LOW + (HIGH - LOW) * i / 4;
                double pz = LOW + (HIGH - LOW) * j / 4;
                if (boxes.stream().noneMatch(b -> b.x1 <= px && b.x2 >= px && b.z1 <= pz && b.z2 >= pz)) {
                    return Double.NaN;
                }
            }
        }
        return top;
    }

    @Override
    public double height(Route.Cell cell) {
        int x = cell.x();
        int y = cell.y();
        int z = cell.z();
        boolean doorway = door(cell) != Route.Axis.NONE;
        double height;
        int floor;
        if (!doorway && covered(x, y, z)) {
            // Низкий пол в самой клетке: плита, ковёр, закрытый люк.
            double top = support(boxes(x, y, z));
            if (!(top < 0.8 - EPS)) return Double.NaN;
            floor = y;
            height = y + top;
        } else {
            double top = support(boxes(x, y - 1, z));
            if (!(top >= 0.8 - EPS && top <= 1 + EPS) || opening(x, y - 1, z)) return Double.NaN;
            floor = y - 1;
            height = y - 1 + top;
        }
        if (harmfulFloor(x, floor, z, height - floor) || !clear(cell, height, height + TALL)) return Double.NaN;
        return burnsAround(x, (int) Math.floor(height + EPS), z) ? Double.NaN : height;
    }

    private boolean harmfulFloor(int x, int y, int z, double top) {
        return harmful(x, y, z) && !(top >= 1 - EPS && waterlogged(x, y, z));
    }

    private boolean burnsAround(int x, int feet, int z) {
        for (int y = feet; y <= feet + 1; y++) {
            if (burns(x + 1, y, z) || burns(x - 1, y, z) || burns(x, y, z + 1) || burns(x, y, z - 1)) return true;
        }
        return false;
    }

    /**
     * Правило обхода зоны: по одному уровню и без прыжков. Как раньше, ноги и голова — только в пустых
     * блоках; пол под клеткой держит не ниже полублока. Края повыше, из которых выйти шагом (воронка,
     * вкопанная в землю), не мешают; котёл и компостница — мешают.
     */
    final boolean flat(int x, int y, int z) {
        double top = support(boxes(x, y - 1, z), 0.45);
        if (!(top >= 0.5 - EPS && top <= 1 + EPS) || harmfulFloor(x, y - 1, z, top)) return false;
        for (int level = y; level <= y + 1; level++) {
            if (harmful(x, level, z) || !boxes(x, level, z).isEmpty()) return false;
        }
        return !burnsAround(x, y, z);
    }

    /**
     * На каком уровне обходить зону, если ступни в клетке y. Встав на плиту вровень с землёй, игрок
     * оказывается клеткой ниже, откуда по уровню не выйти: тогда уровень — тот, что над плитой.
     */
    final int walkLevel(int x, int y, int z) {
        if (flat(x, y, z) || !flat(x, y + 1, z)) return y;
        boolean leads = flat(x + 1, y, z) || flat(x - 1, y, z) || flat(x, y, z + 1) || flat(x, y, z - 1);
        return leads ? y : y + 1;
    }

    @Override
    public boolean clear(Route.Cell cell, double from, double to) {
        boolean doorway = door(cell) != Route.Axis.NONE;
        int x = cell.x();
        int z = cell.z();
        int first = (int) Math.floor(from + EPS);
        // Блок ниже тоже смотрим: забор выступает вверх из своей клетки.
        for (int y = first - 1; y <= (int) Math.floor(to - EPS); y++) {
            if (y >= first && harmful(x, y, z)) return false;
            if (doorway && opening(x, y, z)) continue;
            for (Box box : boxes(x, y, z)) {
                if (underFeet(box) && y + box.y2 > from + EPS && y + box.y1 < to - EPS) return false;
            }
        }
        return true;
    }

    @Override
    public boolean wall(Route.Cell cell, double height) {
        int x = cell.x();
        int z = cell.z();
        for (int y = (int) Math.floor(height) - 1; y <= (int) Math.floor(height + TALL); y++) {
            if (harmful(x, y, z)) continue;
            for (Box box : boxes(x, y, z)) {
                if (underFeet(box) && y + box.y2 > height + 0.01 && y + box.y1 < height + TALL) return true;
            }
        }
        return false;
    }

    @Override
    public boolean farmland(Route.Cell cell) {
        return farmlandBlock(cell.x(), cell.y() - 1, cell.z());
    }

    /** Ступень навстречу: у края, с которого входим, она наполовину ниже, и прыгать не нужно. */
    @Override
    public boolean ramp(Route.Cell from, Route.Cell to) {
        double start = height(from);
        double end = height(to);
        if (Double.isNaN(start) || Double.isNaN(end)) return false;
        int floor = (int) Math.ceil(end - EPS) - 1;
        int dx = to.x() - from.x();
        int dz = to.z() - from.z();
        double edge = Double.NaN;
        for (Box box : boxes(to.x(), floor, to.z())) {
            // Полоска у края входа.
            boolean near = dx > 0 ? box.x1 < 0.25 : dx < 0 ? box.x2 > 0.75 : dz > 0 ? box.z1 < 0.25 : box.z2 > 0.75;
            if (near && !(floor + box.y2 <= edge)) edge = floor + box.y2;
        }
        return edge - start <= 0.6 + EPS && end - edge <= 0.6 + EPS;
    }
}
