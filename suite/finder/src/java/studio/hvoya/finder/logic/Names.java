package studio.hvoya.finder.logic;

import java.util.function.Function;

/** Название записи на текущем языке игры. translate отдаёт null, если перевода нет. */
public final class Names {
    private Names() {
    }

    public static String shown(Stored item, String standard, Function<String, String> translate) {
        String base = item.name;
        if (base == null && item.key != null) base = translate.apply(item.key);
        if (base == null) base = standard != null ? standard : item.id;
        StringBuilder out = new StringBuilder(base);
        if (item.potion != null) {
            String path = item.potion.substring(item.potion.indexOf(':') + 1);
            String mark = path.startsWith("strong_") ? "strong" : path.startsWith("long_") ? "long" : null;
            if (mark != null) out.append(" (").append(or(translate, "label.hvoya_finder.potion." + mark, mark)).append(')');
        }
        if (item.enchants != null) {
            String separator = " (";
            for (String enchant : item.enchants) {
                out.append(separator).append(enchant(enchant, translate));
                separator = ", ";
            }
            out.append(')');
        }
        return out.toString();
    }

    private static String enchant(String stored, Function<String, String> translate) {
        int cut = stored.lastIndexOf('=');
        String id = cut < 0 ? stored : stored.substring(0, cut);
        String level = cut < 0 ? "" : stored.substring(cut + 1);
        String name = or(translate, "enchantment." + id.replace(':', '.').replace('/', '.'),
                id.substring(id.indexOf(':') + 1).replace('_', ' '));
        return level.isEmpty() || level.equals("1") ? name
                : name + " " + or(translate, "enchantment.level." + level, level);
    }

    private static String or(Function<String, String> translate, String key, String fallback) {
        String found = translate.apply(key);
        return found == null ? fallback : found;
    }
}
