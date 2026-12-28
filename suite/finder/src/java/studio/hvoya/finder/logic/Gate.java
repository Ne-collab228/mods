package studio.hvoya.finder.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Связывает открывшееся окно с блоком, по которому игрок щёлкнул. Сервер отвечает не сразу и по порядку,
 * поэтому держим список щелчков без ответа. Окно отдаётся блоку, только если ждущие щелчки, которым оно
 * подходит по виду, размеру и названию, все по нему; иначе не запоминаем ничего.
 *
 * <p>Щелчок перестаёт ждать, когда сервер его отработал без окна (закрытый замком сундук): на каждый
 * щелчок он шлёт подтверждение и состояние блока, и окно всегда раньше состояния блока. Подтверждение
 * одно такого не доказывает: переводчики протокола для старых серверов отвечают им сразу.
 */
public class Gate<T> {
    /** Сколько тиков ждём щелчок, на который сервер вообще не ответил: дольше него связь не живёт. */
    public static final int TIMEOUT = 600;
    /** То же для щелчка, у которого нет номера (использование предмета в воздух). */
    public static final int OTHER = 40;
    /** Запас после ответа сервера: плагин может открыть окно чуть позже. */
    public static final int LATE = 10;
    /** Есть подтверждение, а состояния блока так и не было: для серверов, которые его не присылают. */
    public static final int NO_UPDATE = 60;
    /** Сколько тиков после щелчка по сущности окно может быть её. */
    public static final int FOREIGN = 40;

    private static final class Click<T> {
        final T target;
        final long at;
        int sequence = -1;
        long acked = -1, updated = -1;

        Click(T target, long at) {
            this.target = target;
            this.at = at;
        }

        /** @param states этот сервер присылает состояние блока после щелчка */
        boolean dead(long tick, boolean states) {
            if (tick < at) return true;
            if (acked >= 0) {
                // У щелчка не по контейнеру состояние блока не ждём.
                if (target == null || updated >= 0) return tick - Math.max(acked, updated) >= LATE;
                if (!states) return tick - acked >= NO_UPDATE;
            }
            return tick - at > (target == null && sequence < 0 ? OTHER : TIMEOUT);
        }
    }

    private final List<Click<T>> pending = new ArrayList<>();
    /** Щелчок, для которого сейчас уйдёт пакет с номером. */
    private Click<T> last;
    private long foreignUntil;
    /** Состояние блока после щелчка этот сервер присылает: тогда без него щелчок ещё не отработан. */
    private boolean states;

    private void expire(long tick) {
        pending.removeIf(click -> click.dead(tick, states));
    }

    public void click(T clicked, long tick) {
        expire(tick);
        last = new Click<>(clicked, tick);
        pending.add(last);
    }

    /** Щелчок не по контейнеру: у него может быть своё окно. */
    public void other(long tick) {
        click(null, tick);
    }

    /** Щелчок, на который окна не будет: его номер ни к чему не относится. */
    public void skip() {
        last = null;
    }

    /** Щелчок по сущности. */
    public void foreign(long tick) {
        other(tick);
        last = null;
        foreignUntil = tick + FOREIGN;
    }

    /** Пакет последнего щелчка получил номер. */
    public void sent(int sequence) {
        if (last != null) last.sequence = sequence;
        last = null;
    }

    /** Сервер подтвердил все щелчки до этого номера. */
    public void acked(int sequence, long tick) {
        boolean earlier = false;
        for (int i = pending.size() - 1; i >= 0; i--) {
            Click<T> click = pending.get(i);
            boolean covered = click.sequence >= 0 && click.sequence <= sequence;
            // Без номера, но щёлкнули раньше подтверждённого: порядок тот же.
            if ((covered || earlier && click.sequence < 0) && click.acked < 0) click.acked = tick;
            earlier |= covered;
        }
    }

    /** Пришло состояние блока: щелчки по нему сервер, возможно, уже отработал. */
    public void updated(Predicate<T> clicked, long tick) {
        // Одно состояние — один щелчок: иначе ответ на первый из двух засчитался бы и второму.
        for (Click<T> click : pending) {
            if (click.target != null && click.updated < 0 && clicked.test(click.target)) {
                click.updated = tick;
                states = true;
                return;
            }
        }
    }

    public void reset() {
        pending.clear();
        last = null;
        foreignUntil = 0;
        states = false;
    }

    /**
     * Пришло окно: чьё оно; null, если уверенности нет.
     *
     * @param fits   мог ли этот блок открыть такое окно
     * @param others могло ли его открыть что-то кроме контейнера
     */
    public T take(Predicate<T> fits, boolean others, long tick) {
        expire(tick);
        int first = -1;
        boolean same = true;
        for (int i = 0; i < pending.size(); i++) {
            T target = pending.get(i).target;
            if (target == null ? !others : !fits.test(target)) continue;
            if (first < 0) first = i;
            else same &= target != null && target.equals(pending.get(first).target);
        }
        if (first < 0) return null;
        T result = same && tick >= foreignUntil ? pending.get(first).target : null;
        // Чьё бы окно ни было, самый ранний подходящий щелчок и всё до него своего уже не получат.
        pending.subList(0, first + 1).clear();
        return result;
    }
}
