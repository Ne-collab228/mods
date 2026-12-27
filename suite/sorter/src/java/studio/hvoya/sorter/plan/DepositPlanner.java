package studio.hvoya.sorter.plan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Что переложить из инвентаря в сундук: только то, что в сундуке уже лежит. */
public final class DepositPlanner {
    private DepositPlanner() {
    }

    /**
     * @param chest  ячейки сундука
     * @param player виды предметов в ячейках игрока (Cells.EMPTY — пусто)
     * @param skip   ячейки игрока, которые не трогаем: закреплённые и, если не велено, хотбар
     * @return номера ячеек игрока, по которым щёлкнуть с Shift
     */
    public static List<Integer> plan(Cells chest, int[] player, boolean[] skip) {
        List<Integer> result = new ArrayList<>();
        boolean[] all = new boolean[chest.size()];
        Arrays.fill(all, true);
        for (int i = 0; i < player.length; i++) {
            int kind = player[i];
            if (!skip[i] && kind != Cells.EMPTY && contains(chest, all, kind) && hasRoom(chest, all, kind)) result.add(i);
        }
        return result;
    }

    private static boolean contains(Cells cells, boolean[] chest, int kind) {
        for (int i = 0; i < cells.size(); i++) {
            if (chest[i] && cells.kind(i) == kind) return true;
        }
        return false;
    }

    static boolean hasRoom(Cells cells, boolean[] chest, int kind) {
        for (int i = 0; i < cells.size(); i++) {
            if (!chest[i] || !cells.accepts(i, kind)) continue;
            if (cells.kind(i) == Cells.EMPTY || cells.kind(i) == kind && cells.count(i) < cells.max(kind)) return true;
        }
        return false;
    }
}
