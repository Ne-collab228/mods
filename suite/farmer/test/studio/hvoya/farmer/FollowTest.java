package studio.hvoya.farmer;

import static studio.hvoya.farmer.GridTest.c;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import studio.hvoya.farmer.GridTest.World;
import studio.hvoya.farmer.Route.Axis;
import studio.hvoya.farmer.Route.Cell;

/** Переходы с игроком, который сперва поворачивается на месте и разгоняется, как в игре. */
public class FollowTest {
    static int failures, total;

    static void check(String what, boolean ok) {
        total++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + what);
        }
    }

    /**
     * Идём от середины клетки start, глядя прочь от цели. push — на каком тике столкнуть вбок на
     * полтора блока (0 — не толкать). Возвращает null, если дошли без повторных поисков.
     */
    static String walk(World w, Cell start, Predicate<Cell> goal, ToIntFunction<Cell> estimate, Cell toward,
                       int push) {
        Route.Search search = new Route.Search(w, start, goal, estimate, 64, 40000);
        while (!search.step(256)) { }
        List<Cell> path = search.path();
        if (path == null) return "пути нет";
        Follower follower = new Follower(w, path, start);
        double x = start.x() + 0.5, z = start.z() + 0.5, vx = 0, vz = 0;
        // Ровно спиной к цели.
        float yaw = (float) Math.toDegrees(Math.atan2(toward.x() + 0.5 - x, -(toward.z() + 0.5 - z)));
        int doorWait = 10;
        boolean closed = !w.doors.isEmpty();
        for (int tick = 1; tick <= 1200; tick++) {
            Cell feet = c((int) Math.floor(x), 1, (int) Math.floor(z));
            Cell target = follower.step(x, z, feet, true);
            if (follower.arrived()) {
                return Follower.distance(x, z, path.get(path.size() - 1)) < 0.2 ? null : "встали мимо";
            }
            if (target == null) return "искать заново на тике " + tick + " в " + x + " " + z;
            if (Follower.distance(x, z, target) > 13.5) return "прицел убежал на " + Follower.distance(x, z, target);
            float away = Follower.away(yaw, x, z, target.x() + 0.5, target.z() + 0.5);
            yaw = Follower.turned(yaw, x, z, target.x() + 0.5, target.z() + 0.5);
            boolean forward = Math.abs(away) < 45;
            if (closed && w.door(target) != Axis.NONE && Follower.distance(x, z, target) < 1.6) {
                forward = false;
                vx = vz = 0;
                if (--doorWait == 0) closed = false;
            }
            if (forward) {
                vx -= Math.sin(Math.toRadians(yaw)) * 0.098;
                vz += Math.cos(Math.toRadians(yaw)) * 0.098;
            }
            x += vx;
            z += vz;
            vx *= 0.546;
            vz *= 0.546;
            if (tick == push) z += 1.5;
            if (Double.isNaN(w.height(c((int) Math.floor(x), 1, (int) Math.floor(z))))) {
                return "зашли не туда: " + x + " " + z;
            }
            if (follower.stuck(forward, x, 1, z)) return "застряли в " + x + " " + z;
        }
        return "не дошли, стоим в " + x + " " + z;
    }

    static String home(World w, Cell from, Cell point, int push) {
        return walk(w, from, point::equals,
                at -> Math.abs(at.x() - point.x()) + Math.abs(at.z() - point.z()), point, push);
    }

    /** Переход на поле: годится любая клетка в квадрате 5×5 вокруг middle. */
    static String field(World w, Cell from, Cell middle) {
        return walk(w, from, at -> Math.abs(at.x() - middle.x()) <= 2 && Math.abs(at.z() - middle.z()) <= 2,
                at -> Math.max(0, Math.abs(at.x() - middle.x()) - 2) + Math.max(0, Math.abs(at.z() - middle.z()) - 2),
                middle, 0);
    }

    static void ok(String what, String result) {
        check(what + (result == null ? "" : ": " + result), result == null);
    }

    public static void main(String[] args) {
        World open = new World().floor(-70, -70, 70, 70);
        Cell start = c(0, 1, 0);
        // Прямые во все стороны света, диагонали и косые.
        int[][] ways = {{17, 0}, {30, 0}, {64, 0}, {0, -17}, {0, -30}, {0, -64}, {-30, 0}, {0, 30},
                {17, 17}, {30, 30}, {-64, 64}, {40, -25}, {-9, -50}};
        for (int[] way : ways) {
            Cell to = c(way[0], 1, way[1]);
            ok("домой " + way[0] + "," + way[1], home(open, start, to, 0));
            ok("на поле " + way[0] + "," + way[1], field(open, start, to));
        }
        ok("столкнули по дороге", home(open, start, c(30, 1, 0), 60));

        for (int length : new int[] {17, 30, 64}) {
            for (int wall : new int[] {2, length / 2, length - 2}) {
                World w = new World().floor(-70, -70, 70, 70);
                for (int z = -70; z <= 70; z++) if (z != 0) w.wall(wall, z);
                w.addDoor(wall, 0, Axis.X);
                ok("дверь на " + wall + " из " + length + ", домой", home(w, start, c(length, 1, 0), 0));
                ok("дверь на " + wall + " из " + length + ", на поле", field(w, start, c(length, 1, 0)));
            }
        }
        // Дверь не по прямой: к ней наискосок и от неё наискосок.
        World w = new World().floor(-70, -70, 70, 70);
        for (int z = -70; z <= 70; z++) if (z != 9) w.wall(20, z);
        w.addDoor(20, 9, Axis.X);
        ok("дверь в стороне", home(w, start, c(40, 1, 0), 0));
        System.out.println("переходы: " + (total - failures) + "/" + total);
        if (failures > 0) System.exit(1);
    }
}
