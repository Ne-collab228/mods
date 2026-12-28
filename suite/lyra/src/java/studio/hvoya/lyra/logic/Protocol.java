package studio.hvoya.lyra.logic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Разбор строк Lyra. Всё, чего нет или что не того вида, заменяется значением по умолчанию:
 * чужие поля и ошибки другой стороны не должны ронять игру.
 */
public final class Protocol {
    private static final int MAX_TEXT = 300;
    private static final int MAX_ITEMS = 500;

    private Protocol() {
    }

    /** null — не объект JSON. */
    public static JsonObject parse(String line) {
        try {
            JsonElement element = JsonParser.parseString(line);
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (RuntimeException | StackOverflowError e) {
            return null;
        }
    }

    public static String hello(String token, String client) {
        JsonObject object = new JsonObject();
        object.addProperty("hello", 1);
        object.addProperty("token", token);
        object.addProperty("client", client);
        return object.toString();
    }

    public static Set<String> features(JsonObject hello) {
        Set<String> result = new HashSet<>();
        for (JsonElement e : array(hello, "features")) {
            if (e.isJsonPrimitive()) result.add(e.getAsString());
        }
        return result;
    }

    public static State state(JsonObject o) {
        JsonObject track = object(o, "track");
        JsonObject colors = object(o, "colors");
        JsonObject source = object(o, "source");
        JsonElement error = o.get("error");
        String problem = null;
        if (error != null && error.isJsonPrimitive()) problem = clean(error.getAsString());
        else if (error != null && error.isJsonObject()) problem = text(error.getAsJsonObject(), "message");
        if (problem != null && problem.isEmpty()) problem = null;
        return new State(track == null ? null : track(track), flag(o, "playing"), flag(o, "buffering"),
                Math.max(0, number(o, "positionMs", 0)), Math.max(0, number(o, "durationMs", 0)),
                Math.max(0, Math.min(1, real(o, "volume", 1))), flag(o, "muted"),
                oneOf(text(o, "repeat"), "OFF", "ALL", "ONE"), flag(o, "shuffle"), flag(o, "canLike"),
                source == null ? "OTHER" : oneOf(text(source, "kind"), "OTHER", "WAVE", "ALBUM", "PLAYLIST", "LIKED",
                        "SEARCH"),
                colors == null ? 0 : color(text(colors, "background")),
                colors == null ? 0 : color(text(colors, "accent")), problem);
    }

    public static Track track(JsonObject o) {
        return new Track(raw(o, "id"), text(o, "title"), text(o, "artists"), text(o, "album"),
                Math.max(0, number(o, "durationMs", 0)), raw(o, "cover"),
                oneOf(text(o, "like"), "NONE", "LIKE", "DISLIKE"), flag(o, "explicit"));
    }

    public static QueueData queue(JsonObject o) {
        List<Track> items = new ArrayList<>();
        for (JsonElement e : array(o, "items")) {
            // Негодный элемент не выбрасываем: от его места зависят номера остальных.
            if (items.size() < MAX_ITEMS) items.add(track(e.isJsonObject() ? e.getAsJsonObject() : new JsonObject()));
        }
        return new QueueData((int) number(o, "index", -1), (int) Math.max(0, number(o, "offset", 0)), items);
    }

    public static List<Item> items(JsonObject o) {
        List<Item> items = new ArrayList<>();
        for (JsonElement e : array(o, "items")) {
            if (!e.isJsonObject() || items.size() >= MAX_ITEMS) {
                // Пустая строка вместо негодной: playFrom считает по номеру.
                if (items.size() < MAX_ITEMS) items.add(new Item("", "", "", "", "", null));
                continue;
            }
            JsonObject item = e.getAsJsonObject();
            JsonObject track = object(item, "track");
            items.add(new Item(text(item, "kind"), raw(item, "ref"), text(item, "title"), text(item, "subtitle"),
                    raw(item, "cover"), track == null ? null : track(track)));
        }
        return items;
    }

    public static Lyrics lyrics(JsonObject o) {
        List<Lyrics.Line> lines = new ArrayList<>();
        for (JsonElement e : array(o, "synced")) {
            if (e.isJsonObject() && lines.size() < 2000) {
                lines.add(new Lyrics.Line(Math.max(0, number(e.getAsJsonObject(), "ms", 0)),
                        text(e.getAsJsonObject(), "text")));
            }
        }
        if (!lines.isEmpty()) {
            lines.sort(Comparator.comparingLong(Lyrics.Line::ms));
            return new Lyrics(true, lines);
        }
        String plain = raw(o, "text");
        if (!plain.isBlank()) {
            for (String line : plain.split("\r?\n", 2000)) lines.add(new Lyrics.Line(-1, clean(line)));
        }
        return new Lyrics(false, Collections.unmodifiableList(lines));
    }

    /** «#rrggbb» в ARGB; 0 — не цвет. */
    public static int color(String hex) {
        if (hex.length() != 7 || hex.charAt(0) != '#') return 0;
        try {
            return 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static String text(JsonObject o, String key) {
        return clean(raw(o, key));
    }

    /** Без очистки: для id, ключей и текста, который ещё будет резаться на строки. */
    public static String raw(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    /** Знак § шрифт игры принял бы за оформление, а управляющие символы нарисовал бы квадратами. */
    static String clean(String value) {
        StringBuilder out = new StringBuilder(Math.min(value.length(), MAX_TEXT));
        for (int i = 0; i < value.length() && out.length() < MAX_TEXT; i++) {
            char c = value.charAt(i);
            if (c == '§') continue;
            out.append(Character.isISOControl(c) ? ' ' : c);
        }
        if (!out.isEmpty() && Character.isHighSurrogate(out.charAt(out.length() - 1))) out.setLength(out.length() - 1);
        return out.toString();
    }

    private static String oneOf(String value, String fallback, String... others) {
        for (String other : others) {
            if (other.equals(value)) return other;
        }
        return fallback;
    }

    public static boolean flag(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    public static long number(JsonObject o, String key, long fallback) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsLong() : fallback;
    }

    private static double real(JsonObject o, String key, double fallback) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : fallback;
    }

    public static JsonObject object(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static JsonArray array(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : new JsonArray();
    }
}
