package studio.hvoya.farmer;

import java.util.List;

/** Можно ли от точки дойти до какой-нибудь зоны и вернуться. Считается по частям. */
final class PointCheck {
    private static final int RANGE = 64;
    private static final int CELLS = 40000;

    private final Route.Grid grid;
    private final Route.Cell point;
    private Route.Search search;
    private Route.Cell field;
    private Boolean result;

    private PointCheck(Route.Grid grid, Route.Cell point, List<Targets.Rect> zones) {
        this.grid = grid;
        this.point = point;
        // Сама точка не в счёт: на столбе посреди поля она тоже «в зоне», а сойти некуда.
        search = new Route.Search(grid, point,
                cell -> !cell.equals(point) && zones.stream().anyMatch(z -> cell.y() > z.y1()
                        && cell.y() <= z.y2() + 1 && z.covers(cell.x(), cell.z(), Targets.MARGIN)),
                cell -> zones.stream()
                        .mapToInt(z -> Math.max(0, Math.max(z.x1() - Targets.MARGIN - cell.x(),
                                cell.x() - z.x2() - Targets.MARGIN))
                                + Math.max(0, Math.max(z.z1() - Targets.MARGIN - cell.z(),
                                cell.z() - z.z2() - Targets.MARGIN)))
                        .min().orElse(0),
                RANGE, CELLS);
    }

    /** null — ни одной зоны поблизости, проверять нечего. */
    static PointCheck of(Route.Grid grid, Route.Cell point, List<Targets.Rect> zones) {
        List<Targets.Rect> near = zones.stream().filter(z -> z.covers(point.x(), point.z(), RANGE)).toList();
        return near.isEmpty() ? null : new PointCheck(grid, point, near);
    }

    /** null — ещё считаем. */
    Boolean step(int budget) {
        if (result != null || !search.step(budget)) return result;
        List<Route.Cell> path = search.path();
        if (path == null) {
            result = false;
        } else if (field == null) {
            // Дошли от точки до поля, теперь обратно: спрыгнуть можно и туда, откуда не залезть.
            field = path.get(path.size() - 1);
            search = new Route.Search(grid, field, point::equals,
                    cell -> Math.abs(cell.x() - point.x()) + Math.abs(cell.z() - point.z()), RANGE * 2, CELLS);
        } else {
            result = true;
        }
        return result;
    }
}
