package studio.hvoya.hud.logic;

/** Время суток и его запись. Здесь нет классов игры: проверяется обычными тестами. */
public final class TimeFormat {
    public static final int DAY = 24000;
    public static final int TICKS_PER_SECOND = 20;
    /** С этого тика можно лечь спать в ясную погоду: считаем это началом ночи. */
    public static final int NIGHT = 12542;

    private TimeFormat() {
    }

    public static long timeOfDay(long dayTime) {
        return Math.floorMod(dayTime, (long) DAY);
    }

    public static boolean isNight(long dayTime) {
        return timeOfDay(dayTime) >= NIGHT;
    }

    /** Сколько реальных секунд до следующих 24000, с округлением вверх: «0:00» не показываем раньше срока. */
    public static long secondsUntilDawn(long dayTime) {
        return (DAY - timeOfDay(dayTime) + TICKS_PER_SECOND - 1) / TICKS_PER_SECOND;
    }

    /** «7:05» или «1:02:03». */
    public static String clock(long seconds) {
        long s = Math.max(0, seconds);
        long hours = s / 3600;
        long minutes = s / 60 % 60;
        String tail = two(s % 60);
        return hours > 0 ? hours + ":" + two(minutes) + ":" + tail : minutes + ":" + tail;
    }

    private static String two(long value) {
        return value < 10 ? "0" + value : Long.toString(value);
    }
}
