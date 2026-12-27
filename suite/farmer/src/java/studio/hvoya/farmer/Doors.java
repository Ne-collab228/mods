package studio.hvoya.farmer;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Двери, открытые модом: закрывает их за собой или после прерванного перехода. Про игру не знает. */
final class Doors<K> {
    interface World<K> {
        boolean isOpen(K door);

        /** Мы сейчас в проёме. */
        boolean inDoorway(K door);

        /** В клетке двери кто-то стоит, хоть краем. */
        boolean occupied(K door);

        boolean inReach(K door);

        /** Щелчок сейчас не сделает лишнего: нет меню, не приседаем, руки свободны. */
        boolean canClick();

        void close(K door);
    }

    /** Значение — прошли ли уже в проём. */
    private final Map<K, Boolean> opened = new HashMap<>();

    void opened(K door) {
        opened.putIfAbsent(door, false);
    }

    void forget(K door) {
        opened.remove(door);
    }

    void clear() {
        opened.clear();
    }

    boolean isEmpty() {
        return opened.isEmpty();
    }

    /** walking — переход идёт: тогда закрываем только пройденное. close — настройка «закрывать двери». */
    void tick(World<K> world, boolean walking, boolean close) {
        for (Iterator<Map.Entry<K, Boolean>> it = opened.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<K, Boolean> entry = it.next();
            K door = entry.getKey();
            if (walking) {
                if (world.inDoorway(door)) {
                    entry.setValue(true);
                    continue;
                }
                if (!entry.getValue()) continue;
            }
            if (!close || !world.isOpen(door) || !world.inReach(door)) {
                it.remove();
            } else if (!world.occupied(door) && world.canClick()) {
                world.close(door);
                it.remove();
            }
        }
    }
}
