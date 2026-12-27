package studio.hvoya.finder.logic;

import java.util.function.ToIntFunction;

/** Где и какой ширины строка подсветки наверху экрана. */
public final class StatusLine {
    /** Столько по краям оставлено блокам в углах (координаты из Hvoya HUD). */
    private static final int SIDE = 128;
    private static final int MIN_WIDTH = 160;

    private StatusLine() {
    }

    public static int maxWidth(int screenWidth) {
        return Math.max(Math.min(MIN_WIDTH, screenWidth - 8), screenWidth - 2 * SIDE);
    }

    /** Название укорачивается с многоточием, пока не влезет. */
    public static String fit(String name, int max, ToIntFunction<String> width) {
        if (width.applyAsInt(name) <= max) return name;
        int end = name.length();
        while (end > 0) {
            end = name.offsetByCodePoints(end, -1);
            String cut = name.substring(0, end).stripTrailing() + "…";
            if (width.applyAsInt(cut) <= max) return cut;
        }
        return "…";
    }

    /** Высота строки: под полосами боссов, как их расставляет игра. */
    public static int y(int bossBars, int screenHeight) {
        if (bossBars <= 0) return 4;
        int next = 12, shown = 0;
        while (shown < bossBars) {
            shown++;
            next += 19;
            if (next >= screenHeight / 3) break;
        }
        return 19 * shown + 2;
    }
}
