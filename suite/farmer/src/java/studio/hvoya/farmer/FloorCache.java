package studio.hvoya.farmer;

import java.util.HashMap;
import java.util.Map;

/**
 * Помнит, где пол годится для обхода, чтобы не разбирать всё поле каждый тик. Рядом с игроком
 * считается заново всегда; изменившийся блок забывается сразу, остальное — через несколько секунд.
 * Шагать по памяти нельзя: перед шагом путь проверяется по настоящим блокам.
 */
final class FloorCache {
    interface Source {
        boolean flat(int x, int y, int z);
    }

    private static final int NEAR = 3;
    private static final int LIFE = 100;
    private static final int LIMIT = 100_000;

    private record Known(boolean flat, long until) {
    }

    private final Map<Route.Cell, Known> known = new HashMap<>();

    boolean flat(Source source, int x, int y, int z, long now, int playerX, int playerZ) {
        Route.Cell cell = new Route.Cell(x, y, z);
        if (Math.abs(x - playerX) > NEAR || Math.abs(z - playerZ) > NEAR) {
            Known old = known.get(cell);
            if (old != null && now < old.until) return old.flat;
        }
        boolean flat = source.flat(x, y, z);
        if (known.size() >= LIMIT) known.clear();
        // Разные сроки, чтобы всё поле не пересчитывалось в один тик.
        known.put(cell, new Known(flat, now + LIFE + Math.floorMod(x * 31 + z * 17, LIFE)));
        return flat;
    }

    /** Блок изменился: от него зависят клетки над ним, под ним и соседние (огонь, кактус). */
    void changed(int x, int y, int z) {
        for (int level = y - 1; level <= y + 1; level++) {
            known.remove(new Route.Cell(x, level, z));
            known.remove(new Route.Cell(x + 1, level, z));
            known.remove(new Route.Cell(x - 1, level, z));
            known.remove(new Route.Cell(x, level, z + 1));
            known.remove(new Route.Cell(x, level, z - 1));
        }
    }

    void clear() {
        known.clear();
    }
}
