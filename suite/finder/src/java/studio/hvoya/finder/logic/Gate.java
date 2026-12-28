package studio.hvoya.finder.logic;

/**
 * Связывает открывшееся окно с блоком, по которому игрок щёлкнул. Сервер отвечает не сразу, поэтому
 * считаем щелчки без ответа. Если они по одному и тому же блоку, каждое окно — его. Если по разным или
 * между ними было что-то ещё, чьё окно придёт, неизвестно: не запоминаем ничего, пока всё не прояснится.
 */
public class Gate<T> {
    /** Сколько тиков ждём окно: хватает и для плохой связи. Забыть раньше — отдать чужое окно новому щелчку. */
    public static final int TIMEOUT = 200;
    /** Сколько тиков после щелчка по сущности окно может быть её. */
    public static final int FOREIGN = 40;

    private T target;
    private int unanswered;
    private long at;
    private boolean mixed;
    private long foreignUntil;

    private void expire(long tick) {
        if (tick < at || tick - at > TIMEOUT) reset();
    }

    public void click(T clicked, long tick) {
        expire(tick);
        if (unanswered > 0 && !clicked.equals(target)) mixed = true;
        target = clicked;
        unanswered++;
        at = tick;
    }

    /** Щелчок не по контейнеру. */
    public void other(long tick) {
        expire(tick);
        if (unanswered > 0) mixed = true;
    }

    /** Щелчок по сущности: у неё может быть своё окно. */
    public void foreign(long tick) {
        other(tick);
        foreignUntil = tick + FOREIGN;
    }

    public void reset() {
        target = null;
        unanswered = 0;
        mixed = false;
    }

    /** Пришло окно: чьё оно; null, если уверенности нет. */
    public T take(long tick) {
        expire(tick);
        if (unanswered == 0) return null;
        T result = mixed || tick < foreignUntil ? null : target;
        if (--unanswered == 0) reset();
        return result;
    }
}
