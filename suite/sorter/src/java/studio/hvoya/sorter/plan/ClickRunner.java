package studio.hvoya.sorter.plan;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Выполняет щелчки понемногу, тик за тиком, и перед каждым сверяется с тем, что должно лежать в ячейках.
 * Стоит хоть чему-то разойтись с расчётом (окно закрыли, вещь взяли мышью, сундук изменил другой игрок,
 * сервер отменил щелчок) — останавливается.
 *
 * <p>Сервер отвечает с задержкой: если он не принял первый щелчок хода, второй всё равно выполнит и оставит
 * вещь на курсоре, а узнаем мы об этом позже. Поэтому и после остановки, и после последнего хода исполнитель
 * ещё следит за курсором и кладёт такую вещь обратно. Пока игрок сам не щёлкнул, всё на курсоре — из-за нас.
 */
public final class ClickRunner {
    /** Открытое окно глазами исполнителя. Ячейки — все, куда можно класть: сундук и инвентарь игрока. */
    public interface Window {
        /** То же ли это окно, с которого начали. */
        boolean valid();

        /** Что сейчас в ячейках и на курсоре. Незнакомый предмет — вид с номером, которого не было в расчёте. */
        Cells read();

        void leftClick(int cell);

        void shiftClick(int cell);

        /** Сколько раз щёлкали не мы: игрок или другой мод. */
        int playerClicks();

        /** Держит ли игрок кнопку мыши. */
        default boolean mouseHeld() {
            return false;
        }
    }

    public enum Result {
        /** Ещё щёлкаем. */
        RUNNING,
        /** Только что остановились: что-то разошлось с расчётом. */
        STOPPED,
        /** Вещь на курсоре, и положить её некуда. Говорится один раз. */
        NO_ROOM,
        /** Всё нащёлкано или брошено, следим за курсором. */
        WATCHING,
        /** Можно забыть. */
        END
    }

    /** Сколько ходов можно отправить, не выждав ответа сервера. */
    public static final int MAX_UNCONFIRMED = 8;
    /** Сколько раз подряд пробуем положить вещь, прежде чем сдаться. */
    private static final int MAX_RESCUES = 40;

    private final Window window;
    private final Deque<SortPlanner.Move> moves = new ArrayDeque<>();
    private final Deque<Integer> shifts = new ArrayDeque<>();
    /** Тики, в которые отправлены ещё не подтверждённые ходы. */
    private final Deque<Long> sent = new ArrayDeque<>();
    private final Cells expected;
    /** Какие ячейки сверять перед ходом: сортируемая часть или сундук. */
    private final boolean[] part;
    /** Очерёдность ячеек для вещи с курсора: чем меньше число, тем раньше. */
    private final int[] rank;
    /** Ячейки, по которым уже щёлкали, спасая вещь, а она осталась на курсоре. */
    private final BitSet tried = new BitSet();
    /** Сколько каждого вида мы сами добавили в сундук переносом с Shift. */
    private final Map<Integer, Integer> added = new HashMap<>();
    private final int movesPerStep;
    private final int delay;
    private final int confirm;
    private final int watch;
    private final int clicksBefore;

    private long now;
    private int wait;
    private boolean clicking = true;
    private boolean over;
    private boolean told;
    private int watchLeft;
    private int rescues;
    /** Сколько тиков ещё не трогать курсор после попытки положить вещь. */
    private int cooldown;

    private ClickRunner(Window window, Cells start, boolean[] part, int[] rank, int movesPerStep, int delay,
            int confirm) {
        this.window = window;
        this.expected = start.copy();
        this.part = part.clone();
        this.rank = rank.clone();
        this.movesPerStep = Math.max(1, movesPerStep);
        this.delay = Math.max(0, delay);
        this.confirm = Math.max(1, confirm);
        // С запасом на скачки задержки.
        this.watch = Math.max(100, this.confirm * 4);
        this.clicksBefore = window.playerClicks();
    }

    /**
     * Сортировка. start — то, по чему составляли план.
     *
     * @param rank    очерёдность ячеек для вещи, оставшейся на курсоре
     * @param confirm через сколько тиков ответ сервера на щелчок уже точно пришёл бы
     */
    public static ClickRunner sort(Window window, Cells start, boolean[] part, int[] rank,
            List<SortPlanner.Move> plan, int movesPerStep, int delay, int confirm) {
        ClickRunner runner = new ClickRunner(window, start, part, rank, movesPerStep, delay, confirm);
        runner.moves.addAll(plan);
        return runner;
    }

    /** Перенос с Shift: cells — что перекладывать, chest — где ячейки сундука. */
    public static ClickRunner shift(Window window, Cells start, boolean[] chest, int[] rank, List<Integer> cells,
            int movesPerStep, int delay, int confirm) {
        ClickRunner runner = new ClickRunner(window, start, chest, rank, movesPerStep, delay, confirm);
        runner.shifts.addAll(cells);
        return runner;
    }

    public boolean clicking() {
        return clicking && !over;
    }

    public Result tick() {
        if (over) return Result.END;
        boolean was = clicking;
        // Окно сменилось или игрок щёлкнул сам: дальше вещь на курсоре — не наша забота.
        if (!window.valid() || window.playerClicks() != clicksBefore) {
            over = true;
            return was ? Result.STOPPED : Result.END;
        }
        now++;
        if (!clicking) return watchCursor();
        if (window.read().heldKind() != Cells.EMPTY) return stop();
        if (wait > 0) {
            wait--;
            return Result.RUNNING;
        }
        while (!sent.isEmpty() && now - sent.peek() >= confirm) sent.poll();
        for (int n = 0; n < movesPerStep && sent.size() < MAX_UNCONFIRMED && pending(); n++) {
            boolean ok = moves.isEmpty() ? shiftOne() : moveOne(moves.poll());
            if (!ok) return stop();
        }
        wait = delay;
        if (pending()) return Result.RUNNING;
        clicking = false;
        watchLeft = watch;
        return Result.WATCHING;
    }

    private boolean pending() {
        return !moves.isEmpty() || !shifts.isEmpty();
    }

    private Result stop() {
        moves.clear();
        shifts.clear();
        clicking = false;
        watchLeft = watch;
        if (!window.valid()) over = true;
        return Result.STOPPED;
    }

    private Result watchCursor() {
        Cells cells = window.read();
        if (cooldown > 0) cooldown--;
        if (cells.heldKind() != Cells.EMPTY) {
            // Пока идут старые ответы, курсор может казаться занятым, хотя вещь уже положена.
            // А пока игрок держит кнопку мыши, в окне не щёлкаем.
            if (cooldown > 0 || window.mouseHeld()) return Result.WATCHING;
            int cell = rescues < MAX_RESCUES ? place(cells) : -1;
            if (cell >= 0) {
                window.leftClick(cell);
                tried.set(cell);
                // Задержка могла оказаться больше расчётной: каждый раз ждём дольше.
                cooldown = Math.min(watch / 2, Math.max(confirm, 4) << Math.min(rescues, 4));
                rescues++;
                watchLeft = watch;
                return Result.WATCHING;
            }
            if (!told) {
                told = true;
                return Result.NO_ROOM;
            }
        }
        if (--watchLeft > 0) return Result.WATCHING;
        over = true;
        return Result.END;
    }

    /** Куда положить вещь с курсора: сначала туда, где ещё не пробовали; -1 — некуда. */
    private int place(Cells cells) {
        int cell = best(cells);
        if (cell < 0 && !tried.isEmpty()) {
            // Перепробовали всё: идём по второму кругу.
            tried.clear();
            cell = best(cells);
        }
        return cell;
    }

    /**
     * Лучшая ячейка: по очерёдности, а среди равных свободная раньше стопки таких же. Свободная надёжнее:
     * если на сервере курсор уже пуст, щелчок по ней ничего не сделает, а по стопке — снова поднимет её.
     */
    private int best(Cells cells) {
        int kind = cells.heldKind();
        int best = -1;
        int score = Integer.MAX_VALUE;
        for (int i = 0; i < rank.length; i++) {
            if (tried.get(i) || !cells.accepts(i, kind)) continue;
            boolean empty = cells.kind(i) == Cells.EMPTY;
            if (!empty && !(cells.kind(i) == kind && cells.count(i) < cells.max(kind))) continue;
            int value = rank[i] * 2 + (empty ? 0 : 1);
            if (value < score) {
                score = value;
                best = i;
            }
        }
        return best;
    }

    private boolean shiftOne() {
        int cell = shifts.poll();
        Cells cells = window.read();
        int kind = cells.kind(cell);
        // Ячейка опустела или в ней уже другое — не щёлкаем.
        if (kind != expected.kind(cell) || kind == Cells.EMPTY) return false;
        // Того, что лежало в сундуке до переноса, уже нет или места не стало: эту вещь пропускаем.
        int before = inChest(cells, kind);
        if (before <= added.getOrDefault(kind, 0) || !DepositPlanner.hasRoom(cells, part, kind)) return true;
        sent.add(now);
        window.shiftClick(cell);
        if (!window.valid()) return false;
        added.merge(kind, inChest(window.read(), kind) - before, Integer::sum);
        return true;
    }

    /** Сколько предметов этого вида лежит в ячейках part (при переносе это сундук). */
    private int inChest(Cells cells, int kind) {
        int total = 0;
        for (int i = 0; i < cells.size(); i++) {
            if (part[i] && cells.kind(i) == kind) total += cells.count(i);
        }
        return total;
    }

    private boolean moveOne(SortPlanner.Move move) {
        if (!window.read().sameAs(expected, part)) return false;
        sent.add(now);
        for (int cell : move.clicks()) {
            window.leftClick(cell);
            expected.click(cell);
            if (!window.valid() || !window.read().sameAs(expected, part)) return false;
        }
        return true;
    }
}
