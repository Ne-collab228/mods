package studio.hvoya.farmer;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * Узор посадки: прямоугольник клеток, который повторяется по всей зоне.
 * Строка rows идёт вдоль оси X, сами строки — вдоль оси Z.
 */
public record Scheme(String id, List<String> rows) {
    public static final int MAX_SIZE = 9;
    private static final String PRESET = "preset:";

    public static final List<Scheme> PRESETS = List.of(
            preset("wheat_9", square('w', 'w', 'w', 'w')),
            preset("four_9", square('w', 'c', 'p', 'b')),
            preset("rows", List.of("w", "c", "p", "b")),
            preset("checker", List.of("cp", "pc")),
            preset("pumpkin", List.of("u", ".")),
            preset("melon", List.of("m", ".")),
            preset("cane", List.of("s", ".", "s")),
            preset("wart", List.of("n")));

    private static Scheme preset(String name, List<String> rows) {
        return new Scheme(PRESET + name, rows);
    }

    /** Квадрат 9×9 с водой в центре, четыре четверти под свои культуры. */
    private static List<String> square(char a, char b, char c, char d) {
        List<String> rows = new ArrayList<>();
        for (int z = 0; z < 9; z++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < 9; x++) {
                // Четверти 5×4 закручены вокруг центра и не пересекаются.
                char cell = z < 4 && x < 5 ? a : x > 4 && z < 5 ? b : z > 4 && x > 3 ? c : d;
                row.append(x == 4 && z == 4 ? '.' : cell);
            }
            rows.add(row.toString());
        }
        return List.copyOf(rows);
    }

    public boolean isPreset() {
        return id.startsWith(PRESET);
    }

    public Component title() {
        return isPreset()
                ? Component.translatable("preset.hvoya_farmer." + id.substring(PRESET.length()))
                : Component.literal(id);
    }

    public int width() {
        return rows.get(0).length();
    }

    public int height() {
        return rows.size();
    }

    public Plant at(int x, int z) {
        String row = rows.get(Math.floorMod(z, height()));
        return Plant.of(row.charAt(Math.floorMod(x, row.length())));
    }

    /** Защита от испорченного руками файла настроек. */
    public boolean isValid() {
        return id != null && rows != null && !rows.isEmpty() && rows.get(0) != null && !rows.get(0).isEmpty()
                && rows.stream().allMatch(row -> row != null && row.length() == rows.get(0).length());
    }
}
