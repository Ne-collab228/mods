package studio.hvoya.finder.logic;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

/** Как отличать миры друг от друга. */
public final class Places {
    private static final String MARKER = "hvoya_finder.id";

    private Places() {
    }

    /** Адрес сервера без разницы в регистре, точки в конце и порта по умолчанию. */
    public static String address(String raw) {
        String text = raw.trim().toLowerCase(Locale.ROOT);
        if (text.endsWith(":25565") && (text.indexOf(':') == text.lastIndexOf(':') || text.startsWith("["))) {
            text = text.substring(0, text.length() - ":25565".length());
        }
        String port = "";
        int colon = text.lastIndexOf(':');
        if (colon >= 0 && text.indexOf(':') == colon) {
            port = text.substring(colon);
            text = text.substring(0, colon);
        }
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        return text + port;
    }

    /**
     * Одиночный мир: случайная метка в файле внутри папки мира. Удалили мир и создали новый с тем же
     * именем — метка другая. Если метку не записать, остаётся одно имя папки.
     */
    public static String singleplayer(Path folder, String name) {
        Path marker = folder.resolve(MARKER);
        try {
            try {
                if (Files.notExists(marker)) {
                    Files.writeString(marker, UUID.randomUUID().toString(), StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
                }
            } catch (FileAlreadyExistsException ignored) {
                // второе окно успело раньше
            }
            String id = Files.readString(marker, StandardCharsets.UTF_8).trim();
            return id.isEmpty() ? name : name + "#" + id;
        } catch (IOException e) {
            System.err.println("[Hvoya Finder] не удалось прочитать метку мира: " + e);
            return name;
        }
    }
}
