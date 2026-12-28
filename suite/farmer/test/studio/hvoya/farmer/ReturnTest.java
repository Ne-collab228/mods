package studio.hvoya.farmer;

import java.util.ArrayList;
import java.util.List;

/** Когда уходить и возвращаться, чьи клавиши, двери и безнадёжные дела — на выдуманном мире. */
public class ReturnTest {
    static int failures, total;

    static void check(String what, boolean ok) {
        total++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + what);
        }
    }

    static final class Field implements Homing.Body {
        Homing.Zone zone = Homing.Zone.NOTHING;
        Homing.Step step = Homing.Step.WALKING;
        boolean atPoint, trip;
        int other, work, zoneStops, suspended, cancels, noWay;
        final List<String> trips = new ArrayList<>();

        public Homing.Zone zoneTick() { return zone; }
        public void zoneStop() { zoneStops++; }
        public boolean zoneMoving() { return false; }
        public boolean atPoint() { return atPoint; }
        public int fieldWork() { return work; }
        public int otherWork() { return other; }
        public void startTrip(boolean home) { trip = true; trips.add(home ? "home" : "field"); }
        public boolean tripActive() { return trip; }
        public Homing.Step tripTick() {
            if (step != Homing.Step.WALKING) {
                trip = false;
                atPoint = step == Homing.Step.ARRIVED && trips.get(trips.size() - 1).equals("home");
            }
            return step;
        }
        public void tripSuspend() { suspended++; }
        public void tripCancel() { if (trip) cancels++; trip = false; }
        public void arrived() { }
        public void noWay(boolean home) { noWay++; }
    }

    static final Homing homing = new Homing();
    static Field field = new Field();
    static long now;

    static void run(int ticks) {
        for (int i = 0; i < ticks; i++) homing.tick(++now, true, true, 8, field);
    }

    static void fresh() {
        homing.reset();
        field = new Field();
        now = 1000;
    }

    public static void main(String[] args) {
        leaving();
        input();
        keys();
        damage();
        doors();
        hopeless();
        System.out.println("возврат: " + (total - failures) + "/" + total);
        if (failures > 0) System.exit(1);
    }

    /** Пункт 2: не уходим, пока в зоне есть достижимое дело или урожай. */
    static void leaving() {
        fresh();
        homing.worked();
        field.zone = Homing.Zone.MOVING;
        run(600);
        check("пока обход идёт за урожаем, не уходим", field.trips.isEmpty());
        field.zone = Homing.Zone.NOTHING;
        run(99);
        field.zone = Homing.Zone.MOVING;
        run(1);
        field.zone = Homing.Zone.NOTHING;
        run(99);
        check("новая цель сбрасывает отсчёт тишины", field.trips.isEmpty());
        field.zone = Homing.Zone.NOT_RUN;
        run(300);
        check("пока обход не искал цель, не уходим", field.trips.isEmpty());
        field.zone = Homing.Zone.NOTHING;
        run(101);
        check("тихо 5 секунд: к точке", field.trips.equals(List.of("home")));
        field.step = Homing.Step.ARRIVED;
        run(1);

        // Туда-сюда не бегаем.
        field.work = 1;
        run(1000);
        check("ради одной культуры не выходим", field.trips.size() == 1);
        run(300);
        check("заждалась: выходим", field.trips.equals(List.of("home", "field")));
        field.step = Homing.Step.ARRIVED;
        field.work = 20;
        run(1);
        run(101);
        check("на поле делать нечего: домой", field.trips.equals(List.of("home", "field", "home")));
        run(1000);
        check("после пустого похода не выходим снова минуту", field.trips.size() == 3);
        field.step = Homing.Step.WALKING;
        run(300);
        check("потом выходим", field.trips.size() == 4);

        fresh();
        field.atPoint = true;
        field.work = 8;
        run(1);
        check("работы набралось: выходим сразу", field.trips.equals(List.of("field")));
        field.step = Homing.Step.FAILED;
        run(1);
        // Сорвавшись, идём обратно на точку.
        field.step = Homing.Step.ARRIVED;
        run(1);
        run(1100);
        check("дороги нет: молчим и ждём", field.noWay == 1 && field.trips.equals(List.of("field", "home")));
        field.step = Homing.Step.WALKING;
        run(200);
        check("повторяем, но не повторяем сообщение", field.trips.size() == 3 && field.noWay == 1);
    }

    /** Пункт 3: управление отдаётся сразу и три секунды не трогается. */
    static void input() {
        fresh();
        homing.worked();
        run(101);
        check("идём к точке", field.trip);
        field.zone = Homing.Zone.MOVING;
        homing.userInput(now, field);
        check("переход брошен в тот же тик", !field.trip && field.cancels == 1 && field.zoneStops > 0);
        int stops = field.zoneStops;
        run(59);
        check("три секунды обход не работает", field.zoneStops == stops + 59);
        run(5);
        check("потом обход снова работает", field.zoneStops == stops + 59);
        field.zone = Homing.Zone.NOTHING;
        run(1000);
        check("пока не поработали, к точке не уводим", field.trips.size() == 1);
        homing.worked();
        run(101);
        check("поработали: снова уводим", field.trips.size() == 2);
    }

    static final class FakeKey implements Legs.Key {
        boolean down;
        int clicks, released;

        public boolean isDown() { return down; }
        public void setDown(boolean value) {
            if (!value && down) released++;
            down = value;
        }
        public boolean consumeClick() {
            if (clicks == 0) return false;
            clicks--;
            return true;
        }
        void user(boolean pressed) {
            down = pressed;
            if (pressed) clicks++;
        }
    }

    /** Пункт 3: клавишу, которую держит игрок, не отпускаем. */
    static void keys() {
        FakeKey forward = new FakeKey();
        FakeKey jump = new FakeKey();
        Legs legs = new Legs(forward, jump);
        legs.press(true, false);
        check("мод жмёт вперёд", forward.down && !legs.userSteers());
        forward.user(true);
        check("игрок взялся за вперёд", legs.userSteers());
        legs.release();
        check("его клавиша осталась нажатой", forward.down && forward.released == 0);
        legs.press(false, false);
        check("и после повторного отпускания", forward.down);
        check("пока держит — это управление", legs.userSteers());
        forward.user(false);
        check("отпустил — управления нет", !legs.userSteers());

        legs.press(true, false);
        forward.user(true);
        legs.release();
        check("отпускание раньше проверки тоже не трогает", forward.down && legs.userSteers());
        forward.user(false);
        legs.userSteers();

        legs.press(true, true);
        legs.release();
        check("свои клавиши отпускаем", !forward.down && !jump.down);
        jump.user(true);
        legs.press(true, false);
        check("чужой прыжок не отпускаем", jump.down && legs.userSteers());
        jump.user(false);
        legs.userSteers();
        forward.user(true);
        forward.user(false);
        forward.clicks = 1;
        check("короткое нажатие замечено", legs.userSteers() && !legs.userSteers());
    }

    /** Пункт 6: после урона переход продолжается. */
    static void damage() {
        fresh();
        homing.worked();
        run(101);
        homing.hurt(now, field);
        check("урон: стоим, дорогу помним", field.trip && field.suspended == 1 && field.cancels == 0);
        field.step = Homing.Step.ARRIVED;
        run(150);
        homing.hurt(now, field);
        run(199);
        check("10 секунд от последнего урона стоим", field.trip);
        run(2);
        check("потом доходим", !field.trip && field.atPoint);
        fresh();
        homing.worked();
        run(101);
        homing.hurt(now, field);
        homing.userInput(now, field);
        run(400);
        check("игрок вмешался после урона: переход брошен", !field.trip && field.trips.size() == 1);
    }

    static final class Doorway implements Doors.World<String> {
        boolean open = true, inside, occupied, reach = true, click = true;
        int closed;

        public boolean isOpen(String door) { return open; }
        public boolean inDoorway(String door) { return inside; }
        public boolean occupied(String door) { return occupied; }
        public boolean inReach(String door) { return reach; }
        public boolean canClick() { return click; }
        public void close(String door) {
            closed++;
            open = false;
        }
    }

    /** Пункт 6: открытую нами дверь закрываем и после прерванного перехода. */
    static void doors() {
        Doors<String> doors = new Doors<>();
        Doorway w = new Doorway();
        doors.opened("d");
        doors.tick(w, true, true);
        check("идём и ещё не прошли: не закрываем", w.closed == 0);
        w.inside = true;
        doors.tick(w, true, true);
        w.inside = false;
        w.occupied = true;
        doors.tick(w, true, true);
        check("кто-то в проёме: ждём", w.closed == 0);
        w.occupied = false;
        doors.tick(w, true, true);
        check("прошли: закрываем", w.closed == 1 && doors.isEmpty());

        w = new Doorway();
        doors.opened("d");
        w.click = false;
        doors.tick(w, false, true);
        check("переход прерван, но щёлкать нельзя: ждём", w.closed == 0 && !doors.isEmpty());
        w.click = true;
        w.occupied = true;
        doors.tick(w, false, true);
        check("стоим в двери: ждём", w.closed == 0);
        w.occupied = false;
        doors.tick(w, false, true);
        check("переход прерван: закрываем", w.closed == 1 && doors.isEmpty());

        w = new Doorway();
        doors.opened("d");
        w.reach = false;
        doors.tick(w, false, true);
        check("уже не достать: забываем", w.closed == 0 && doors.isEmpty());
        w = new Doorway();
        doors.opened("d");
        doors.tick(w, false, false);
        check("настройка выключена: не трогаем", w.closed == 0 && doors.isEmpty());
        w = new Doorway();
        w.open = false;
        doors.opened("d");
        doors.tick(w, false, true);
        check("уже закрыта: не щёлкаем", w.closed == 0 && doors.isEmpty());
    }

    /** Пункт 7: дело, которое не получается, перестаёт считаться работой. */
    static void hopeless() {
        Attempts<String> attempts = new Attempts<>();
        long t = 0;
        while (!attempts.hopeless("a", "ripe", t)) t += 3;
        check("место в привате оставляем через 3 секунды (" + t + ")", t >= 60 && t <= 70);
        t = 0;
        int tries = 0;
        while (!attempts.hopeless("e", "air", t)) {
            t += 40;
            tries++;
        }
        check("при редких попытках — после трёх (" + tries + ")", tries == 3);
        boolean banned = false;
        for (int i = 0; i < 40; i++) {
            // Мука тратится, рост виден, тростник растёт долго, ответ сервера опаздывает на секунду.
            banned |= attempts.hopeless("b", "ripe, муки " + (64 - i), i * 20);
            banned |= attempts.hopeless("c", "age " + i / 5, i * 4);
            banned |= attempts.hopeless("d", "cane", i * 1000);
        }
        check("обычная работа не запрещается", !banned);

        // Как в фермере: место в привате то и дело «работа», пока его не оставят.
        fresh();
        attempts.clear();
        long leftUntil = 0;
        for (int i = 0; i < 600; i++) {
            if (now >= leftUntil && i % 10 == 0) {
                // Посадка в ту же клетку между сборами не сбивает счёт.
                attempts.hopeless("plant", "air", now);
                if (attempts.hopeless("harvest", "ripe", now)) leftUntil = now + Attempts.LEAVE;
                else homing.worked();
            }
            run(1);
        }
        check("после неудач уходим к точке", field.trips.equals(List.of("home")));
        check("место оставлено на три минуты", leftUntil - now > 3000);
    }
}
