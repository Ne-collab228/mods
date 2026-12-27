package studio.hvoya.hud.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** О каком изношенном инструменте уже предупредили. Инструмент узнаём по названию и износу. */
public final class WarnBook {
    /** Насколько мог измениться износ, чтобы это всё ещё был тот же инструмент. */
    private static final int SAME_TOOL = 16;

    private static final class Tool {
        final String kind;
        int damage;

        Tool(String kind, int damage) {
            this.kind = kind;
            this.damage = damage;
        }
    }

    private final List<Tool> told = new ArrayList<>();

    /** Изношенная вещь в руке или надета; true — о ней ещё не говорили. */
    public boolean warn(String kind, int damage) {
        for (Tool tool : told) {
            if (tool.kind.equals(kind) && Math.abs(tool.damage - damage) <= SAME_TOOL) {
                tool.damage = damage;
                return false;
            }
        }
        told.add(new Tool(kind, damage));
        return true;
    }

    /**
     * Забывает починенные: такая вещь у игрока есть целая, а изношенной такой же нет.
     * Пока вещь просто убрана в сундук, она помнится.
     */
    public void repaired(Set<String> healthy, Set<String> low) {
        told.removeIf(tool -> healthy.contains(tool.kind) && !low.contains(tool.kind));
    }

    public void clear() {
        told.clear();
    }
}
