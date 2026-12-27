package studio.hvoya.hud.logic;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Сломанное, но ещё не подтверждённое сервером. Клиент убирает блок сразу; если сервер ломать
 * не разрешил, зрелое растение вскоре возвращается на место. Засчитываем только после выдержки.
 */
public final class PendingBreaks<K> {
    /** Что сейчас на месте сломанного растения. */
    public enum Seen {
        /** Пусто или что-то другое. */
        GONE,
        /** То же растение, только что посаженное. */
        SEEDLING,
        /** То же растение, подросшее, но не зрелое: значит, его правда посадили заново. */
        GROWING,
        RIPE
    }

    private static final class Entry {
        final long deadline;
        boolean regrown;

        Entry(long deadline) {
            this.deadline = deadline;
        }
    }

    private final Map<K, Entry> entries = new LinkedHashMap<>();

    /** Выдержка: с запасом покрывает дорогу до сервера и обратно. ping — в миллисекундах. */
    public static long delay(int ping) {
        return Math.min(10_000L, Math.max(1500L, 2L * ping + 1000));
    }

    /** Блок сломан. Возвращает, сколько прежних поломок этого места при этом подтвердилось (0 или 1). */
    public int broke(K place, long now, long delay) {
        Entry old = entries.put(place, new Entry(now + delay));
        // Растение успело вырасти заново — значит, прошлый раз был настоящим. Иначе сервер его вернул.
        return old != null && old.regrown ? 1 : 0;
    }

    /** Смотрит на ждущие места; возвращает, сколько поломок подтвердилось. */
    public int tick(long now, Function<K, Seen> look) {
        int accepted = 0;
        for (Iterator<Map.Entry<K, Entry>> it = entries.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<K, Entry> next = it.next();
            Seen seen = look.apply(next.getKey());
            Entry entry = next.getValue();
            if (seen == Seen.GROWING) entry.regrown = true;
            if (now < entry.deadline) continue;
            if (seen != Seen.RIPE || entry.regrown) accepted++;
            it.remove();
        }
        return accepted;
    }

    /** Мир сменился, проверить больше нечем: считаем всё принятым. */
    public int acceptAll() {
        int count = entries.size();
        entries.clear();
        return count;
    }

    public void clear() {
        entries.clear();
    }
}
