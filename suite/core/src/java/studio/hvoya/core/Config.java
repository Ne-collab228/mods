package studio.hvoya.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;

/** Настройки в config/имя.json. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private Config() {
    }

    /** Нет файла или он испорчен — значения по умолчанию (конструктор без аргументов). Null не бывает. */
    public static <T> T load(String name, Class<T> type) {
        return load(name, type, () -> {
            try {
                var constructor = type.getDeclaredConstructor();
                constructor.setAccessible(true);
                return constructor.newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("нет конструктора без аргументов: " + type, e);
            }
        });
    }

    public static <T> T load(String name, Class<T> type, Supplier<T> fallback) {
        Path file = file(name);
        if (Files.isRegularFile(file)) {
            try {
                T value = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), type);
                if (value != null) return value;
            } catch (IOException | RuntimeException e) {
                System.err.println("[__MOD_NAME__] не удалось прочитать " + file + ": " + e);
                try {
                    // Испорченный файл откладываем в сторону, чтобы не затереть его при сохранении.
                    Files.move(file, file.resolveSibling(name + ".broken.json"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                    // останется на месте
                }
            }
        }
        return fallback.get();
    }

    public static void save(String name, Object value) {
        Path file = file(name);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(value), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[__MOD_NAME__] не удалось сохранить " + file + ": " + e);
        }
    }

    private static Path file(String name) {
        return HvoyaMod.configDir().resolve(name + ".json");
    }
}
