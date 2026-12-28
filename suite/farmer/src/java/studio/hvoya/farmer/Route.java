package studio.hvoya.farmer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Поиск дороги по клеткам. Про игру ничего не знает, только про сетку, поэтому проверяется без неё.
 * Клетка — это место, где стоят ноги; шаг идёт на соседнюю, не более чем на блок вверх или вниз.
 */
public final class Route {
    public record Cell(int x, int y, int z) {
    }

    /** Вдоль какой оси проходят дверь или калитку. NONE — в клетке их нет. */
    public enum Axis { NONE, X, Z }

    public interface Grid {
        /** Высота, на которой стоят ноги в этой клетке, или NaN, если стоять нельзя. */
        double height(Cell cell);

        default boolean stand(Cell cell) {
            return !Double.isNaN(height(cell));
        }

        /** В столбе клетки между этими высотами игроку ничего не мешает и не вредит. */
        boolean clear(Cell cell, double from, double to);

        /** Тут глухая и безвредная преграда: дальше этой клетки не занесёт. */
        boolean wall(Cell cell, double height);

        /** Под ногами грядка: на неё нельзя ни прыгать, ни спрыгивать. */
        boolean farmland(Cell cell);

        /** Дверь или калитка, которую можно открыть рукой. */
        Axis door(Cell cell);

        /** Подъём, на который всходят без прыжка: ступени. */
        boolean ramp(Cell from, Cell to);
    }

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    /** Дальше этого по прямой не срезаем. */
    private static final int LOOK_AHEAD = 12;

    private Route() {
    }

    private record Node(Cell cell, int steps, int left, long order) implements Comparable<Node> {
        @Override
        public int compareTo(Node other) {
            int result = Integer.compare(steps + left, other.steps + other.left);
            // При равенстве берём ту, что ближе к цели, иначе перебирается весь прямоугольник.
            if (result == 0) result = Integer.compare(left, other.left);
            return result != 0 ? result : Long.compare(order, other.order);
        }
    }

    /** Высоты за один поиск спрашиваются много раз, а считать их по настоящим блокам недёшево. */
    private static final class Remembering implements Grid {
        private final Grid grid;
        private final Map<Cell, Double> heights = new HashMap<>();

        Remembering(Grid grid) {
            this.grid = grid;
        }

        @Override
        public double height(Cell cell) {
            return heights.computeIfAbsent(cell, grid::height);
        }

        @Override
        public boolean clear(Cell cell, double from, double to) {
            return grid.clear(cell, from, to);
        }

        @Override
        public boolean wall(Cell cell, double height) {
            return grid.wall(cell, height);
        }

        @Override
        public boolean farmland(Cell cell) {
            return grid.farmland(cell);
        }

        @Override
        public Axis door(Cell cell) {
            return grid.door(cell);
        }

        @Override
        public boolean ramp(Cell from, Cell to) {
            return grid.ramp(from, to);
        }
    }

    /** Поиск A*, который можно вести по частям, чтобы не задерживать тик. */
    public static final class Search {
        private final Grid grid;
        private final Cell start;
        private final Predicate<Cell> goal;
        /** Оценка остатка пути в шагах; не должна его завышать. */
        private final ToIntFunction<Cell> estimate;
        private final int range;
        private final int limit;
        private final Map<Cell, Cell> cameFrom = new HashMap<>();
        private final Map<Cell, Integer> steps = new HashMap<>();
        private final Set<Cell> done = new HashSet<>();
        private final PriorityQueue<Node> queue = new PriorityQueue<>();
        private long order;
        private List<Cell> path;
        private boolean finished;

        public Search(Grid grid, Cell start, Predicate<Cell> goal, ToIntFunction<Cell> estimate, int range, int limit) {
            this.grid = new Remembering(grid);
            this.start = start;
            this.goal = goal;
            this.estimate = estimate;
            this.range = range;
            this.limit = limit;
            steps.put(start, 0);
            queue.add(new Node(start, 0, estimate.applyAsInt(start), order++));
        }

        /** Просматривает не больше budget клеток. Возвращает true, когда поиск закончен. */
        public boolean step(int budget) {
            while (!finished && budget > 0) {
                Node node = queue.poll();
                if (node == null) {
                    finished = true;
                } else if (done.add(node.cell)) {
                    budget--;
                    if (goal.test(node.cell)) {
                        path = trace(node.cell);
                        finished = true;
                    } else {
                        expand(node);
                    }
                }
            }
            return finished;
        }

        /** Клетки от первого шага до цели; пусто — уже на месте; null — дороги нет. */
        public List<Cell> path() {
            return path;
        }

        private void expand(Node node) {
            Cell here = node.cell;
            int next = node.steps + 1;
            for (int[] side : SIDES) {
                for (int rise = -1; rise <= 1; rise++) {
                    Cell there = new Cell(here.x + side[0], here.y + rise, here.z + side[1]);
                    Integer known = steps.get(there);
                    if (known != null ? known <= next : steps.size() >= limit) continue;
                    if (done.contains(there)
                            || Math.abs(there.x - start.x) > range || Math.abs(there.z - start.z) > range
                            || !canStep(grid, here, there)) {
                        continue;
                    }
                    steps.put(there, next);
                    cameFrom.put(there, here);
                    queue.add(new Node(there, next, estimate.applyAsInt(there), order++));
                }
            }
        }

        private List<Cell> trace(Cell end) {
            List<Cell> cells = new ArrayList<>();
            for (Cell at = end; !at.equals(start); at = cameFrom.get(at)) cells.add(at);
            Collections.reverse(cells);
            return cells;
        }
    }

    /** Можно ли шагнуть из клетки в соседнюю по горизонтали. */
    static boolean canStep(Grid grid, Cell from, Cell to) {
        double high = grid.height(to);
        if (Double.isNaN(high)) return false;
        double low = grid.height(from);
        // Начальная клетка может быть неудобной (стоим на самом краю): всё равно выходим из неё.
        if (Double.isNaN(low)) low = from.y;
        Axis along = from.x != to.x ? Axis.X : Axis.Z;
        Axis out = grid.door(from);
        Axis in = grid.door(to);
        // Сквозь дверь только прямо: сбоку открытая створка встаёт поперёк дороги.
        if (out != Axis.NONE && out != along || in != Axis.NONE && in != along) return false;
        double rise = high - low;
        if (rise > 1.25 || rise < -1.1) return false;
        if (Math.abs(rise) <= 0.2) return true;
        // Шаг вниз больше чем на полблока топчет грядку, даже без прыжка.
        if (rise < -0.5 && grid.farmland(to)) return false;
        if (out != Axis.NONE || in != Axis.NONE) return false;
        if (rise > 0) {
            // Выше полублока — прыжок: с грядки и на грядку не прыгаем.
            if (rise > 0.6 && !grid.ramp(from, to) && (grid.farmland(from) || grid.farmland(to))) return false;
            return grid.clear(from, low + 1.8, high + 1.8);
        }
        // Вниз: голова проходит над новой клеткой на прежней высоте.
        if (!grid.clear(to, high + 1.8, low + 1.8)) return false;
        if (rise >= -0.6 || grid.ramp(to, from)) return true;
        return !grid.farmland(to) && safeBeyond(grid, from, to, high);
    }

    /**
     * Спрыгивая с разбегу, можно пролететь дальше клетки приземления. Две клетки за ней должны быть
     * безопасны: стена, или пол без новой грядки внизу и не глубже чем на блок от предыдущего.
     */
    private static boolean safeBeyond(Grid grid, Cell from, Cell to, double height) {
        int dx = to.x - from.x;
        int dz = to.z - from.z;
        Cell at = to;
        double under = height;
        for (int i = 0; i < 2; i++) {
            int x = at.x + dx;
            int z = at.z + dz;
            if (grid.wall(new Cell(x, at.y, z), under)) return true;
            Cell found = null;
            double next = 0;
            for (int rise = 1; rise >= -1 && found == null; rise--) {
                Cell cell = new Cell(x, at.y + rise, z);
                double h = grid.height(cell);
                if (h >= under - 1.1 && h <= under + 1.25) {
                    found = cell;
                    next = h;
                }
            }
            if (found == null || next < under - 0.6 && grid.farmland(found)) return false;
            at = found;
            under = next;
        }
        return true;
    }

    /**
     * К какой клетке пути идти сейчас: к самой дальней, до которой можно дойти по прямой на том же уровне.
     * next — первая ещё не пройденная клетка. Двери и ступеньки не срезаются.
     */
    public static int aim(Grid grid, List<Cell> path, int next, double fromX, int fromY, double fromZ) {
        int best = next;
        for (int i = next; i < Math.min(path.size(), next + LOOK_AHEAD); i++) {
            Cell cell = path.get(i);
            if (cell.y != fromY || grid.door(cell) != Axis.NONE) break;
            if (straight(grid, fromX, fromZ, cell)) best = i;
        }
        return best;
    }

    /** Идти к середине клетки, где стоим. */
    static final int RECENTER = -2;
    private static final double BODY = 0.29;

    /**
     * Перед каждым шагом: можно ли с настоящего места идти к клетке next. Возвращает номер клетки
     * пути, к которой идти (её же или прежнюю, если по прямой уже нельзя), RECENTER или -1 — искать
     * дорогу заново.
     */
    static int course(Grid grid, List<Cell> path, Cell start, int next, double x, Cell feet, double z) {
        boolean off = Math.hypot(feet.x + 0.5 - x, feet.z + 0.5 - z) > 0.15;
        for (int i = next; i >= 0; i--) {
            Cell to = path.get(i);
            Cell before = i == 0 ? start : path.get(i - 1);
            if (Double.isNaN(grid.height(to))) continue;
            int away = Math.abs(to.x - feet.x) + Math.abs(to.z - feet.z);
            boolean fine;
            if (away == 0) {
                // Уже посреди неё: идти некуда.
                fine = off || to.y != feet.y;
            } else if (away == 1) {
                fine = canStep(grid, feet, to)
                        || feet.x == before.x && feet.z == before.z && canStep(grid, before, to);
            } else {
                fine = to.y == feet.y && safeLine(grid, x, z, to);
            }
            if (fine) return i;
        }
        return off && grid.stand(feet) ? RECENTER : -1;
    }

    /**
     * Нет ли по прямой до клетки воды, лавы, ямы, а посередине и стены. Клетки, которые игрок уже
     * задевает, не в счёт; боком о глухую стену можно и потереться.
     */
    static boolean safeLine(Grid grid, double fromX, double fromZ, Cell to) {
        double level = grid.height(to);
        if (Double.isNaN(level)) return false;
        double dx = to.x + 0.5 - fromX;
        double dz = to.z + 0.5 - fromZ;
        int samples = (int) Math.ceil(Math.sqrt(dx * dx + dz * dz) * 4);
        for (int i = 1; i <= samples; i++) {
            double x = fromX + dx * i / samples;
            double z = fromZ + dz * i / samples;
            for (int side = -1; side <= 1; side++) {
                for (int depth = -1; depth <= 1; depth++) {
                    int cx = (int) Math.floor(x + side * BODY);
                    int cz = (int) Math.floor(z + depth * BODY);
                    if (cx >= (int) Math.floor(fromX - BODY) && cx <= (int) Math.floor(fromX + BODY)
                            && cz >= (int) Math.floor(fromZ - BODY) && cz <= (int) Math.floor(fromZ + BODY)) {
                        continue;
                    }
                    Cell cell = new Cell(cx, to.y, cz);
                    if (Math.abs(grid.height(cell) - level) <= 0.6) continue;
                    if (side == 0 && depth == 0 || !grid.wall(cell, level)) return false;
                }
            }
        }
        return true;
    }

    /** Проверяем всю ширину игрока, а не только линию посередине. */
    private static boolean straight(Grid grid, double fromX, double fromZ, Cell to) {
        double level = grid.height(to);
        double dx = to.x + 0.5 - fromX;
        double dz = to.z + 0.5 - fromZ;
        int samples = (int) Math.ceil(Math.sqrt(dx * dx + dz * dz) * 4);
        for (int i = 1; i <= samples; i++) {
            double x = fromX + dx * i / samples;
            double z = fromZ + dz * i / samples;
            for (double side = -0.35; side <= 0.4; side += 0.7) {
                for (double depth = -0.35; depth <= 0.4; depth += 0.7) {
                    Cell cell = new Cell((int) Math.floor(x + side), to.y, (int) Math.floor(z + depth));
                    if (grid.door(cell) != Axis.NONE || !(Math.abs(grid.height(cell) - level) <= 0.6)) return false;
                }
            }
        }
        return true;
    }
}
