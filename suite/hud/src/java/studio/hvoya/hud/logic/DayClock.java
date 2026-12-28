package studio.hvoya.hud.logic;

/**
 * Идёт ли суточный цикл. Пока не видели, что время суток движется, считаем, что неизвестно, — и таймер
 * не показываем: так в мире с остановленным временем он не мелькает ни при входе, ни после /time set.
 */
public final class DayClock {
    /** Две секунды без движения — сервер за это время уже дважды прислал бы время. */
    public static final int FROZEN_TICKS = 40;
    /** Столько обычных шагов подряд — и цикл идёт. */
    private static final int STEPS = 5;
    /** Шаг больше — это перевод времени (/time set, сон), а не ход. */
    private static final int LONGEST_STEP = 20;
    /**
     * Скачок больше этого забывает увиденное: до первого пакета времени клиент сам крутит сутки, даже
     * если на сервере они стоят, а сразу после «стоп» и /time set эти шаги уже ничего не значат.
     * Обычные поправки от сервера при лагах меньше.
     */
    private static final int JUMP = 200;

    private boolean started;
    private long day;
    private long movedAt;
    private int steps;

    public void tick(long dayTime, long gameTime) {
        long step = dayTime - day;
        if (!started || gameTime < movedAt || Math.abs(step) > JUMP) {
            started = true;
            movedAt = gameTime;
            steps = 0;
        } else if (step > 0 && step <= LONGEST_STEP) {
            movedAt = gameTime;
            steps = Math.min(STEPS, steps + 1);
        } else if (gameTime - movedAt >= FROZEN_TICKS) {
            steps = 0;
        }
        day = dayTime;
    }

    public boolean running() {
        return steps >= STEPS;
    }

    public void reset() {
        started = false;
        steps = 0;
    }
}
