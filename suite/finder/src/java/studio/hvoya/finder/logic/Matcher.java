package studio.hvoya.finder.logic;

import java.util.Locale;
import java.util.regex.Pattern;

/** Поиск по названию и по id: без учёта регистра, ё равно е. */
public final class Matcher {
    private static final Pattern CODES = Pattern.compile("§.");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private Matcher() {
    }

    public static String normalize(String text) {
        if (text == null) return "";
        if (text.indexOf('§') >= 0) text = CODES.matcher(text).replaceAll("");
        text = text.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
        return SPACES.matcher(text).replaceAll(" ");
    }

    /** Заранее приведённые строки одного предмета: чтобы не делать этого на каждую букву запроса. */
    public static final class Text {
        private final String id, path, all;
        private final String[] names;

        public Text(String id, String... rawNames) {
            this.id = normalize(id);
            path = this.id.substring(this.id.indexOf(':') + 1);
            names = new String[rawNames.length];
            StringBuilder joined = new StringBuilder(this.id).append('\n').append(path.replace('_', ' '));
            for (int i = 0; i < rawNames.length; i++) {
                names[i] = normalize(rawNames[i]);
                joined.append('\n').append(names[i]);
            }
            all = joined.toString();
        }

        /**
         * Чем меньше, тем лучше: 0 — название совпало целиком, 1 — начинается с запроса, 2 — все слова
         * где-то есть. -1 — не подходит. Пустой запрос подходит ко всему.
         *
         * @param query запрос после {@link #normalize}
         * @param words он же по словам
         */
        public int rank(String query, String[] words) {
            if (query.isEmpty()) return 2;
            for (String word : words) {
                if (all.indexOf(word) < 0) return -1;
            }
            int best = path.equals(query) || id.equals(query) ? 0 : path.startsWith(query) ? 1 : 2;
            for (String name : names) {
                if (name.equals(query)) return 0;
                if (name.startsWith(query)) best = Math.min(best, 1);
            }
            return best;
        }
    }

    public static int rank(String query, String id, String... names) {
        String q = normalize(query);
        return new Text(id, names).rank(q, q.split(" "));
    }
}
