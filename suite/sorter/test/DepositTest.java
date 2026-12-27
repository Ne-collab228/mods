import studio.hvoya.sorter.plan.*;
import java.util.*;

public class DepositTest {
    public static void main(String[] args) {
        List<Kind> kinds = List.of(new Kind(0, "a", 64), new Kind(1, "b", 64));
        // ячейки 0-1 сундук, 2-3 игрок
        int[][] state = {{0, -1, 0, 0}, {5, 0, 3, 4}};
        List<Integer> shifted = new ArrayList<>();
        ClickRunner.Window w = new ClickRunner.Window() {
            public boolean valid() { return true; }
            public Cells read() { return new Cells(kinds, state[0], state[1], (i, k) -> true); }
            public void leftClick(int i) { throw new AssertionError("левый щелчок"); }
            public void shiftClick(int i) { shifted.add(i); state[0][i] = -1; state[1][i] = 0; }
            public int playerClicks() { return 0; }
        };
        Cells start = w.read();
        ClickRunner run = ClickRunner.shift(w, start, new boolean[] {true, true, false, false}, new int[] {0, 1, 2, 3},
                List.of(2, 3), 1, 0, 2);
        run.tick();
        state[0][0] = 1; // другой игрок забрал предмет из сундука и положил другое
        for (int t = 0; t < 300; t++) run.tick();
        if (!shifted.equals(List.of(2))) throw new AssertionError(shifted);
        // свой перенесённый предмет не считается тем, что «уже лежит в сундуке»
        for (boolean takenByOther : new boolean[] {true, false}) {
            // 0-2 сундук, 3-5 игрок: всё одного вида
            int[] k = {0, -1, -1, 0, 0, 0}, c = {5, 0, 0, 3, 4, 2};
            List<Integer> done = new ArrayList<>();
            ClickRunner.Window v = new ClickRunner.Window() {
                public boolean valid() { return true; }
                public Cells read() { return new Cells(kinds, k, c, (i, x) -> true); }
                public void leftClick(int i) { throw new AssertionError(); }
                public void shiftClick(int i) {
                    done.add(i);
                    for (int j = 0; j < 3; j++) if (k[j] < 0) { k[j] = k[i]; c[j] = c[i]; k[i] = -1; c[i] = 0; break; }
                }
                public int playerClicks() { return 0; }
            };
            ClickRunner r = ClickRunner.shift(v, v.read(), new boolean[] {true, true, true, false, false, false},
                    new int[6], List.of(3, 4, 5), 1, 0, 2);
            r.tick();
            if (takenByOther) { k[0] = -1; c[0] = 0; } // забрали то, что было; осталось только наше
            for (int t = 0; t < 300; t++) r.tick();
            List<Integer> want = takenByOther ? List.of(3) : List.of(3, 4, 5);
            if (!done.equals(want)) throw new AssertionError(takenByOther + " " + done);
        }
        System.out.println("DepositTest OK");
    }
}
