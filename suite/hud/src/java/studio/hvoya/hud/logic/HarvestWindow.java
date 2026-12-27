package studio.hvoya.hud.logic;

import java.util.ArrayDeque;
import java.util.Deque;

/** Урожай за последний час (скользящее окно) и за всё время в мире. Время передают снаружи. */
public final class HarvestWindow {
    public static final long WINDOW_MILLIS = 60 * 60 * 1000L;

    private final Deque<Long> times = new ArrayDeque<>();
    private long total;

    public void add(long now) {
        times.addLast(now);
        total++;
        prune(now);
    }

    public int lastHour(long now) {
        prune(now);
        return times.size();
    }

    public long total() {
        return total;
    }

    public void reset() {
        times.clear();
        total = 0;
    }

    private void prune(long now) {
        while (!times.isEmpty() && now - times.peekFirst() >= WINDOW_MILLIS) times.removeFirst();
    }
}
