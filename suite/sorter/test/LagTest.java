import studio.hvoya.sorter.plan.*;
import java.util.*;

/**
 * Клиент предсказывает щелчок, сервер получает его с задержкой. Ответы — как в игре: stateId, полная пересылка,
 * если щелчок опоздал, иначе только разошедшиеся ячейки и курсор по отдельности.
 */
public class LagTest {
    static void check(boolean b, String m) { if (!b) throw new AssertionError(m); }

    record Up(long at, int cell, int state, int[] k, int[] c, int hk, int hc) {}
    record Down(long at, int type, int cell, int[] k, int[] c, int hk, int hc, int state) {}

    static final class Box {
        int[] k, c; int hk = -1, hc;
        Box(int[] k, int[] c) { this.k = k.clone(); this.c = c.clone(); }
        Cells cells(List<Kind> ks) { return new Cells(ks, k, c, (i, x) -> true).held(hk, hc); }
        void click(List<Kind> ks, int i) {
            Cells x = cells(ks); x.click(i);
            for (int j = 0; j < k.length; j++) { k[j] = x.kind(j); c[j] = x.count(j); }
            hk = x.heldKind(); hc = x.heldCount();
        }
        Box copy() { Box b = new Box(k, c); b.hk = hk; b.hc = hc; return b; }
    }

    static class Net implements ClickRunner.Window {
        List<Kind> ks; Box cl, sv, remote; int cs, ss, lag, jitter, cancel, foreign, afterPlayer;
        long now, lastUp, lastDown; Random r; boolean player, held; ClickRunner run;
        final Set<Integer> refused = new HashSet<>();
        final Deque<Up> up = new ArrayDeque<>(); final Deque<Down> down = new ArrayDeque<>();
        public boolean valid() { return true; }
        public Cells read() { return cl.cells(ks); }
        public int playerClicks() { return foreign; }
        public boolean mouseHeld() { return held; }
        public void shiftClick(int i) {}
        public void leftClick(int i) {
            if (player) afterPlayer++;
            if (held && run != null) check(run.clicking(), "спасаем при зажатой кнопке");
            cl.click(ks, i);
            long at = Math.max(lastUp, now + lag + r.nextInt(jitter + 1)); lastUp = at;
            up.add(new Up(at, i, cs, cl.k.clone(), cl.c.clone(), cl.hk, cl.hc));
        }
        void send(int type, int cell) {
            long at = Math.max(lastDown, now + lag + r.nextInt(jitter + 1)); lastDown = at;
            down.add(new Down(at, type, cell, sv.k.clone(), sv.c.clone(), sv.hk, sv.hc, type == 2 ? ss : ++ss));
        }
        void full() { send(0, 0); remote = sv.copy(); }
        void changes() {
            for (int i = 0; i < sv.k.length; i++) {
                if (sv.k[i] != remote.k[i] || sv.c[i] != remote.c[i]) { send(1, i); remote.k[i] = sv.k[i]; remote.c[i] = sv.c[i]; }
            }
            if (sv.hk != remote.hk || sv.hc != remote.hc) { send(2, 0); remote.hk = sv.hk; remote.hc = sv.hc; }
        }
        void step() {
            now++;
            while (!up.isEmpty() && up.peek().at <= now) {
                Up m = up.poll();
                boolean stale = m.state != ss;
                if (cancel > 0 && r.nextInt(8) == 0) { cancel--; full(); continue; }
                // ячейка, в которую сервер не даёт класть (например, занята защитой)
                if (sv.hk >= 0 && refused.contains(m.cell)) { full(); continue; }
                sv.click(ks, m.cell);
                remote = new Box(m.k, m.c); remote.hk = m.hk; remote.hc = m.hc;
                if (stale) full(); else changes();
            }
            while (!down.isEmpty() && down.peek().at <= now) {
                Down d = down.poll();
                if (d.type == 0) { cl = new Box(d.k, d.c); cl.hk = d.hk; cl.hc = d.hc; cs = d.state; }
                else if (d.type == 1) { cl.k[d.cell] = d.k[d.cell]; cl.c[d.cell] = d.c[d.cell]; cs = d.state; }
                else { cl.hk = d.hk; cl.hc = d.hc; }
            }
        }
    }

    static long[] totals(Box b, int kinds) {
        long[] t = new long[kinds];
        for (int i = 0; i < b.k.length; i++) if (b.k[i] >= 0) t[b.k[i]] += b.c[i];
        if (b.hk >= 0) t[b.hk] += b.hc;
        return t;
    }

    public static void main(String[] args) {
        Random r = new Random(7);
        int runs = 0, stopped = 0, noRoom = 0, fullRuns = 0, refusedRuns = 0, playerRuns = 0;
        for (int it = 0; it < 150000; it++) {
            int part = 2 + r.nextInt(53), n = part + r.nextInt(36), nk = 1 + r.nextInt(6);
            List<Kind> ks = new ArrayList<>();
            for (int i = 0; i < nk; i++) ks.add(new Kind(i, "n" + i, new int[] {1, 16, 64}[r.nextInt(3)]));
            int[] k = new int[n], c = new int[n];
            double fill = r.nextInt(5) == 0 ? 1 : r.nextDouble();
            for (int i = 0; i < n; i++) {
                k[i] = -1;
                if (r.nextDouble() < fill) { k[i] = r.nextInt(nk); c[i] = 1 + r.nextInt(ks.get(k[i]).max()); }
            }
            Cells start = new Cells(ks, k, c, (i, x) -> true);
            boolean[] in = new boolean[n], pinned = new boolean[n];
            int[] rank = new int[n];
            for (int i = 0; i < n; i++) { in[i] = i < part; pinned[i] = i >= part; rank[i] = in[i] ? 0 : 1 + r.nextInt(4); }
            var plan = SortPlanner.plan(start, pinned, SortOrder.values()[r.nextInt(3)]);
            if (plan.isEmpty()) continue;
            runs++;
            if (fill == 1) fullRuns++;
            Net net = new Net();
            net.ks = ks; net.r = r; net.cl = new Box(k, c); net.sv = new Box(k, c); net.remote = new Box(k, c);
            net.lag = r.nextInt(30); net.jitter = r.nextBoolean() ? 0 : r.nextInt(6); net.cancel = r.nextInt(4);
            if (r.nextInt(5) == 0) {
                for (int i = 0; i < 3; i++) net.refused.add(r.nextInt(n));
                refusedRuns++;
            }
            boolean others = r.nextBoolean();
            int clickAt = r.nextInt(8) == 0 ? r.nextInt(150) : -1;
            int confirm = r.nextInt(4) == 0 ? 2 : 2 * (net.lag + net.jitter) + 2;
            var run = ClickRunner.sort(net, start, in, rank, plan, new int[] {1, 1, 5}[r.nextInt(3)], r.nextInt(2) * 3, confirm);
            net.run = run;
            long[] expect = totals(net.sv, nk);
            ClickRunner.Result res = null;
            boolean said = false;
            int t = 0;
            while (res != ClickRunner.Result.END) {
                net.step();
                if (others && r.nextInt(12) == 0 && t < 150) { // другой игрок забирает или кладёт
                    int i = r.nextInt(n);
                    if (net.sv.k[i] >= 0) { expect[net.sv.k[i]] -= net.sv.c[i]; net.sv.k[i] = -1; net.sv.c[i] = 0; }
                    else { int kind = r.nextInt(nk); net.sv.k[i] = kind; net.sv.c[i] = 1 + r.nextInt(ks.get(kind).max()); expect[kind] += net.sv.c[i]; }
                    net.changes();
                }
                net.held = r.nextInt(3) == 0 && t % 60 < 20;
                if (t == clickAt) { net.foreign++; net.player = true; net.cl.hk = 0; net.cl.hc = 1; playerRuns++; }
                res = run.tick();
                said |= res == ClickRunner.Result.NO_ROOM;
                if (res == ClickRunner.Result.STOPPED) stopped++;
                check(++t < 100000, "не закончил " + it);
            }
            check(net.afterPlayer == 0, "щёлкнули после игрока " + it);
            if (net.player) continue;
            for (int i = 0; i < 400; i++) net.step();
            check(Arrays.equals(expect, totals(net.sv, nk)), "потеря " + it);
            boolean[] all = new boolean[n];
            Arrays.fill(all, true);
            check(net.cl.cells(ks).sameAs(net.sv.cells(ks), all), "клиент разошёлся " + it);
            if (net.sv.hk >= 0) {
                for (int i = 0; i < n; i++) {
                    check(net.refused.contains(i) || !(net.sv.k[i] < 0 || net.sv.k[i] == net.sv.hk && net.sv.c[i] < ks.get(net.sv.hk).max()),
                            "в руке при свободном месте " + it + " lag=" + net.lag + " confirm=" + confirm + " refused=" + net.refused);
                }
                check(said, "не сказали, что некуда " + it);
                noRoom++;
            }
        }
        System.out.println("LagTest OK: прогонов " + runs + ", с полными ячейками " + fullRuns + ", с отказной ячейкой "
                + refusedRuns + ", с щелчком игрока " + playerRuns + ", остановок " + stopped + ", в руке без места " + noRoom);
        order();
    }

    /** Куда кладётся застрявшая вещь. */
    static void order() {
        List<Kind> ks = List.of(new Kind(0, "a", 64), new Kind(1, "b", 64));
        // 0 — своя часть, стопка того же; 1 — инвентарь, пусто; 2 — сундук, пусто; 3 — хотбар; 4 — закреплённая
        int[] rank = {0, 1, 2, 3, 4};
        int[][] cases = {{0, -1, -1, -1, -1, 0}, {1, -1, -1, -1, -1, 1}, {1, 0, -1, -1, -1, 1}, {1, 1, 0, -1, -1, 2},
                {1, 1, 1, -1, -1, 3}, {1, 1, 1, 1, -1, 4}};
        for (int[] t : cases) {
            int[] k = Arrays.copyOf(t, 5), c = new int[5];
            for (int i = 0; i < 5; i++) c[i] = k[i] < 0 ? 0 : 10;
            List<Integer> clicked = new ArrayList<>();
            int[] held = {5};
            boolean[] gone = {false};
            ClickRunner.Window w = new ClickRunner.Window() {
                public boolean valid() { return true; }
                public Cells read() { return new Cells(ks, k, c, (i, x) -> true).held(gone[0] ? 0 : -1, gone[0] ? held[0] : 0); }
                public void leftClick(int i) { clicked.add(i); gone[0] = false; }
                public void shiftClick(int i) {}
                public int playerClicks() { return 0; }
            };
            boolean[] part = {true, false, false, false, false};
            ClickRunner run = ClickRunner.sort(w, w.read(), part, rank, List.of(), 1, 0, 2);
            run.tick();
            gone[0] = true;
            run.tick();
            check(clicked.equals(List.of(t[5])), "очерёдность " + Arrays.toString(t) + " " + clicked);
        }
        System.out.println("очерёдность OK");
    }
}
