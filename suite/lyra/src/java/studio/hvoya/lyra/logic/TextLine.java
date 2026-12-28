package studio.hvoya.lyra.logic;

/** Однострочное поле ввода: текст и курсор. Длина — в символах, пары UTF-16 не рвутся. */
public final class TextLine {
    private final int limit;
    private final StringBuilder text = new StringBuilder();
    private int cursor;

    public TextLine(int limit) {
        this.limit = limit;
    }

    public String text() {
        return text.toString();
    }

    public int cursor() {
        return cursor;
    }

    public void insert(String added) {
        for (int i = 0; i < added.length(); ) {
            int c = added.codePointAt(i);
            i += Character.charCount(c);
            // На 1.21.1 пара UTF-16 приходит двумя вызовами: половинки принимаем по одной.
            if (Character.isISOControl(c) || c == '§') continue;
            if (text.length() + Character.charCount(c) > limit) break;
            text.insert(cursor, Character.toChars(c));
            cursor += Character.charCount(c);
        }
    }

    /** word — сразу слово (Ctrl+Backspace). */
    public void backspace(boolean word) {
        if (cursor == 0) return;
        int from = cursor - Character.charCount(text.codePointBefore(cursor));
        if (word) {
            from = cursor;
            while (from > 0 && text.charAt(from - 1) == ' ') from--;
            while (from > 0 && text.charAt(from - 1) != ' ') from--;
        }
        text.delete(from, cursor);
        cursor = from;
    }

    public void delete() {
        if (cursor < text.length()) text.delete(cursor, cursor + Character.charCount(text.codePointAt(cursor)));
    }

    public void move(int by) {
        if (by < 0 && cursor > 0) cursor -= Character.charCount(text.codePointBefore(cursor));
        if (by > 0 && cursor < text.length()) cursor += Character.charCount(text.codePointAt(cursor));
    }

    public void home() {
        cursor = 0;
    }

    public void end() {
        cursor = text.length();
    }

    public void clear() {
        text.setLength(0);
        cursor = 0;
    }
}
