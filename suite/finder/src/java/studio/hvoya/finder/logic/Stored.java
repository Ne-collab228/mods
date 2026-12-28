package studio.hvoya.finder.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Один вид предметов в контейнере. Названия на языке игры не хранятся, если их можно собрать заново:
 * вместо них ключ перевода, зелье и зачарования. Объект после создания не меняют.
 */
public class Stored {
    private static final int MAX_NAME = 100;

    public String id;
    /** Только то, что нельзя перевести: имя с наковальни, название книги, предмет от плагина. */
    public String name;
    /** Ключ перевода названия, если оно не такое, как у обычного предмета этого id (зелья, стрелы). */
    public String key;
    /** Id зелья: отличает усиленные и долгие. */
    public String potion;
    /** Зачарования книги вида «minecraft:sharpness=5», по алфавиту. */
    public List<String> enchants;
    public int count;
    private transient String identity;

    public Stored() {
    }

    public Stored(String id, String name, int count) {
        this(id, name, null, null, null, count);
    }

    public Stored(String id, String name, String key, String potion, List<String> enchants, int count) {
        this.id = id;
        // Обрезаем здесь: у записи и у стопки из открытого окна названия должны совпадать.
        this.name = cut(name);
        this.key = cut(key);
        this.potion = cut(potion);
        if (enchants != null && !enchants.isEmpty()) {
            this.enchants = new ArrayList<>(enchants);
            this.enchants.sort(null);
        }
        this.count = count;
    }

    private static String cut(String text) {
        if (text == null || text.isEmpty()) return null;
        if (text.length() <= MAX_NAME) return text;
        // Половина суррогатной пары не переживёт запись в UTF-8.
        return text.substring(0, Character.isHighSurrogate(text.charAt(MAX_NAME - 1)) ? MAX_NAME - 1 : MAX_NAME);
    }

    /** Одинаковые ли это предметы — без оглядки на количество и язык. */
    public String identity() {
        if (identity == null) identity = id + '\n' + name + '\n' + key + '\n' + potion + '\n' + enchants;
        return identity;
    }

    /** Запись старого вида: без ключа, зелья и зачарований. */
    public boolean plain() {
        return key == null && potion == null && enchants == null;
    }

    /** Подходит ли стопка из открытого окна под то, что искали. */
    public boolean matches(Stored stack, String stackName) {
        if (identity().equals(stack.identity())) return true;
        // Старая запись могла хранить готовое название зелья: сверяем по нему.
        return plain() && !stack.plain() && name != null && id.equals(stack.id) && Objects.equals(name, cut(stackName));
    }
}
