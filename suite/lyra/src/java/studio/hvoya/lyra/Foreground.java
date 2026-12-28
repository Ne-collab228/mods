package studio.hvoya.lyra;

/** Windows не даёт чужому процессу вывести своё окно вперёд, пока тот, кто в фокусе, не разрешит. */
public final class Foreground {
    private Foreground() {
    }

    public static void allow(long pid) {
        if (pid <= 0 || pid > Integer.MAX_VALUE || !System.getProperty("os.name", "").startsWith("Windows")) return;
        try {
            com.sun.jna.Function.getFunction("user32", "AllowSetForegroundWindow")
                    .invokeInt(new Object[] {(int) pid});
        } catch (Throwable e) {
            // Без разрешения окно всё равно поднимется, только без фокуса.
        }
    }
}
