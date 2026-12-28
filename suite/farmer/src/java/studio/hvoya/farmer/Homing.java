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

        /** То же, но без зон, которые обход только что осмотрел. */
        int otherWork();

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
    /** После неудачи пауза удваивается, но не более чем столько раз. */
    private static final int DOUBLINGS = 3;

    /** Что-то делали на поле после последнего ухода: только тогда есть откуда возвращаться. */
    private boolean armed;
    private boolean home;
    /** Вышли с точки за работой: пока не вернулись, обход зоны ходит и рядом с точкой. */
    private boolean outing;
    private boolean outingWorked;
    private boolean toldNoWayHome;
    private boolean toldNoWayField;
    private int homeFails;
    private int fieldFails;
    /** Дороги домой не нашлось: стоим и пробуем снова после паузы. */
    private boolean stranded;
    private long homeRetryAt;
    /** Делали дело или подобрали урожай с начала перехода. */
    private boolean tripWorked;
    /** Умерли: пока игрок сам не взялся за управление, никуда не идём. */
    private boolean dead;
    private long holdUntil;
    private long hurtUntil;
    private long retryAt;
    private long nextLook;
    private long quietSince = -1;
    private long workSince = -1;

    void reset() {
        armed = outing = false;
        forgetFailures();
        holdUntil = hurtUntil = retryAt = nextLook = 0;
        quietSince = workSince = -1;
    }

    private void forgetFailures() {
        toldNoWayHome = toldNoWayField = stranded = false;
        homeFails = fieldFails = 0;
    }

    /** Смерть: всё забываем, и после возрождения сами с места не трогаемся. */
    void died() {
        reset();
        dead = true;
    }

    /** Мод включили заново. */
    void resume() {
        dead = false;
    }

    /** Идём на поле или работаем там, выйдя с точки. */
    boolean outing() {
        return outing;
    }

    /** Точку поставили заново или убрали. */
    void pointChanged() {
        outing = false;
        forgetFailures();
        retryAt = 0;
        workSince = -1;
    }

    /** Фермер сделал дело. */
    void worked() {
        armed = true;
        outingWorked = true;
        tripWorked = true;
        stranded = false;
        quietSince = -1;
    }

    /** Открыли меню, доламываем тыкву и тому подобное: тишину отсчитываем заново. */
    void interrupted() {
        quietSince = -1;
    }

    /** Игрок взял управление: отдаём сразу и сами к точке не уводим, пока снова не поработаем. */
    void userInput(long now, Body body) {
        holdUntil = now + INPUT_HOLD;
        armed = outing = stranded = dead = false;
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
        if (!walk || dead) {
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
            outing = stranded = false;
            quietSince = -1;
            body.zoneTick();
            return;
        }
        if (body.tripActive()) {
            follow(now, body);
            return;
        }
        if (stranded) {
            if (body.atPoint()) {
                stranded = false;
            } else if (now >= homeRetryAt) {
                stranded = false;
                start(true, body);
                return;
            }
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
        boolean empty = outing && !outingWorked;
        if (empty) retryAt = now + WORK_WAITS;
        armed = outing = false;
        quietSince = -1;
        body.zoneStop();
        // Здесь всё, а на другом поле есть работа: идём сразу туда, без крюка через точку.
        start(empty || now < retryAt || body.otherWork() == 0, body);
    }

    private void start(boolean toPoint, Body body) {
        home = toPoint;
        tripWorked = false;
        body.startTrip(toPoint);
    }

    private static long pause(int fails) {
        return (long) WORK_WAITS << Math.min(fails - 1, DOUBLINGS);
    }

    private void follow(long now, Body body) {
        switch (body.tripTick()) {
            case ARRIVED -> {
                if (home) {
                    toldNoWayHome = false;
                    homeFails = 0;
                } else {
                    toldNoWayField = false;
                    fieldFails = 0;
                }
                // Пришли на поле: даём обходу зоны поработать, прежде чем снова уходить.
                armed = outing = !home;
                // Урожай, подобранный ещё по дороге, тоже сделанное дело.
                outingWorked = !home && tripWorked;
                quietSince = -1;
                body.arrived();
            }
            case FAILED -> {
                armed = outing = false;
                if (home) {
                    stranded = true;
                    homeRetryAt = now + pause(++homeFails);
                    retryAt = Math.max(retryAt, homeRetryAt);
                    if (!toldNoWayHome) body.noWay(true);
                    toldNoWayHome = true;
                } else {
                    retryAt = now + pause(++fieldFails);
                    if (!toldNoWayField) body.noWay(false);
                    toldNoWayField = true;
                    // Не остаёмся стоять на полпути.
                    if (!body.atPoint()) start(true, body);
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
        start(false, body);
    }
}
