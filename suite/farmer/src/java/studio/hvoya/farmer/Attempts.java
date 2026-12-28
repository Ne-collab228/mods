package studio.hvoya.farmer;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Замечает дела, которые не получаются (например, в чужом привате): одно и то же место в том же виде
 * пробуем снова и снова. place — клетка и вид дела, signature — всё, что при удаче обязано измениться.
 */
final class Attempts<K> {
    private static final int LIMIT = 3;
    private static final int WINDOW = 200;
    /** Раньше этого не сдаёмся: на далёком сервере ответ приходит не сразу. */
    private static final int PATIENCE = 60;
    /** На сколько оставляем такое место в покое: три минуты. */
    static final int LEAVE = 3600;

    private record Last(Object signature, long since, long at, int failures) {
    }

    private final Map<K, Last> last = new HashMap<>();

    /** true — уже столько раз без толку, что делать не надо и место пора оставить на LEAVE тиков. */
    boolean hopeless(K place, Object signature, long now) {
        Last before = last.get(place);
        boolean same = before != null && now - before.at <= WINDOW && Objects.equals(before.signature, signature);
        int failures = same ? before.failures + 1 : 0;
        long since = same ? before.since : now;
        if (failures >= LIMIT && now - since >= PATIENCE) {
            last.remove(place);
            return true;
        }
        last.put(place, new Last(signature, since, now, failures));
        return false;
    }

    /** Дело удалось: прошлые попытки больше не в счёт. */
    void accepted(K place) {
        last.remove(place);
    }

    void clear() {
        last.clear();
    }
}
