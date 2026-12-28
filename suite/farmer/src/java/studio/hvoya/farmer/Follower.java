package studio.hvoya.farmer;

import java.util.List;

/**
 * Ведение по найденной дороге: докуда дошли и к какой клетке идти сейчас. Про игру не знает,
 * поэтому проверяется без неё вместе с поворотом и разгоном.
 */
final class Follower {
    /** Градусов за тик: полный разворот занимает около половины секунды. */
    private static final float TURN_SPEED = 18;
    /** Дальше этого от клетки, до которой реально дошли, — значит, нас снесло с дороги. */
    private static final double LOST = 16;
    private static final int STUCK_TICKS = 30;
    /** Столько тиков без единой новой клетки, и дорога ищется заново. */
    private static final int NO_PROGRESS = 200;
    /** После стольких пройденных клеток дорога считается не напрасной. */
    private static final int WORTH = 3;

    private final Route.Grid grid;
    private final List<Route.Cell> path;
    private final Route.Cell origin;
    /** Первая клетка пути, до которой ещё не дошли. Растёт только по настоящему положению игрока. */
    private int next;
    /** К какой клетке шли в прошлый тик. */
    private int aim;
    private int idle;
    private int stuck;
    private double lastX, lastY, lastZ;

    Follower(Route.Grid grid, List<Route.Cell> path, Route.Cell origin) {
        this.grid = grid;
        this.path = path;
        this.origin = origin;
    }

    /** Куда повернуться за этот тик, чтобы смотреть на точку. */
    static float turned(float yaw, double fromX, double fromZ, double toX, double toZ) {
        float turn = away(yaw, fromX, fromZ, toX, toZ);
        return yaw + Math.max(-TURN_SPEED, Math.min(TURN_SPEED, turn));
    }

    /** Сколько градусов до направления на точку, от -180 до 180. */
    static float away(float yaw, double fromX, double fromZ, double toX, double toZ) {
        float turn = ((float) Math.toDegrees(Math.atan2(-(toX - fromX), toZ - fromZ)) - yaw) % 360;
        if (turn >= 180) turn -= 360;
        if (turn < -180) turn += 360;
        return turn;
    }

    boolean arrived() {
        return next >= path.size();
    }

    /** Прошли достаточно, чтобы следующий поиск дороги не считать повторной неудачей. */
    boolean progressed() {
        return next >= WORTH;
    }

    /**
     * Клетка, к которой идти в этот тик; null — дорога устарела, искать заново. После прихода
     * arrived() истинно, а возвращается последняя клетка. grounded — стоим на земле или в воде.
     */
    Route.Cell step(double x, double z, Route.Cell feet, boolean grounded) {
        if (grounded) advance(x, z, feet);
        if (arrived()) return path.get(path.size() - 1);
        aim = Route.aim(grid, path, next, x, feet.y(), z);
        Route.Cell target = path.get(aim);
        if (!grounded) return target;
        // Путь мог измениться, а игрока могли столкнуть: проверяем каждый тик с настоящего места.
        int course = Route.course(grid, path, origin, aim, x, feet, z);
        if (course == -1) return null;
        target = course == Route.RECENTER ? feet : path.get(course);
        Route.Cell last = next == 0 ? origin : path.get(next - 1);
        if (distance(x, z, last) > LOST || Math.abs(target.y() - feet.y()) > 1 || !grid.stand(target)
                || ++idle > NO_PROGRESS) {
            return null;
        }
        return target;
    }

    private void advance(double x, double z, Route.Cell feet) {
        for (int i = Math.min(path.size() - 1, Math.max(aim, next)); i >= next; i--) {
            Route.Cell cell = path.get(i);
            if (cell.y() != feet.y()) continue;
            // Клетки, мимо которых идём напрямик, засчитываются, как только мы в них.
            boolean passing = i < aim && cell.x() == feet.x() && cell.z() == feet.z();
            if (passing || distance(x, z, cell) < (precise(i) ? 0.2 : 0.35)) {
                next = i + 1;
                idle = 0;
                return;
            }
        }
    }

    /** У двери и в конце пути встаём точнее: в проёме мало места. */
    private boolean precise(int i) {
        return i == path.size() - 1 || grid.door(path.get(i)) != Route.Axis.NONE
                || grid.door(path.get(i + 1)) != Route.Axis.NONE;
    }

    /** true — жмём вперёд, смотрим куда надо, а с места не сходим. */
    boolean stuck(boolean facing, double x, double y, double z) {
        double dx = x - lastX;
        double dy = y - lastY;
        double dz = z - lastZ;
        stuck = facing && dx * dx + dy * dy + dz * dz < 0.0004 ? stuck + 1 : 0;
        lastX = x;
        lastY = y;
        lastZ = z;
        return stuck > STUCK_TICKS;
    }

    static double distance(double x, double z, Route.Cell cell) {
        return Math.hypot(cell.x() + 0.5 - x, cell.z() + 0.5 - z);
    }
}
