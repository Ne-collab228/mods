import studio.hvoya.sorter.plan.*;
import java.util.*;

public class PlanTest {
    static Random R = new Random(1);
    static void check(boolean b, String m) { if (!b) throw new AssertionError(m); }

    /** Своя, независимая от Cells.click, модель щелчка левой кнопкой. */
    static class Game implements ClickRunner.Window {
        int[] k, c; int hk = -1, hc; List<Kind> kinds; Cells.Accepts acc; boolean open = true;
        int clicks, ignoreAt = -1, closeAt = -1, shifts;
        Game(List<Kind> kinds, int[] k, int[] c, Cells.Accepts a) { this.kinds = kinds; this.k = k.clone(); this.c = c.clone(); acc = a; }
        public boolean valid() { return open; }
        public Cells read() { return new Cells(kinds, k, c, acc).held(hk, hc); }
        public void leftClick(int i) {
            check(open, "щелчок в закрытое окно");
            if (clicks++ == ignoreAt) return;
            if (hk < 0) { hk = k[i] < 0 ? -1 : k[i]; hc = c[i]; k[i] = -1; c[i] = 0; }
            else if (acc.test(i, hk)) {
                if (k[i] < 0 || k[i] == hk) {
                    int n = Math.min(hc, kinds.get(hk).max() - c[i]);
                    if (n > 0) { k[i] = hk; c[i] += n; hc -= n; if (hc == 0) hk = -1; }
                } else if (hc <= kinds.get(hk).max()) {
                    int tk = k[i], tc = c[i]; k[i] = hk; c[i] = hc; hk = tk; hc = tc;
                }
            }
            if (clicks == closeAt) open = false;
        }
        public void shiftClick(int i) { shifts++; k[i] = -1; c[i] = 0; }
        public int playerClicks() { return 0; }
        Map<Integer,Integer> totals() {
            Map<Integer,Integer> m = new TreeMap<>();
            for (int i = 0; i < k.length; i++) if (k[i] >= 0) m.merge(k[i], c[i], Integer::sum);
            if (hk >= 0) m.merge(hk, hc, Integer::sum);
            return m;
        }
    }
    public static void main(String[] args) {
        int moved = 0, total = 0;
        for (int it = 0; it < 100000; it++) {
            int size = new int[] {1, 5, 27, 27, 54}[R.nextInt(5)];
            List<Kind> kinds = new ArrayList<>();
            int nk = 1 + R.nextInt(10);
            for (int i = 0; i < nk; i++) kinds.add(new Kind(R.nextInt(5), "n" + R.nextInt(4), new int[] {1, 16, 64, 64}[R.nextInt(4)]));
            int[] k = new int[size], c = new int[size];
            boolean[] pinned = new boolean[size];
            double fill = R.nextDouble();
            for (int i = 0; i < size; i++) {
                k[i] = -1;
                if (R.nextDouble() < fill) { k[i] = R.nextInt(nk); int m = kinds.get(k[i]).max(); c[i] = R.nextBoolean() ? m : 1 + R.nextInt(m); }
                pinned[i] = R.nextInt(8) == 0;
            }
            int forbidden = R.nextInt(4) == 0 ? 0 : -9; // вид, который сундук не принимает (шалкер)
            if (forbidden == 0) for (int i = 0; i < size; i++) if (k[i] == 0) { k[i] = -1; c[i] = 0; }
            Cells.Accepts acc = (cell, kind) -> kind != forbidden;
            SortOrder order = SortOrder.values()[R.nextInt(3)];
            Cells start = new Cells(kinds, k, c, acc);
            List<SortPlanner.Move> plan = SortPlanner.plan(start, pinned, order);
            Game g = new Game(kinds, k, c, acc);
            Map<Integer,Integer> before = g.totals();
            for (SortPlanner.Move m : plan) {
                for (int cell : m.clicks()) { check(!pinned[cell], "закреплённая " + it); g.leftClick(cell); }
                check(g.hk < 0, "курсор после хода " + it);
                check(g.totals().equals(before), "потеря " + it);
                total += m.clicks().length;
            }
            for (int i = 0; i < size; i++) if (pinned[i]) check(g.k[i] == k[i] && (k[i] < 0 || g.c[i] == c[i]), "тронута " + it);
            // результат: сплошь без дыр, по одной неполной стопке, виды подряд в нужном порядке
            List<Integer> seq = new ArrayList<>(), cnt = new ArrayList<>(); boolean hole = false;
            for (int i = 0; i < size; i++) {
                if (pinned[i]) continue;
                if (g.k[i] < 0) { hole = true; continue; }
                check(!hole, "дыра " + it);
                seq.add(g.k[i]); cnt.add(g.c[i]);
            }
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < seq.size(); i++) {
                if (i > 0 && seq.get(i).equals(seq.get(i - 1))) {
                    check(cnt.get(i - 1) == kinds.get(seq.get(i)).max(), "не слиты " + it);
                } else {
                    check(seen.add(seq.get(i)), "вид разорван " + it);
                    if (i > 0) {
                        Kind a = kinds.get(seq.get(i - 1)), b = kinds.get(seq.get(i));
                        int sa = sum(g, pinned, seq.get(i - 1)), sb = sum(g, pinned, seq.get(i));
                        boolean ok = switch (order) {
                            case TYPE -> a.type() < b.type() || a.type() == b.type() && a.name().compareTo(b.name()) <= 0;
                            case NAME -> a.name().compareTo(b.name()) <= 0;
                            case COUNT -> sa >= sb;
                        };
                        check(ok, "порядок " + order + " " + it);
                    }
                }
            }
            check(SortPlanner.plan(new Cells(kinds, g.k, g.c, acc), pinned, order).isEmpty(), "повторная сортировка щёлкает " + it);
            if (!plan.isEmpty()) moved++;

            // исполнитель: целиком, с закрытием окна, с отменённым щелчком, с чужим вмешательством
            for (int mode = 0; mode < 4 && !plan.isEmpty(); mode++) {
                Game w = new Game(kinds, k, c, acc);
                int all = plan.stream().mapToInt(m -> m.clicks().length).sum();
                if (mode == 1) w.closeAt = 1 + R.nextInt(all);
                if (mode == 2) w.ignoreAt = R.nextInt(all);
                boolean[] part = new boolean[size]; Arrays.fill(part, true);
                int[] rescue = java.util.stream.IntStream.range(0, size).toArray();
                ClickRunner run = ClickRunner.sort(w, start, part, rescue, plan, 1 + R.nextInt(4), R.nextInt(3), 1 + R.nextInt(5));
                ClickRunner.Result res = ClickRunner.Result.RUNNING;
                for (int t = 0; t < 5000 && res != ClickRunner.Result.END; t++) {
                    if (mode == 3 && t == 1) { int i = R.nextInt(size); w.k[i] = 0; w.c[i] = 1; before = w.totals(); }
                    res = run.tick();
                    if (run.clicking() && w.open) check(w.hk < 0, "в руке между тиками " + it + " " + mode);
                }
                check(res == ClickRunner.Result.END, "не закончил " + it);
                check(w.totals().equals(mode == 3 ? w.totals() : before), "исполнитель потерял " + it + " " + mode);
                if (mode == 0) check(Arrays.equals(w.k, g.k) && Arrays.equals(w.c, g.c), "итог " + it);
                // при отменённом щелчке в руке может остаться только если некуда положить
                if (mode == 2 && w.hk >= 0) { int h = w.hk; for (int i = 0; i < size; i++) check(!(acc.test(i, h) && (w.k[i] < 0 || w.k[i] == h && w.c[i] < kinds.get(h).max())), "рука " + it); }
                if (mode == 2 && w.hk >= 0) stuck++;
            }
            // перенос в сундук
            int[] player = new int[36]; boolean[] skip = new boolean[36];
            for (int i = 0; i < 36; i++) { player[i] = R.nextBoolean() ? -1 : R.nextInt(nk); skip[i] = R.nextInt(5) == 0; }
            for (int cell : DepositPlanner.plan(start, player, skip)) {
                check(!skip[cell] && player[cell] >= 0, "перенос лишнего");
                boolean has = false; for (int i = 0; i < size; i++) has |= start.kind(i) == player[cell];
                check(has, "в сундуке такого нет");
            }
        }
        System.out.println("OK, с перестановками " + moved + ", щелчков " + total + ", вещь осталась в руке " + stuck);
    }
    static int stuck;
    static int sum(Game g, boolean[] pinned, int kind) {
        int s = 0; for (int i = 0; i < g.k.length; i++) if (!pinned[i] && g.k[i] == kind) s += g.c[i]; return s;
    }
}
