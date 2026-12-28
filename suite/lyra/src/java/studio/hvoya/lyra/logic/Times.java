package studio.hvoya.lyra.logic;

public final class Times {
    private Times() {
    }

    public static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = s / 60 % 60;
        String seconds = (s % 60 < 10 ? "0" : "") + s % 60;
        return h == 0 ? m + ":" + seconds : h + ":" + (m < 10 ? "0" : "") + m + ":" + seconds;
    }

    /** Бегущая строка: стоит, едет до конца, стоит, возвращается. Сдвиг от 0 до overflow. */
    public static double marquee(int overflow, long timeMs) {
        if (overflow <= 0) return 0;
        long pause = 1500;
        long travel = overflow * 1000L / 18;
        long t = Math.floorMod(timeMs, 2 * (pause + travel));
        if (t < pause) return 0;
        t -= pause;
        if (t < travel) return (double) overflow * t / travel;
        t -= travel;
        if (t < pause) return overflow;
        return overflow - (double) overflow * (t - pause) / travel;
    }
}
