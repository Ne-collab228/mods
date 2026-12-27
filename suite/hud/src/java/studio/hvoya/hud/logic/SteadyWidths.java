package studio.hvoya.hud.logic;

import java.util.HashMap;
import java.util.Map;

/**
 * Ширина блока для раскладки. Растёт сразу, а сужается только когда разница заметна: иначе от одной
 * цифры в координатах соседний блок то появлялся бы, то пропадал.
 */
public final class SteadyWidths {
    private static final int STEP = 8;
    private static final int SLACK = 24;

    private final Map<Object, Integer> held = new HashMap<>();

    public int of(Object block, int width) {
        Integer old = held.get(block);
        if (old != null && width <= old && old - width <= SLACK) return old;
        int rounded = (width + STEP - 1) / STEP * STEP;
        held.put(block, rounded);
        return rounded;
    }

    public void reset() {
        held.clear();
    }
}
