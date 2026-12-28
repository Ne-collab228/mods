package studio.hvoya.farmer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import studio.hvoya.farmer.BlockGrid.Box;
import studio.hvoya.farmer.Route.Axis;
import studio.hvoya.farmer.Route.Cell;

/** Дороги по выдуманным блокам с настоящими формами. Пол — блоки на y=0, ноги в клетке y=1. */
public class GridTest {
    static Box box(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new Box(x1, y1, z1, x2, y2, z2);
    }

    static final List<Box> FULL = List.of(box(0, 0, 0, 1, 1, 1));
    static final List<Box> SLAB = List.of(box(0, 0, 0, 1, 0.5, 1));
    static final List<Box> TOP_SLAB = List.of(box(0, 0.5, 0, 1, 1, 1));
    static final List<Box> PATH = List.of(box(0, 0, 0, 1, 0.9375, 1));
    static final List<Box> CARPET = List.of(box(0, 0, 0, 1, 0.0625, 1));
    static final List<Box> BOTTOM_TRAPDOOR = List.of(box(0, 0, 0, 1, 0.1875, 1));
    static final List<Box> OPEN_TRAPDOOR = List.of(box(0, 0, 0, 0.1875, 1, 1));
    static final List<Box> FENCE = List.of(box(0.375, 0, 0.375, 0.625, 1.5, 0.625));
    /** Ступень, поднимающаяся на восток (+X). */
    static final List<Box> STAIRS_EAST = List.of(box(0, 0, 0, 1, 0.5, 1), box(0.5, 0.5, 0, 1, 1, 1));
    static final List<Box> CAULDRON = hollow(0.25, 1);
    static final List<Box> COMPOSTER = hollow(0.125, 1);
    static final List<Box> HOPPER = hollow(0.6875, 1);
    static final List<Box> DRIPSTONE = List.of(box(0.3, 0, 0.3, 0.7, 1, 0.7));

    static List<Box> hollow(double bottom, double top) {
        return List.of(box(0, 0, 0, 1, bottom, 1), box(0, 0, 0, 0.125, top, 1), box(0.875, 0, 0, 1, top, 1),
                box(0, 0, 0, 1, top, 0.125), box(0, 0, 0.875, 1, top, 1));
    }

    static final class World extends BlockGrid {
        final Map<Cell, List<Box>> blocks = new HashMap<>();
        final Set<Cell> farm = new HashSet<>(), bad = new HashSet<>(), fire = new HashSet<>(), gates = new HashSet<>();
        final Map<Cell, Axis> doors = new HashMap<>();

        World floor(int x1, int z1, int x2, int z2) {
            for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) put(x, 0, z, FULL);
            return this;
        }

        World put(int x, int y, int z, List<Box> shape) {
            blocks.put(new Cell(x, y, z), shape);
            return this;
        }

        void wall(int x, int z) {
            for (int y = 1; y <= 3; y++) put(x, y, z, FULL);
        }

        protected List<Box> boxes(int x, int y, int z) {
            return blocks.getOrDefault(new Cell(x, y, z), List.of());
        }

        protected boolean harmful(int x, int y, int z) {
            return bad.contains(new Cell(x, y, z)) || fire.contains(new Cell(x, y, z));
        }

        protected boolean burns(int x, int y, int z) {
            return fire.contains(new Cell(x, y, z));
        }

        protected boolean farmlandBlock(int x, int y, int z) {
            return farm.contains(new Cell(x, y, z));
        }

        final Set<Cell> wet = new HashSet<>();

        protected boolean waterlogged(int x, int y, int z) {
            return wet.contains(new Cell(x, y, z));
        }

        protected boolean opening(int x, int y, int z) {
            return gates.contains(new Cell(x, y, z));
        }

        public Axis door(Cell c) {
            return doors.getOrDefault(c, Axis.NONE);
        }

        void addDoor(int x, int z, Axis axis) {
            doors.put(new Cell(x, 1, z), axis);
            gates.add(new Cell(x, 1, z));
            gates.add(new Cell(x, 2, z));
            put(x, 1, z, List.of(box(0, 0, 0, 0.1875, 1, 1)));
            put(x, 2, z, List.of(box(0, 0, 0, 0.1875, 1, 1)));
        }
    }

    static int failures, total;

    static void check(String what, boolean ok) {
        total++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + what);
        }
    }

    static Cell c(int x, int y, int z) {
        return new Cell(x, y, z);
    }

    static Route.Search search(World w, Cell from, Cell to) {
        return new Route.Search(w, from, to::equals, at -> Math.abs(at.x() - to.x()) + Math.abs(at.z() - to.z()),
                64, 40000);
    }

    static List<Cell> find(World w, Cell from, Cell to) {
        Route.Search s = search(w, from, to);
        int ticks = 0;
        while (!s.step(256)) if (++ticks > 500) throw new AssertionError("поиск не кончается");
        return s.path();
    }

    /** Дорожка шириной в клетку вдоль X с одним блоком посередине вместо пола. */
    static World strip(List<Box> middle) {
        World w = new World().floor(0, 0, 8, 0);
        w.blocks.put(c(4, 0, 0), middle);
        return w;
    }

    public static void main(String[] args) {
        basics();
        hollowAndOdd();
        lowFloors();
        range();
        landing();
        zone();
        hazardsAroundField();
        sunkSlabs();
        System.out.println("сетка: " + (total - failures) + "/" + total);
        if (failures > 0) System.exit(1);
    }

    static void basics() {
        World w = new World().floor(0, 0, 10, 10);
        check("прямо", find(w, c(0, 1, 0), c(5, 1, 0)).size() == 5);
        check("уже на месте", find(w, c(0, 1, 0), c(0, 1, 0)).isEmpty());
        for (int z = 0; z <= 9; z++) w.wall(5, z);
        List<Cell> p = find(w, c(0, 1, 0), c(10, 1, 0));
        check("в обход стены", p != null && p.contains(c(5, 1, 10)) && p.size() == 30);
        w.wall(5, 10);
        check("стена без проёма", find(w, c(0, 1, 0), c(10, 1, 0)) == null);

        w = new World().floor(0, 0, 10, 4);
        for (int z = 0; z <= 4; z++) if (z != 2) w.wall(5, z);
        w.addDoor(5, 2, Axis.X);
        p = find(w, c(0, 1, 0), c(10, 1, 0));
        check("через дверь", p != null && p.contains(c(4, 1, 2)) && p.contains(c(5, 1, 2)) && p.contains(c(6, 1, 2)));
        check("прицел не срезает дальше проёма", p != null
                && p.get(Route.aim(w, p, p.indexOf(c(5, 1, 2)), 4.5, 1, 2.5)).equals(c(5, 1, 2)));
        check("прицел останавливается перед дверью",
                p != null && Route.aim(w, p, 0, 0.5, 1, 0.5) < p.indexOf(c(5, 1, 2)));
        w.doors.put(c(5, 1, 2), Axis.Z);
        check("дверь боком не проход", find(w, c(0, 1, 0), c(10, 1, 0)) == null);
        w.doors.clear();
        w.gates.clear();
        w.wall(5, 2);
        check("железная дверь это стена", find(w, c(0, 1, 0), c(10, 1, 0)) == null);

        w = new World().floor(0, 0, 10, 0);
        for (int x = 4; x <= 6; x++) w.put(x, 1, 0, FULL);
        p = find(w, c(0, 1, 0), c(10, 1, 0));
        check("на блок вверх и вниз", p != null && p.contains(c(4, 2, 0)) && p.contains(c(7, 1, 0)));
        check("прицел не срезает ступеньку", p != null && p.get(Route.aim(w, p, 0, 0.5, 1, 0.5)).equals(c(3, 1, 0)));
        w.put(3, 3, 0, FULL);
        check("нет запаса над головой для прыжка", find(w, c(0, 1, 0), c(10, 1, 0)) == null);
        w = new World().floor(0, 0, 10, 0);
        for (int x = 4; x <= 6; x++) w.put(x, 1, 0, FULL).put(x, 2, 0, FULL);
        check("на два блока не лезем", find(w, c(0, 1, 0), c(10, 1, 0)) == null);
        check("с двух блоков не падаем", find(w, c(5, 3, 0), c(10, 1, 0)) == null);

        w = new World().floor(0, 0, 3, 0).put(2, 1, 0, FULL).put(3, 1, 0, FULL);
        check("прыжок с камня", find(w, c(0, 1, 0), c(3, 2, 0)) != null);
        w.farm.add(c(1, 0, 0));
        check("с грядки не прыгаем", find(w, c(0, 1, 0), c(3, 2, 0)) == null);
        check("на грядку не спрыгиваем", find(w, c(3, 2, 0), c(0, 1, 0)) == null);
        w.farm.clear();
        w.farm.add(c(2, 1, 0));
        check("на грядку не запрыгиваем", find(w, c(0, 1, 0), c(3, 2, 0)) == null);
        w = new World().floor(0, 0, 4, 0).put(2, 0, 0, PATH);
        w.farm.add(c(2, 0, 0));
        check("по грядке на одном уровне ходим", find(w, c(0, 1, 0), c(4, 1, 0)) != null);

        w = new World().floor(0, 0, 6, 0);
        w.bad.add(c(3, 1, 0));
        check("через опасный блок нет", find(w, c(0, 1, 0), c(6, 1, 0)) == null);
        w.bad.clear();
        w.bad.add(c(3, 0, 0));
        check("по опасному полу нет", find(w, c(0, 1, 0), c(6, 1, 0)) == null);
        w = new World().floor(0, 0, 6, 3);
        w.fire.add(c(3, 1, 0));
        List<Cell> around = find(w, c(0, 1, 0), c(6, 1, 0));
        check("мимо огня вплотную нет", around != null && around.contains(c(3, 1, 2)) && !around.contains(c(3, 1, 1)));
    }

    /** Пункт 1: полые и неудобные блоки — не пол. */
    static void hollowAndOdd() {
        Map<String, List<Box>> no = Map.of("котёл (и с лавой)", CAULDRON, "компостница", COMPOSTER,
                "воронка", HOPPER, "сталактит", DRIPSTONE, "забор", FENCE, "открытый люк", OPEN_TRAPDOOR);
        no.forEach((name, shape) -> {
            World w = strip(shape);
            check("вместо пола не идём: " + name, find(w, c(0, 1, 0), c(8, 1, 0)) == null);
            check("опоры нет: " + name, Double.isNaN(BlockGrid.support(shape)));
            // Открытый люк у края клетки пройти не мешает.
            if (shape == OPEN_TRAPDOOR) return;
            World raised = new World().floor(0, 0, 8, 0).put(4, 1, 0, shape);
            check("сверху не лезем: " + name, find(raised, c(0, 1, 0), c(8, 1, 0)) == null);
        });
        List<Cell> over = find(strip(BOTTOM_TRAPDOOR), c(0, 1, 0), c(8, 1, 0));
        check("закрытый нижний люк держит: вниз и обратно", over != null && over.contains(c(4, 0, 0)));
    }

    /** Пункт 4: плиты, ступени, ковры, тропинки. */
    static void lowFloors() {
        World w = new World().floor(0, 0, 8, 0);
        for (int x = 2; x <= 5; x++) w.put(x, 1, 0, SLAB);
        check("высота нижней плиты", w.height(c(3, 1, 0)) == 1.5);
        check("по плитам и обратно", find(w, c(0, 1, 0), c(8, 1, 0)) != null && find(w, c(8, 1, 0), c(0, 1, 0)) != null);
        check("на плите можно стоять целью", find(w, c(0, 1, 0), c(3, 1, 0)) != null);
        w = new World().floor(0, 0, 8, 0);
        for (int x = 2; x <= 5; x++) w.put(x, 0, 0, SLAB);
        check("яма из плит: цель есть", w.height(c(3, 0, 0)) == 0.5 && find(w, c(0, 1, 0), c(3, 0, 0)) != null);
        w = new World().floor(0, 0, 8, 0).put(4, 1, 0, CARPET);
        check("ковёр", w.height(c(4, 1, 0)) == 1.0625 && find(w, c(0, 1, 0), c(4, 1, 0)) != null);
        w = new World();
        for (int x = 0; x <= 8; x++) w.put(x, 0, 0, PATH);
        check("тропинка", w.height(c(4, 1, 0)) == 0.9375 && find(w, c(0, 1, 0), c(8, 1, 0)) != null);
        w = new World().floor(0, 0, 8, 0).put(4, 0, 0, TOP_SLAB);
        check("верхняя плита — обычный пол", find(w, c(0, 1, 0), c(8, 1, 0)) != null);

        // Лестница на восток: три ступени и площадка.
        w = new World().floor(0, 0, 8, 0);
        for (int i = 0; i < 3; i++) w.put(2 + i, 1 + i, 0, STAIRS_EAST);
        for (int x = 5; x <= 8; x++) w.put(x, 3, 0, FULL);
        check("вверх по лестнице", find(w, c(0, 1, 0), c(8, 4, 0)) != null);
        check("вниз по лестнице", find(w, c(8, 4, 0), c(0, 1, 0)) != null);
        check("ступень не требует прыжка", w.ramp(c(1, 1, 0), c(2, 2, 0)) && w.ramp(c(2, 2, 0), c(3, 3, 0)));
        check("целый блок требует", !new World().floor(0, 0, 2, 0).put(1, 1, 0, FULL).ramp(c(0, 1, 0), c(1, 2, 0)));
        // Под низким потолком прыгнуть нельзя, а взойти по ступеням можно.
        check("на ступени цель", find(w, c(0, 1, 0), c(3, 3, 0)) != null);
    }

    /** Пункт 5: 64 блока в любую сторону. */
    static void range() {
        World w = new World().floor(-70, -70, 70, 70);
        for (int[] to : new int[][] {{64, 0}, {64, 64}, {-64, 64}, {-64, -64}, {33, -64}}) {
            Route.Search s = search(w, c(0, 1, 0), c(to[0], 1, to[1]));
            int ticks = 1;
            while (!s.step(256)) ticks++;
            check("дальность " + to[0] + "," + to[1] + " за " + ticks + " тиков",
                    s.path() != null && s.path().size() == Math.abs(to[0]) + Math.abs(to[1]) && ticks <= 2);
        }
        check("дальше 64 нет", find(w, c(0, 1, 0), c(65, 1, 0)) == null);
        // Глухая стена перед целью: перебирается всё, но по частям.
        for (int z = -70; z <= 70; z++) w.wall(32, z);
        Route.Search s = search(w, c(0, 1, 0), c(64, 1, 64));
        int ticks = 1;
        while (!s.step(256)) ticks++;
        check("безнадёжный поиск кончается (" + ticks + " тиков)", s.path() == null && ticks <= 160);
        // Единственный проём в дальнем углу: дорога длиннее 64 шагов, но в пределах квадрата.
        for (int y = 1; y <= 3; y++) w.blocks.remove(c(32, y, -64));
        check("далёкий обход", find(w, c(0, 1, 0), c(64, 1, 64)) != null);
    }

    /** Пункт 8: спрыгивая, смотрим, что дальше. */
    static void landing() {
        check("ровная площадка после спуска", find(steps(1, 0, 0, 0), c(0, 2, 0), c(4, 1, 0)) != null);
        check("террасы по блоку вниз", find(steps(2, 1, 0, 0), c(0, 3, 0), c(4, 1, 0)) != null);
        World hole = steps(1, 0, -2, 0);
        check("за площадкой яма в два блока: не прыгаем", find(hole, c(0, 2, 0), c(1, 1, 0)) == null);
        World empty = steps(1, 0, 0, 0);
        for (int y = -3; y <= 0; y++) empty.blocks.remove(c(2, y, 0));
        check("за площадкой пустота", find(empty, c(0, 2, 0), c(1, 1, 0)) == null);
        World lava = steps(1, 0, 0, 0);
        lava.bad.add(c(2, 1, 0));
        check("за площадкой опасное", find(lava, c(0, 2, 0), c(1, 1, 0)) == null);
        World wall = steps(1, 0, -2, 0);
        wall.wall(2, 0);
        check("стена за площадкой ловит", find(wall, c(0, 2, 0), c(1, 1, 0)) != null);
        World farm = steps(2, 1, 0, 0);
        farm.farm.add(c(2, 0, 0));
        check("за площадкой грядка ниже", find(farm, c(0, 3, 0), c(1, 2, 0)) == null);
    }

    static final List<Box> FARMLAND = List.of(box(0, 0, 0, 1, 0.9375, 1));
    static final List<Box> SOUL_SAND = List.of(box(0, 0, 0, 1, 0.875, 1));

    /** Что достижимо обходу зоны из клетки: тот же поиск в ширину по одному уровню, что и в Walker. */
    static Set<Cell> reach(World w, Cell from) {
        Set<Cell> seen = new HashSet<>(List.of(from));
        List<Cell> queue = new ArrayList<>(seen);
        for (int i = 0; i < queue.size(); i++) {
            Cell at = queue.get(i);
            for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                Cell there = c(at.x() + side[0], at.y(), at.z() + side[1]);
                if (there.x() < -2 || there.x() > 10 || there.z() < -2 || there.z() > 10) continue;
                if (!seen.contains(there) && w.flat(there.x(), there.y(), there.z())) {
                    seen.add(there);
                    queue.add(there);
                }
            }
        }
        return seen;
    }

    /** Поле 9×9 в зоне и двухблочная кромка из камня вокруг. */
    static World field(List<Box> ground) {
        World w = new World().floor(-2, -2, 10, 10);
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                w.put(x, 0, z, ground);
                if (ground == FARMLAND) w.farm.add(c(x, 0, z));
            }
        }
        return w;
    }

    static void water(World w, int x, int z) {
        w.blocks.remove(c(x, 0, z));
        w.farm.remove(c(x, 0, z));
        w.bad.add(c(x, 0, z));
    }

    /** Обход зоны: обычные поля проходятся как раньше, опасное и полое — нет. */
    static void zone() {
        check("грядки целиком", reach(field(FARMLAND), c(0, 1, 0)).size() == 13 * 13);
        check("песок душ под нарост", reach(field(SOUL_SAND), c(0, 1, 0)).size() == 13 * 13);
        World w = field(FARMLAND);
        water(w, 4, 4);
        Set<Cell> seen = reach(w, c(0, 1, 0));
        check("яма с водой: всё, кроме неё", seen.size() == 13 * 13 - 1 && !seen.contains(c(4, 1, 4)));

        // Тростник вдоль канала: сам он проходим, вода нет.
        w = field(FARMLAND);
        for (int z = 0; z <= 8; z++) water(w, 4, z);
        seen = reach(w, c(0, 1, 0));
        check("канал обходится по кромке", seen.contains(c(8, 1, 0)) && !seen.contains(c(4, 1, 3))
                && seen.size() == 13 * 13 - 9);

        // Канал, накрытый водой затопленной верхней плитой: ходим, как и раньше.
        for (int z = 0; z <= 8; z++) {
            w.put(4, 0, z, TOP_SLAB);
            w.wet.add(c(4, 0, z));
        }
        check("затопленная верхняя плита над водой", reach(w, c(0, 1, 0)).size() == 13 * 13);
        w.put(4, 0, 3, SLAB);
        check("затопленная нижняя плита — это вода", !reach(w, c(0, 1, 0)).contains(c(4, 1, 3)));

        // Ряды арбузов: плоды стоят блоками в ногах, стебли не мешают.
        w = field(FARMLAND);
        for (int x = 0; x <= 8; x++) w.put(x, 1, 3, FULL);
        seen = reach(w, c(0, 1, 0));
        check("плоды не проходим, ряд обходим по кромке", !seen.contains(c(3, 1, 3)) && seen.contains(c(3, 1, 6))
                && seen.size() == 13 * 13 - 9);

        w = field(FARMLAND);
        for (int z = 0; z <= 8; z++) w.put(-1, 0, z, PATH).put(9, 0, z, SLAB);
        check("тропинка и плиты вровень с землёй рядом", reach(w, c(0, 1, 0)).size() == 13 * 13);
        w.put(-2, 1, 0, SLAB);
        check("плита выше земли — преграда, как и раньше", !reach(w, c(0, 1, 0)).contains(c(-2, 1, 0)));

        for (List<Box> shape : List.of(COMPOSTER, HOPPER, CAULDRON)) {
            w = field(FARMLAND).put(9, 1, 4, shape);
            check("стоящий рядом блок — преграда", !reach(w, c(0, 1, 0)).contains(c(9, 1, 4)));
        }
        w = field(FARMLAND).put(9, 0, 4, HOPPER);
        check("вкопанная воронка проходима", reach(w, c(0, 1, 0)).contains(c(9, 1, 4)));
        for (List<Box> shape : List.of(CAULDRON, COMPOSTER, FENCE, BOTTOM_TRAPDOOR, OPEN_TRAPDOOR)) {
            w = field(FARMLAND).put(9, 0, 4, shape);
            check("вкопанное, откуда не выйти шагом, — не пол", !reach(w, c(0, 1, 0)).contains(c(9, 1, 4)));
        }
        w = field(FARMLAND);
        w.bad.add(c(9, 0, 1));                      // магма, костёр, лавовый котёл под ногами
        w.bad.add(c(9, 1, 3));                      // ягоды, роза визера, рыхлый снег в ногах
        w.fire.add(c(10, 1, 7));                    // огонь и соседние с ним клетки
        seen = reach(w, c(0, 1, 0));
        check("по вредному и внутрь него нет", !seen.contains(c(9, 1, 1)) && !seen.contains(c(9, 1, 3)));
        check("к огню вплотную нет", !seen.contains(c(10, 1, 7)) && !seen.contains(c(9, 1, 7))
                && !seen.contains(c(10, 1, 6)) && seen.contains(c(8, 1, 7)));

        // Дальний переход тоже не спускается с плиты на грядку: это больше полблока.
        w = new World().floor(0, 0, 4, 0).put(1, 1, 0, SLAB).put(2, 0, 0, FARMLAND);
        w.farm.add(c(2, 0, 0));
        check("с плиты на грядку не шагаем", find(w, c(1, 1, 0), c(2, 1, 0)) == null);
        check("с грядки на плиту можно", find(w, c(2, 1, 0), c(1, 1, 0)) != null);
    }

    /** Опасное в кромке зоны: ни вровень с землёй, ни стоя на ней обход туда не ведёт. */
    static void hazardsAroundField() {
        // Что это за блок: форма и вредность. Пустая форма — огонь, ягоды, роза визера.
        record Hazard(String name, List<Box> shape) {
        }
        for (Hazard h : List.of(new Hazard("лавовый котёл", CAULDRON), new Hazard("магма", FULL),
                new Hazard("костёр", SLAB), new Hazard("ягоды", List.of()))) {
            for (int y = 0; y <= 1; y++) {
                if (y == 0 && h.shape().isEmpty()) continue;
                World w = field(FARMLAND).put(9, y, 4, h.shape());
                w.bad.add(c(9, y, 4));
                Set<Cell> seen = reach(w, c(0, 1, 0));
                check(h.name() + (y == 0 ? " вровень с землёй" : " на земле") + ": мимо, остальное доступно",
                        !seen.contains(c(9, 1, 4)) && seen.size() == 13 * 13 - 1);
            }
        }
        // Единственный проход по кромке занят лавовым котлом: за него не идём вовсе.
        World w = field(FARMLAND);
        for (int x = -2; x <= 10; x++) if (x != 9) w.put(x, 1, 9, FULL);
        check("проход в кромке есть", reach(w, c(0, 1, 0)).contains(c(9, 1, 10)));
        w.put(9, 1, 9, CAULDRON).bad.add(c(9, 1, 9));
        check("через лавовый котёл не идём", !reach(w, c(0, 1, 0)).contains(c(9, 1, 10)));
    }

    /** Плиты вровень с землёй: с них обход продолжается на уровне поля. */
    static void sunkSlabs() {
        World w = field(FARMLAND);
        for (int z = -2; z <= 10; z++) w.put(9, 0, z, SLAB).put(10, 0, z, SLAB);
        // Ступни на плите — в клетке y=0, на грядке — в клетке y=1.
        check("с крайней плиты уровень поля", w.walkLevel(9, 0, 4) == 1);
        check("среди плит уровень поля", w.walkLevel(10, 0, 4) == 1);
        check("на грядке уровень тот же", w.walkLevel(8, 1, 4) == 1);
        check("с плиты доходим до поля", reach(w, c(10, w.walkLevel(10, 0, 4), 4)).contains(c(0, 1, 0)));
        // Плита выше земли: уровень остаётся земляным, и с неё сходят.
        w = field(FARMLAND).put(9, 1, 4, SLAB);
        check("с плиты на земле сходим вниз", w.walkLevel(9, 1, 4) == 1);
    }

    /** Дорожка из пяти клеток; высота пола в первых четырёх задана, дальше как в четвёртой. */
    static World steps(int a, int b, int c2, int d) {
        World w = new World();
        int[] tops = {a, b, c2, d, d};
        for (int x = 0; x < tops.length; x++) {
            for (int y = -3; y <= tops[x]; y++) w.put(x, y, 0, FULL);
        }
        return w;
    }
}
