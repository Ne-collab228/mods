import studio.hvoya.hud.logic.*;
import studio.hvoya.hud.logic.Layout.*;
import java.util.List;
import java.util.Set;

public class LogicTest {
    static int n;
    static void eq(Object expected, Object actual, String what) {
        n++;
        if (!expected.equals(actual)) throw new AssertionError(what + ": ждали " + expected + ", получили " + actual);
    }
    static final PendingBreaks.Seen GONE = PendingBreaks.Seen.GONE, SEEDLING = PendingBreaks.Seen.SEEDLING,
            GROWING = PendingBreaks.Seen.GROWING, RIPE = PendingBreaks.Seen.RIPE;

    static void pending() {
        eq(1500L, PendingBreaks.delay(0), "min delay");
        eq(3000L, PendingBreaks.delay(1000), "ping delay");
        eq(10000L, PendingBreaks.delay(60000), "max delay");

        PendingBreaks<Integer> p = new PendingBreaks<>();
        p.broke(1, 0, 1500);
        eq(0, p.tick(1000, k -> GONE), "too early");
        eq(1, p.tick(1500, k -> GONE), "accepted");
        eq(0, p.tick(9000, k -> GONE), "only once");

        p.broke(1, 0, 1500);
        eq(0, p.tick(100, k -> GONE), "predicted air");
        eq(0, p.tick(200, k -> RIPE), "server restored");
        eq(0, p.tick(1500, k -> RIPE), "rejected");

        // Защищённый участок: ломают снова и снова, растение каждый раз возвращается.
        int count = 0;
        for (int t = 0; t < 10000; t += 100) {
            count += p.broke(1, t, 1500);
            count += p.tick(t + 50, k -> RIPE);
        }
        count += p.tick(20000, k -> RIPE);
        eq(0, count, "spam in protected area");

        // То же с посадкой клиентом: саженец виден, но сервер возвращает зрелое.
        p.broke(1, 0, 1500);
        p.tick(50, k -> SEEDLING);
        eq(0, p.tick(1500, k -> RIPE), "rejected with replant");

        p.broke(1, 0, 1500);
        p.tick(50, k -> SEEDLING);
        eq(1, p.tick(1500, k -> SEEDLING), "replanted");

        // Фермер с костной мукой: вырастил и сломал снова до конца выдержки.
        p.broke(1, 0, 1500);
        p.tick(50, k -> SEEDLING);
        p.tick(100, k -> GROWING);
        p.tick(150, k -> RIPE);
        eq(1, p.broke(1, 200, 1500), "first confirmed by regrowth");
        eq(1, p.tick(2000, k -> GONE), "second");

        p.broke(1, 0, 1500);
        p.tick(100, k -> GROWING);
        eq(1, p.tick(1500, k -> RIPE), "regrown ripe");

        p.broke(1, 0, 1500);
        p.broke(2, 0, 1500);
        eq(2, p.acceptAll(), "level change");
        p.broke(1, 0, 1500);
        p.clear();
        eq(0, p.tick(9000, k -> GONE), "cleared");
    }

    static void clockAndWarnings() {
        // Обычный мир: таймер появляется через несколько тиков.
        DayClock c = new DayClock();
        for (int t = 0; t <= 4; t++) c.tick(1000 + t, t);
        eq(false, c.running(), "unknown at first");
        c.tick(1005, 5);
        eq(true, c.running(), "running");
        c.tick(13000, 6);
        eq(false, c.running(), "unknown again after time set");
        for (int t = 7; t <= 11; t++) c.tick(13000 + t - 6, t);
        eq(true, c.running(), "running again within a few ticks");
        c.tick(12990, 12);
        eq(true, c.running(), "small server correction");
        for (int t = 13; t < 51; t++) c.tick(12990, t);
        eq(true, c.running(), "short pause");
        c.tick(12990, 51);
        eq(false, c.running(), "stopped");
        // Остановленный цикл: ни при входе, ни после /time set таймер не мелькает.
        c.reset();
        boolean shown = false;
        for (int t = 0; t < 300; t++) {
            c.tick(t < 2 ? 0 : t < 100 ? 6000 : t < 200 ? 18000 : 18001, t);
            shown |= c.running();
        }
        eq(false, shown, "frozen world never shows");
        // Вход: пока не пришло время с сервера, клиент крутит сутки сам. Возраст мира почти не изменился.
        c.reset();
        for (int t = 0; t <= 8; t++) c.tick(t, t);
        for (int t = 9; t < 100; t++) {
            c.tick(18000, t);
            eq(false, c.running(), "join, tick " + t);
        }
        // Цикл выключили и сразу перевели время: прежний ход не в счёт.
        c.reset();
        for (int t = 0; t <= 8; t++) c.tick(1000 + t, t);
        c.tick(1008, 9);
        c.tick(18000, 10);
        eq(false, c.running(), "stop, then time set");

        WarnBook b = new WarnBook();
        eq(true, b.warn("pick", 100), "first");
        eq(false, b.warn("pick", 100), "again after switch");
        for (int d = 101; d < 160; d++) eq(false, b.warn("pick", d), "wearing");
        eq(true, b.warn("axe", 100), "other tool");
        b.repaired(Set.of(), Set.of("pick"));
        eq(false, b.warn("pick", 159), "put away or still low");
        b.repaired(Set.of("pick"), Set.of("pick"));
        eq(false, b.warn("pick", 159), "a healthy twin does not reset");
        b.repaired(Set.of("pick"), Set.of());
        eq(true, b.warn("pick", 159), "repaired, worn again");
    }

    static boolean clean(List<Rect> rects, int sw, int sh) {
        for (int i = 0; i < rects.size(); i++) {
            Rect a = rects.get(i);
            if (a.width() == 0) continue;
            if (a.x() < 0 || a.y() < 0 || a.x() + a.width() > sw || a.y() + a.height() > sh) return false;
            for (int j = i + 1; j < rects.size(); j++) {
                if (rects.get(j).width() > 0 && Layout.overlap(a, rects.get(j))) return false;
            }
        }
        return true;
    }

    static void overlapShrinkSwitch() {
        // Два свободных блока рядом на большом экране; после смены масштаба доли сводят их внахлёст.
        Rect a = new Rect(300, 100, 100, 30), b = new Rect(402, 100, 100, 30);
        Placement pa = Layout.placementOf(a, 960, 540), pb = Layout.placementOf(b, 960, 540);
        List<Box> boxes = List.of(new Box(pa, 100, 30), new Box(pb, 100, 30));
        eq(List.of(a, b), Layout.arrange(boxes, 960, 540), "unchanged while they fit");
        List<Rect> small = Layout.arrange(boxes, 320, 240);
        eq(true, clean(small, 320, 240), "pushed apart " + small);
        eq(true, small.get(1).width() == 100, "not shrunk");
        eq(List.of(a, b), Layout.arrange(boxes, 960, 540), "saved places intact");
        // Свободный блок не должен лечь на угловой.
        Placement free = new Placement(Anchor.FREE, 0, 0);
        List<Rect> r = Layout.arrange(List.of(new Box(free, 80, 20), new Box(Placement.corner(Anchor.TOP_LEFT), 100, 30)),
                640, 360);
        eq(new Rect(4, 4, 100, 30), r.get(1), "corner stays");
        eq(true, clean(r, 640, 360), "free moved");

        // Масштаб 200 % в узком окне: шесть строк прочности не залезают на хотбар.
        Rect hotbar = new Rect(160 - 122, 240 - 62, 244, 62);
        Box tall = new Box(Placement.corner(Anchor.BOTTOM_RIGHT), 100, 216);
        Rect d = Layout.arrange(List.of(tall), 320, 240).get(0);
        eq(false, Layout.overlap(d, hotbar), "above hotbar " + d);
        eq(true, d.width() > 50 && d.width() < 100 && d.height() == 178, "shrunk " + d);
        eq(0, Layout.arrange(List.of(tall), 320, 150).get(0).width(), "hidden when too small");
        Rect top = Layout.arrange(List.of(new Box(Placement.corner(Anchor.TOP_RIGHT), 100, 216)), 320, 240).get(0);
        eq(false, Layout.overlap(top, hotbar), "top corner too");
        for (int sw = 320; sw <= 960; sw += 40) {
            for (int sh = 180; sh <= 540; sh += 20) {
                List<Rect> all = Layout.arrange(List.of(new Box(Placement.corner(Anchor.TOP_LEFT), 200, 76),
                        new Box(Placement.corner(Anchor.TOP_LEFT), 150, 30), tall,
                        new Box(Placement.corner(Anchor.BOTTOM_LEFT), 120, 40)), sw, sh);
                if (!clean(all, sw, sh)) throw new AssertionError("overlap " + sw + "x" + sh + " " + all);
                for (Rect rect : all) {
                    if (rect.width() > 0 && Layout.overlap(rect, new Rect(sw / 2 - 122, sh - 62, 244, 62))) {
                        throw new AssertionError("hotbar " + sw + "x" + sh + " " + all);
                    }
                }
            }
        }
        n++;

        Placement corner = Placement.corner(Anchor.BOTTOM_RIGHT);
        Rect now = new Rect(596, 250, 40, 100);
        Placement started = Layout.switchTo(Anchor.FREE, corner, null, now, 640, 360);
        eq(now, Layout.arrange(List.of(new Box(started, 40, 100)), 640, 360).get(0), "free starts in place");
        eq(corner, Layout.switchTo(Anchor.BOTTOM_RIGHT, started, started, now, 640, 360), "to corner");
        Placement dragged = new Placement(Anchor.FREE, 0.3, 0.7);
        eq(dragged, Layout.switchTo(Anchor.FREE, corner, dragged, now, 640, 360), "remembered");
        eq(new Placement(Anchor.FREE, 1, 1), Layout.switchTo(Anchor.FREE, corner, null, null, 640, 360), "hidden block");
    }

    static void steady() {
        SteadyWidths w = new SteadyWidths();
        eq(104, w.of("c", 99), "rounded up");
        eq(104, w.of("c", 104), "same");
        eq(104, w.of("c", 81), "small shrink ignored");
        eq(112, w.of("c", 106), "grows at once");
        eq(64, w.of("c", 60), "clear shrink");
        w.reset();
        eq(64, w.of("c", 58), "after reset");

        // 320×240, 200 %: ширина координат дрожит, а решение о прочности не меняется.
        for (int base = 90; base <= 170; base++) {
            SteadyWidths widths = new SteadyWidths();
            widths.of("coords", base + 12);
            Rect first = null;
            for (int i = 0; i < 40; i++) {
                int width = base + new int[] {0, 6, 12, 6}[i % 4];
                Rect d = Layout.arrange(List.of(
                        new Box(Placement.corner(Anchor.TOP_LEFT), widths.of("coords", width) * 2, 80),
                        new Box(Placement.corner(Anchor.BOTTOM_RIGHT), 100, 216)), 320, 240).get(1);
                if (first == null) first = d;
                if (!first.equals(d)) throw new AssertionError("blink at " + base + ": " + first + " " + d);
            }
        }
        n++;
    }

    public static void main(String[] a) {
        eq("0:00", TimeFormat.clock(0), "zero");
        eq("9:59", TimeFormat.clock(599), "min");
        eq("1:02:03", TimeFormat.clock(3723), "hour");
        eq(1200L, TimeFormat.secondsUntilDawn(0), "full day");
        eq(1200L, TimeFormat.secondsUntilDawn(24000), "wrap");
        eq(1L, TimeFormat.secondsUntilDawn(23999), "last tick");
        eq(550L, TimeFormat.secondsUntilDawn(24000 * 5 + 13000), "later day");
        eq(false, TimeFormat.isNight(12541), "day");
        eq(true, TimeFormat.isNight(12542), "night");
        eq(true, TimeFormat.isNight(-1), "negative");

        HarvestWindow w = new HarvestWindow();
        long h = HarvestWindow.WINDOW_MILLIS;
        w.add(0); w.add(100); w.add(600);
        eq(3, w.lastHour(600), "hour");
        eq(3, w.lastHour(h - 1), "edge in");
        eq(2, w.lastHour(h), "edge out");
        eq(0, w.lastHour(h + 600), "all out");
        eq(3L, w.total(), "total");
        w.reset();
        eq(0L, w.total(), "reset");
        pending();
        clockAndWarnings();
        overlapShrinkSwitch();
        steady();

        eq(10, Wear.left(100, 90), "left");
        eq(true, Wear.isLow(100, 90, 10), "low");
        eq(false, Wear.isLow(100, 89, 10), "not low");
        eq(false, Wear.isLow(0, 0, 10), "no durability");
        eq(0xFF00FF40, Wear.color(100, 0), "green");
        eq(0xFFFF0040, Wear.color(100, 100), "red");

        eq("south", Navigation.side(0), "s");
        eq("west", Navigation.side(90), "w");
        eq("north", Navigation.side(-180), "n");
        eq("east", Navigation.side(-90), "e");
        eq("north", Navigation.side(540), "wrap");
        eq("+X", Navigation.axis(270), "axis");
        eq(-1L, Navigation.toNether(-1), "nether floor");
        eq(100L, Navigation.toNether(800.9), "nether");
        eq(-8L, Navigation.toOverworld(-1), "over");

        Placement tl = Placement.corner(Anchor.TOP_LEFT), br = Placement.corner(Anchor.BOTTOM_RIGHT);
        List<Rect> r = Layout.arrange(List.of(new Box(tl, 100, 30), new Box(tl, 50, 10), new Box(br, 40, 20),
                new Box(br, 40, 10)), 640, 360);
        eq(new Rect(4, 4, 100, 30), r.get(0), "first");
        eq(new Rect(4, 36, 50, 10), r.get(1), "stack down");
        eq(new Rect(596, 336, 40, 20), r.get(2), "bottom right");
        eq(new Rect(596, 324, 40, 10), r.get(3), "stack up");
        // Узкий экран 320×240: блок шириной 60 задевает хотбар и поднимается.
        r = Layout.arrange(List.of(new Box(br, 60, 100), new Box(br, 30, 10)), 320, 240);
        eq(new Rect(256, 240 - 62 - 100, 60, 100), r.get(0), "above hotbar");
        eq(true, r.get(1).y() + 10 <= r.get(0).y(), "no overlap");
        // Свободное место: сохранили и восстановили то же самое.
        Rect dragged = new Rect(200, 120, 80, 20);
        Placement p = Layout.placementOf(dragged, 640, 360);
        eq(Anchor.FREE, p.anchor(), "free");
        eq(dragged, Layout.arrange(List.of(new Box(p, 80, 20)), 640, 360).get(0), "round trip");
        eq(Anchor.TOP_RIGHT, Layout.placementOf(new Rect(556, 4, 80, 20), 640, 360).anchor(), "to corner");
        Rect big = Layout.arrange(List.of(new Box(new Placement(Anchor.FREE, 5, -3), 80, 20)), 640, 360).get(0);
        eq(new Rect(560, 0, 80, 20), big, "clamped");
        eq(new Rect(4, 4, 80, 20), Layout.snap(new Rect(7, 1, 80, 20), List.of(), 640, 360), "snap edge");
        eq(new Rect(100, 122, 80, 20), Layout.snap(new Rect(103, 119, 80, 20),
                List.of(new Rect(100, 100, 50, 20)), 640, 360), "snap block");
        eq(new Rect(200, 200, 80, 20), Layout.snap(new Rect(200, 200, 80, 20), List.of(), 640, 360), "no snap");
        System.out.println("OK " + n + " проверок");
    }
}
