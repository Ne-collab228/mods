package studio.hvoya.farmer;

import static studio.hvoya.farmer.GridTest.FULL;
import static studio.hvoya.farmer.GridTest.c;

import java.util.List;
import studio.hvoya.farmer.GridTest.World;
import studio.hvoya.farmer.ReturnTest.FakeKey;
import studio.hvoya.farmer.ReturnTest.Field;
import studio.hvoya.farmer.Route.Cell;
import studio.hvoya.farmer.Targets.Rect;
import studio.hvoya.farmer.Targets.Spot;

/** Замечания второго ревью, по пунктам A–J. */
public class ReviewTest {
    static int failures, total;

    static void check(String what, boolean ok) {
        total++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + what);
        }
    }

    static final Homing homing = new Homing();
    static Field field;
    static long now;

    static void fresh() {
        homing.resume();
        homing.reset();
        field = new Field();
        now = 1000;
    }

    static void run(int ticks) {
        for (int i = 0; i < ticks; i++) homing.tick(++now, true, true, 8, field);
    }

    public static void main(String[] args) {
        death();
        failedTrips();
        severalZones();
        course();
        oneLimit();
        outOfReach();
        taps();
        point();
        accepted();
        cache();
        System.out.println("ревью: " + (total - failures) + "/" + total);
        if (failures > 0) System.exit(1);
    }

    static void death() {
        fresh();
        homing.worked();
        run(101);
        homing.died();
        field.tripCancel();
        field.work = 50;
        field.atPoint = true;
        field.zone = Homing.Zone.MOVING;
        // Смена мира после смерти сбрасывает состояние, но не запрет идти.
        homing.reset();
        run(3000);
        check("A: после смерти сами не идём", field.trips.size() == 1 && !field.trip);
        homing.userInput(now, field);
        run(100);
        check("A: игрок взялся за управление: ходим снова", field.trips.equals(List.of("home", "field")));
        fresh();
        homing.died();
        homing.resume();
        field.atPoint = true;
        field.work = 8;
        run(1);
        check("A: включили заново: ходим", field.trips.equals(List.of("field")));
    }

    static void failedTrips() {
        fresh();
        field.atPoint = true;
        field.work = 8;
        run(1);
        field.step = Homing.Step.FAILED;
        run(1);
        check("B: сорвался переход на поле: сразу к точке", field.trips.equals(List.of("field", "home")));
        field.step = Homing.Step.ARRIVED;
        run(1);
        field.step = Homing.Step.FAILED;
        int[] waits = new int[4];
        for (int i = 0; i < 4; i++) {
            int before = field.trips.size();
            while (field.trips.size() == before) run(1);
            run(1);
            // Вернулись на точку и ждём следующей попытки.
            field.step = Homing.Step.ARRIVED;
            run(1);
            field.step = Homing.Step.FAILED;
            long from = now;
            before = field.trips.size();
            while (field.trips.size() == before && now - from < 20000) run(1);
            waits[i] = (int) (now - from);
            field.trip = false;
            field.trips.remove(field.trips.size() - 1);
            field.atPoint = true;
        }
        check("B: паузы растут и не бесконечны (" + waits[0] + " " + waits[1] + " " + waits[2] + " " + waits[3] + ")",
                waits[0] < waits[1] && waits[1] < waits[2] && waits[3] <= 9700);
        check("B: сообщение один раз", field.noWay == 1);

        fresh();
        homing.worked();
        run(101);
        field.step = Homing.Step.FAILED;
        run(1);
        run(1190);
        check("B: домой не дошли: ждём", field.trips.size() == 1 && field.noWay == 1);
        run(20);
        check("B: и пробуем снова", field.trips.equals(List.of("home", "home")));
        run(3000);
        check("B: повторяем, но говорим один раз", field.trips.size() >= 3 && field.noWay == 1);
        homing.userInput(now, field);
        int trips = field.trips.size();
        run(5000);
        check("B: игрок вмешался: не тащим", field.trips.size() == trips);
    }

    static void severalZones() {
        Rect west = new Rect(0, 0, 0, 3, 0, 8);
        Rect east = new Rect(6, 0, 0, 9, 0, 8);
        Rect far = new Rect(30, 0, 0, 34, 0, 8);
        Rect third = new Rect(12, 0, 0, 14, 0, 8);
        Rect above = new Rect(0, 10, 0, 3, 10, 8);
        List<Rect> all = List.of(west, east, far, third, above);
        List<Rect> area = Targets.area(west, all);
        check("C: поле с каналом и соседнее — одна область", area.equals(List.of(west, east, third)));
        check("C: дальнее и этажом выше — нет", Targets.area(far, all).equals(List.of(far))
                && !area.contains(above));

        fresh();
        homing.worked();
        field.other = 3;
        field.work = 3;
        run(101);
        check("C: здесь всё, там есть работа: прямо туда", field.trips.equals(List.of("field")));
        field.step = Homing.Step.ARRIVED;
        run(1);
        run(101);
        check("C: сходили впустую: домой, а не по кругу", field.trips.equals(List.of("field", "home")));
    }

    static void course() {
        World w = new World().floor(0, 0, 12, 4);
        Cell start = c(0, 1, 1);
        List<Cell> path = new java.util.ArrayList<>();
        for (int x = 1; x <= 10; x++) path.add(c(x, 1, 1));
        check("D: прямая свободна", Route.course(w, path, start, 8, 1.5, c(1, 1, 1), 1.5) == 8);
        w.bad.add(c(5, 0, 1));
        int back = Route.course(w, path, start, 8, 1.5, c(1, 1, 1), 1.5);
        check("D: появилась лава: дальше неё не целимся (" + back + ")", back >= 0 && path.get(back).x() < 5);
        w.bad.clear();
        w.blocks.remove(c(5, 0, 1));
        check("D: яма", path.get(Route.course(w, path, start, 8, 1.5, c(1, 1, 1), 1.5)).x() < 5);
        w.put(5, 0, 1, FULL).put(5, 1, 1, FULL);
        check("D: стена", path.get(Route.course(w, path, start, 8, 1.5, c(1, 1, 1), 1.5)).x() < 5);
        w.blocks.remove(c(5, 1, 1));
        w.bad.add(c(2, 1, 1));
        check("D: вода в соседней клетке: искать заново", Route.course(w, path, start, 8, 1.5, c(1, 1, 1), 1.5) == -1);
        w.bad.clear();
        w.bad.add(c(3, 0, 2));
        // Столкнули вбок: прямая к дальней клетке задевает яму.
        check("D: столкнули с линии", !Route.safeLine(w, 2.5, 3.5, c(8, 1, 1))
                || Route.safeLine(w, 2.5, 1.5, c(8, 1, 1)));
        World narrow = new World().floor(0, 0, 12, 2);
        for (int x = 0; x <= 12; x++) {
            narrow.wall(x, 0);
            narrow.wall(x, 2);
        }
        check("D: у стены коридора идём дальше", Route.course(narrow, path, start, 8, 1.5, c(1, 1, 1), 1.69) == 8);
    }

    static void oneLimit() {
        Rect zone = new Rect(0, 0, 0, 4, 0, 4);
        List<Spot> drop = List.of(new Spot(6.9, 1, 2.5));
        check("E: три клетки за краем не годятся", !Targets.worksFrom(zone, c(7, 1, 2), List.of(), drop, 4.5));
        check("E: две годятся", Targets.worksFrom(zone, c(6, 1, 2), List.of(), drop, 4.5));
        fresh();
        field.atPoint = true;
        field.work = 8;
        run(1);
        // Урожай подобран по дороге.
        homing.worked();
        field.step = Homing.Step.ARRIVED;
        field.work = 0;
        run(1);
        run(101);
        field.step = Homing.Step.ARRIVED;
        run(1);
        field.work = 8;
        run(30);
        check("E: сбор куч — дело, паузы на минуту нет", field.trips.equals(List.of("field", "home", "field")));
    }

    static void outOfReach() {
        check("F: рядом достаём", Targets.canWork(c(0, 1, 0), c(3, 1, 0), 4.5));
        check("F: высоко не достаём", !Targets.canWork(c(0, 1, 0), c(3, 6, 0), 4.5));
        check("F: глубоко не достаём", !Targets.canWork(c(0, 6, 0), c(3, 1, 0), 4.5));
        check("F: предмет в яме не подбирается", !Targets.canPick(c(0, 1, 0), new Spot(1.3, -1, 0.5)));
        check("F: в воде канала подбирается", Targets.canPick(c(0, 1, 0), new Spot(1.3, 0.6, 0.5)));
        check("F: из такой клетки и не идём",
                Targets.value(c(0, 1, 0), List.of(c(1, 7, 0)), List.of(new Spot(1.3, -1, 0.5)), 4.5) == 0);
        // Как обход: ходит между двумя клетками, а куча всё лежит.
        Attempts<Object> misses = new Attempts<>();
        int visits = 0;
        while (!misses.hopeless(7, "drop", visits * 8L)) visits++;
        check("F: после нескольких заходов оставляем (" + visits + ")", visits >= 3 && visits < 20);
    }

    static void taps() {
        FakeKey forward = new FakeKey(), jump = new FakeKey(), back = new FakeKey(), sneak = new FakeKey();
        Legs legs = new Legs(forward, jump, back, sneak);
        legs.userSteers();
        back.user(true);
        back.user(false);
        check("G: нажатие «назад» короче тика", legs.userSteers() && !legs.userSteers());
        sneak.user(true);
        check("G: присед держат", legs.userSteers() && legs.userSteers());
        sneak.user(false);
        check("G: отпустили", !legs.userSteers());
    }

    static void point() {
        Rect zone = new Rect(0, 0, 0, 4, 0, 4);
        World w = new World().floor(-2, -2, 16, 8);
        check("H: по ровному дойти", answer(w, c(12, 1, 2), zone));
        w.put(12, 1, 2, FULL).put(12, 2, 2, FULL);
        check("H: со столба не сойти", !answer(w, c(12, 3, 2), zone));
        w = new World().floor(-2, -2, 16, 8);
        for (int x = 10; x <= 16; x++) {
            for (int z = -2; z <= 8; z++) w.put(x, 1, z, FULL).put(x, 2, z, FULL);
        }
        check("H: на уступ в два блока не залезть", !answer(w, c(12, 3, 2), zone));
        check("H: столб посреди поля", !answer(new World().floor(-2, -2, 8, 8).put(2, 1, 2, FULL).put(2, 2, 2, FULL),
                c(2, 3, 2), zone));
        check("H: нет зон рядом: не проверяем", PointCheck.of(w, c(200, 1, 2), List.of(zone)) == null);
    }

    static boolean answer(World w, Cell point, Rect zone) {
        PointCheck check = PointCheck.of(w, point, List.of(zone));
        Boolean result = null;
        for (int i = 0; i < 1000 && result == null; i++) result = check.step(256);
        return result;
    }

    static void accepted() {
        Attempts<String> attempts = new Attempts<>();
        boolean banned = false;
        // Творческий режим с мукой: тот же блок и та же мука раз за разом, но сервер принимает.
        for (int i = 0; i < 100; i++) {
            banned |= attempts.hopeless("a", "ripe 64", i * 12L);
            attempts.accepted("a");
        }
        check("I: принятый сбор обнуляет счёт", !banned);
        for (int i = 0; i < 100 && !banned; i++) banned = attempts.hopeless("a", "ripe 64", 2000 + i * 12L);
        check("I: непринятый по-прежнему оставляем", banned);
    }

    static void cache() {
        FloorCache cache = new FloorCache();
        int[] asked = {0};
        boolean[] open = {true};
        FloorCache.Source source = (x, y, z) -> {
            asked[0]++;
            return open[0];
        };
        for (int tick = 0; tick < 50; tick++) {
            for (int x = 0; x < 64; x++) {
                for (int z = 0; z < 64; z++) cache.flat(source, x, 1, z, tick, 0, 0);
            }
        }
        // Всё поле один раз и 4×4 клетки у игрока каждый тик.
        check("J: поле разбирается один раз (" + asked[0] + ")", asked[0] == 4096 + 49 * 16);
        open[0] = false;
        check("J: рядом с игроком всегда заново", !cache.flat(source, 2, 1, 2, 50, 0, 0));
        check("J: вдали помним", cache.flat(source, 30, 1, 30, 50, 0, 0));
        cache.changed(30, 0, 30);
        check("J: изменился блок под ногами", !cache.flat(source, 30, 1, 30, 50, 0, 0));
        cache.changed(41, 1, 40);
        check("J: и по соседству", !cache.flat(source, 40, 1, 40, 50, 0, 0));
        check("J: через срок заново", !cache.flat(source, 50, 1, 50, 300, 0, 0));
    }
}
