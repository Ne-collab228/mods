package studio.hvoya.finder.logic;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
     * Ключ мира на чужом сервере. У мира, открытого для сети, порт каждый раз новый, поэтому он узнаётся
     * по объявленному названию («игрок - мир»).
     */
    public static String server(String address, boolean lan, String announced) {
        if (lan && announced != null && !announced.isBlank()) return "lan:" + announced.trim();
        return address(address);
    }

    /**
     * Одиночный мир: случайная метка в файле внутри папки мира, поэтому переименованный или перенесённый
     * мир память не теряет, а созданный заново с тем же именем начинает с чистого листа. Рядом с меткой
     * записана папка: если там всё ещё лежит мир с той же меткой, этот — копия и получает свою.
     *
     * @return null, если метку сейчас не прочитать или не записать: тогда надо попробовать позже
     */
    public static String singleplayer(Path folder) {
        Path marker = folder.resolve(MARKER);
        try {
            String text = Files.notExists(marker) ? "" : Files.readString(marker, StandardCharsets.UTF_8);
            String[] lines = text.split("\n", 2);
            String id = lines[0].trim();
            String home = lines.length > 1 ? lines[1].trim() : "";
            if (!id.isEmpty() && !home.isEmpty() && copyOf(folder, Path.of(home), id)) id = "";
            if (id.isEmpty()) id = UUID.randomUUID().toString();
            String wanted = id + "\n" + folder;
            if (!wanted.equals(text)) {
                try {
                    write(marker, wanted);
                } catch (IOException e) {
                    // Та же метка уже на диске — ею и пользуемся, а новую без записи заводить нельзя.
                    if (!id.equals(lines[0].trim())) throw e;
                }
            }
            return "save:" + id;
        } catch (IOException | RuntimeException e) {
            System.err.println("[Hvoya Finder] не удалось прочитать метку мира: " + e);
            return null;
        }
    }

    private static boolean copyOf(Path folder, Path home, String id) throws IOException {
        Path other = home.resolve(MARKER);
        // Та же папка под другим написанием (регистр, ссылка) — не копия.
        if (!Files.exists(other) || Files.isSameFile(home, folder)) return false;
        return Files.readString(other, StandardCharsets.UTF_8).split("\n", 2)[0].trim().equals(id);
    }

    private static void write(Path marker, String text) throws IOException {
        Path temp = marker.resolveSibling(MARKER + ".tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        Files.move(temp, marker, StandardCopyOption.REPLACE_EXISTING);
    }
}
