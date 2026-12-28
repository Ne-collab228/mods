package studio.hvoya.lyra.logic;

import java.util.List;

/** Текст песни. У несинхронного все ms равны -1. */
public record Lyrics(boolean synced, List<Line> lines) {
    public record Line(long ms, String text) {
    }

    /** Номер строки, которая звучит на positionMs; -1 — ещё ни одна или текст без времени. */
    public int current(long positionMs) {
        if (!synced) return -1;
        int low = 0, high = lines.size() - 1, found = -1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            if (lines.get(middle).ms() <= positionMs) {
                found = middle;
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return found;
    }
}
