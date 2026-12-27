package studio.hvoya.farmer;

/**
 * Когда ходить по зоне, когда уходить к точке возврата и когда с неё выходить.
 * Только решения: сами ноги, дороги и мир — в Body, поэтому проверяется без игры.
 */
final class Homing {
    /** Что сделал обход зоны: идёт, не нашёл достижимого дела или ещё не искал. */
    enum Zone { MOVING, NOTHING, NOT_RUN }

    enum Step { WALKING, ARRIVED, FAILED }

    interface Body {
        Zone zoneTick();

        void zoneStop();

        boolean zoneMoving();

        boolean atPoint();

        /** Сколько дел и куч урожая ждёт в зонах. */
        int fieldWork();

        /** home — к точке, иначе на поле. */
        void startTrip(boolean home);

        boolean tripActive();

        Step tripTick();

        /** Остановиться, но дорогу не забывать. */
        void tripSuspend();

        void tripCancel();

        void arrived();

        void noWay(boolean home);
    }

    /** Три секунды после последнего нажатия игрока никуда не идём. */
    static final int INPUT_HOLD = 60;
    /** Десять секунд без урона, и прерванный переход продолжается. */
    static final int HURT_HOLD = 200;
    /** Столько обход зоны должен ничего не находить, прежде чем уходить. */
    static final int QUIET = 100;
    /** Работы меньше порога, но ждёт уже столько: идём и за ней. И пауза после неудачного похода. */
    static final int WORK_WAITS = 1200;
    private static final int LOOK_EVERY = 20;

    /** Что-то делали на поле после последнего ухода: только тогда есть откуда возвращаться. */
    private boolean armed;
    private boolean home;
    /** Вышли с точки за работой: пока не вернулись, обход зоны ходит и рядом с точкой. */
    private boolean outing;
    private boolean outingWorked;
    private boolean toldNoWay;
    private long holdUntil;
    private long hurtUntil;
    private long retryAt;
    private long nextLook;
    private long quietSince = -1;
    private long workSince = -1;

    void reset() {
        armed = outing = toldNoWay = false;
        holdUntil = hurtUntil = retryAt = nextLook = 0;
        quietSince = workSince = -1;
    }

    /** Точку поставили заново или убрали. */
    void pointChanged() {
        outing = toldNoWay = false;
        retryAt = 0;
        workSince = -1;
    }

    /** Фермер сделал дело. */
    void worked() {
        armed = true;
        outingWorked = true;
        quietSince = -1;
    }

    /** Открыли меню, доламываем тыкву и тому подобное: тишину отсчитываем заново. */
    void interrupted() {
        quietSince = -1;
    }

    /** Игрок взял управление: отдаём сразу и сами к точке не уводим, пока снова не поработаем. */
    void userInput(long now, Body body) {
        holdUntil = now + INPUT_HOLD;
        armed = outing = false;
        quietSince = workSince = -1;
        body.tripCancel();
        body.zoneStop();
    }

    void hurt(long now, Body body) {
        hurtUntil = now + HURT_HOLD;
        quietSince = -1;
        body.tripSuspend();
        body.zoneStop();
    }

    /** returns — возврат включён и точка отмечена. */
    void tick(long now, boolean walk, boolean returns, int returnAfter, Body body) {
        if (!walk) {
            body.tripCancel();
            body.zoneStop();
            quietSince = -1;
            return;
        }
        if (now < holdUntil || now < hurtUntil) {
            body.zoneStop();
            quietSince = -1;
            return;
        }
        if (!returns) {
            body.tripCancel();
            outing = false;
            quietSince = -1;
            body.zoneTick();
            return;
        }
        if (body.tripActive()) {
            follow(now, body);
            return;
        }
        if (!outing && !body.zoneMoving() && body.atPoint()) {
            armed = false;
            quietSince = -1;
            body.zoneStop();
            lookAtField(now, returnAfter, body);
            return;
        }
        Zone zone = body.zoneTick();
        if (zone != Zone.NOTHING) {
            quietSince = -1;
            return;
        }
        if (quietSince < 0) quietSince = now;
        if (!(armed || outing) || now - quietSince < QUIET) return;
        // Сходили впустую: не бегаем туда-сюда.
        if (outing && !outingWorked) retryAt = now + WORK_WAITS;
        armed = outing = false;
        quietSince = -1;
        home = true;
        body.zoneStop();
        body.startTrip(true);
    }

    private void follow(long now, Body body) {
        switch (body.tripTick()) {
            case ARRIVED -> {
                toldNoWay = false;
                // Пришли на поле: даём обходу зоны поработать, прежде чем снова уходить.
                armed = outing = !home;
                outingWorked = false;
                quietSince = -1;
                body.arrived();
            }
            case FAILED -> {
                armed = outing = false;
                retryAt = now + WORK_WAITS;
                if (!toldNoWay) {
                    toldNoWay = true;
                    body.noWay(home);
                }
            }
            case WALKING -> { }
        }
    }

    /** Стоим у точки: уходим на поле, только когда работы набралось или она заждалась. */
    private void lookAtField(long now, int returnAfter, Body body) {
        if (now < nextLook || now < retryAt) return;
        nextLook = now + LOOK_EVERY;
        int count = body.fieldWork();
        if (count == 0) {
            workSince = -1;
            return;
        }
        if (workSince < 0) workSince = now;
        if (count < returnAfter && now - workSince < WORK_WAITS) return;
        workSince = -1;
        home = false;
        body.startTrip(false);
    }
}
