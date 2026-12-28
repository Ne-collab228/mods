package studio.hvoya.lyra.logic;

import java.nio.file.Path;
import java.util.function.UnaryOperator;

/** Где Lyra держит remote.port. */
public final class DataDir {
    private DataDir() {
    }

    public static Path find(String override, String os, UnaryOperator<String> env, String home) {
        if (override != null && !override.isBlank()) return Path.of(override);
        if (os.toLowerCase(java.util.Locale.ROOT).startsWith("windows")) {
            String local = env.apply("LOCALAPPDATA");
            return local == null || local.isBlank() ? Path.of(home, "AppData", "Local", "Lyra") : Path.of(local, "Lyra");
        }
        String data = env.apply("XDG_DATA_HOME");
        return data == null || data.isBlank() ? Path.of(home, ".local", "share", "Lyra") : Path.of(data, "Lyra");
    }
}
