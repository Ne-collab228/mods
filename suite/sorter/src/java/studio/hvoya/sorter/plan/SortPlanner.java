package studio.hvoya.sorter.plan;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Составляет щелчки для сортировки: сначала складывает неполные стопки, потом расставляет по порядку.
 *
 * <p>Щелчки собраны в ходы. После каждого хода курсор пуст, поэтому ход выполняют целиком за один тик:
 * между тиками в руке ничего нет и закрытие окна не может ничего выбросить.
 */
public final class SortPlanner {
    /** Один ход: номера ячеек, по которым щёлкнуть левой кнопкой. */
    public record Move(int[] clicks) {
    }

    private record Stack(int kind, int count) {
    }

    private SortPlanner() {
    }

    /**
     * @param start  ячейки сортируемой части; курсор должен быть пуст
     * @param pinned ячейки, которые нельзя трогать (закреплённые)
     */
    public static List<Move> plan(Cells start, boolean[] pinned, SortOrder order) {
        if (start.heldKind() != Cells.EMPTY) return List.of();
        Cells cells = start.copy();
        boolean[] free = new boolean[cells.size()];
        for (int i = 0; i < free.length; i++) {
            int kind = cells.kind(i);
            // Ячейку, куда свой же предмет не вернуть, и стопки больше положенного не трогаем.
            free[i] = !pinned[i] && (kind == Cells.EMPTY
                    || cells.accepts(i, kind) && cells.count(i) <= cells.max(kind));
        }
        List<Move> moves = new ArrayList<>();
        merge(cells, free, moves);
        return arrange(cells, free, order, moves) ? moves : List.of();
    }

    private static void merge(Cells cells, boolean[] free, List<Move> moves) {
        Map<Integer, List<Integer>> partial = new LinkedHashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            int kind = cells.kind(i);
            if (free[i] && kind != Cells.EMPTY && cells.count(i) < cells.max(kind)) {
                partial.computeIfAbsent(kind, k -> new ArrayList<>()).add(i);
            }
        }
        for (List<Integer> list : partial.values()) {
            int into = 0;
            int from = list.size() - 1;
            while (into < from) {
                int source = list.get(from);
                int target = list.get(into);
                cells.click(source);
                cells.click(target);
                if (cells.heldKind() == Cells.EMPTY) {
                    moves.add(new Move(new int[] {source, target}));
                    from--;
                } else {
                    cells.click(source);
                    moves.add(new Move(new int[] {source, target, source}));
                }
                if (cells.count(target) >= cells.max(cells.kind(target))) into++;
            }
        }
    }

    private static boolean arrange(Cells cells, boolean[] free, SortOrder order, List<Move> moves) {
        // Виды в порядке первого появления: при равенстве так и останутся, и повторная сортировка ничего не сдвинет.
        Map<Integer, List<Stack>> byKind = new LinkedHashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            if (free[i] && cells.kind(i) != Cells.EMPTY) {
                byKind.computeIfAbsent(cells.kind(i), k -> new ArrayList<>())
                        .add(new Stack(cells.kind(i), cells.count(i)));
            }
        }
        List<Integer> kinds = new ArrayList<>(byKind.keySet());
        kinds.sort(comparator(cells, byKind, order));
        List<Stack> left = new ArrayList<>();
        for (int kind : kinds) {
            List<Stack> stacks = byKind.get(kind);
            stacks.sort(Comparator.comparingInt(Stack::count).reversed());
            left.addAll(stacks);
        }

        Stack[] target = new Stack[cells.size()];
        for (int i = 0; i < cells.size() && !left.isEmpty(); i++) {
            if (!free[i]) continue;
            for (int n = 0; n < left.size(); n++) {
                if (cells.accepts(i, left.get(n).kind())) {
                    target[i] = left.remove(n);
                    break;
                }
            }
        }
        if (!left.isEmpty()) return false;

        for (int i = 0; i < cells.size(); i++) {
            Stack want = target[i];
            if (!free[i] || want == null || holds(cells, i, want)) continue;
            int from = i + 1;
            while (from < cells.size() && !(free[from] && holds(cells, from, want))) from++;
            if (from == cells.size()) return false;
            cells.click(from);
            cells.click(i);
            if (cells.heldKind() == Cells.EMPTY) {
                moves.add(new Move(new int[] {from, i}));
            } else {
                cells.click(from);
                moves.add(new Move(new int[] {from, i, from}));
            }
            if (cells.heldKind() != Cells.EMPTY || !holds(cells, i, want)) return false;
        }
        for (int i = 0; i < cells.size(); i++) {
            if (free[i] && (target[i] == null ? cells.kind(i) != Cells.EMPTY : !holds(cells, i, target[i]))) {
                return false;
            }
        }
        return true;
    }

    private static boolean holds(Cells cells, int cell, Stack stack) {
        return cells.kind(cell) == stack.kind() && cells.count(cell) == stack.count();
    }

    private static Comparator<Integer> comparator(Cells cells, Map<Integer, List<Stack>> byKind, SortOrder order) {
        Collator collator = Collator.getInstance();
        collator.setStrength(Collator.SECONDARY);
        Comparator<Integer> type = Comparator.comparingInt(k -> cells.kinds.get(k).type());
        Comparator<Integer> name = (a, b) -> collator.compare(cells.kinds.get(a).name(), cells.kinds.get(b).name());
        Comparator<Integer> total = Comparator.comparingInt(
                k -> byKind.get(k).stream().mapToInt(Stack::count).sum());
        return switch (order) {
            case TYPE -> type.thenComparing(name);
            case NAME -> name.thenComparing(type);
            case COUNT -> total.reversed().thenComparing(type).thenComparing(name);
        };
    }
}
