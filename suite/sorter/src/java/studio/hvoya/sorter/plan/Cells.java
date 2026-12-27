package studio.hvoya.sorter.plan;

import java.util.List;

/**
 * Снимок ячеек и курсора без классов игры. Виды предметов — номера в списке kinds, -1 — пусто.
 * click повторяет то, что игра делает по щелчку левой кнопкой.
 */
public final class Cells {
    public static final int EMPTY = -1;

    /** Можно ли класть такой предмет в эту ячейку. */
    @FunctionalInterface
    public interface Accepts {
        boolean test(int cell, int kind);
    }

    public final List<Kind> kinds;
    private final int[] kind;
    private final int[] count;
    private final Accepts accepts;
    private int heldKind = EMPTY;
    private int heldCount;

    public Cells(List<Kind> kinds, int[] kind, int[] count, Accepts accepts) {
        this.kinds = kinds;
        this.kind = kind.clone();
        this.count = count.clone();
        this.accepts = accepts;
        for (int i = 0; i < kind.length; i++) {
            if (this.count[i] <= 0 || this.kind[i] < 0) {
                this.kind[i] = EMPTY;
                this.count[i] = 0;
            }
        }
    }

    /** Задаёт, что сейчас на курсоре. */
    public Cells held(int what, int amount) {
        heldKind = amount > 0 && what >= 0 ? what : EMPTY;
        heldCount = heldKind == EMPTY ? 0 : amount;
        return this;
    }

    public Cells copy() {
        Cells copy = new Cells(kinds, kind, count, accepts);
        return copy.held(heldKind, heldCount);
    }

    public int size() {
        return kind.length;
    }

    public int kind(int cell) {
        return kind[cell];
    }

    public int count(int cell) {
        return count[cell];
    }

    public int heldKind() {
        return heldKind;
    }

    public int heldCount() {
        return heldCount;
    }

    public boolean accepts(int cell, int what) {
        return accepts.test(cell, what);
    }

    public int max(int what) {
        return kinds.get(what).max();
    }

    public void click(int cell) {
        if (heldKind == EMPTY) {
            heldKind = kind[cell];
            heldCount = count[cell];
            kind[cell] = EMPTY;
            count[cell] = 0;
            return;
        }
        if (!accepts.test(cell, heldKind)) return;
        if (kind[cell] == EMPTY || kind[cell] == heldKind) {
            int moved = Math.max(0, Math.min(heldCount, max(heldKind) - count[cell]));
            if (moved == 0) return;
            kind[cell] = heldKind;
            count[cell] += moved;
            heldCount -= moved;
            if (heldCount == 0) heldKind = EMPTY;
        } else if (heldCount <= max(heldKind)) {
            int oldKind = kind[cell];
            int oldCount = count[cell];
            kind[cell] = heldKind;
            count[cell] = heldCount;
            heldKind = oldKind;
            heldCount = oldCount;
        }
    }

    /** Совпадают ли содержимое ячеек из part и курсор. */
    public boolean sameAs(Cells other, boolean[] part) {
        for (int i = 0; i < kind.length; i++) {
            if (part[i] && (kind[i] != other.kind[i] || count[i] != other.count[i])) return false;
        }
        return heldKind == other.heldKind && heldCount == other.heldCount;
    }
}
