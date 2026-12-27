package studio.hvoya.sorter;

import java.util.HashSet;
import java.util.Set;
import studio.hvoya.sorter.plan.SortOrder;

/** Настройки. Лежат в config/hvoya_sorter.json. */
public class SorterConfig {
    /** Как быстро щёлкать: сколько ходов за раз и сколько тиков ждать между ними. */
    public enum Speed {
        SLOW(1, 3), NORMAL(1, 0), FAST(5, 0);

        public final int moves;
        public final int delay;

        Speed(int moves, int delay) {
            this.moves = moves;
            this.delay = delay;
        }
    }

    public SortOrder order = SortOrder.TYPE;
    public boolean showButtons = true;
    public boolean depositHotbar = false;
    /** Верить сундукам с собственным названием (меню серверов часто выглядят так же). */
    public boolean namedContainers = false;
    public Speed speed = Speed.NORMAL;
    /** Закреплённые ячейки инвентаря игрока: 0–8 — хотбар, 9–35 — остальные. */
    public Set<Integer> locked = new HashSet<>();

    /** Чинит то, что могли испортить правкой файла руками. */
    void clean() {
        if (order == null) order = SortOrder.TYPE;
        if (speed == null) speed = Speed.NORMAL;
        locked = locked == null ? new HashSet<>() : new HashSet<>(locked);
        locked.remove(null);
    }
}
