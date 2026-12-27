package studio.hvoya.finder.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Один вид предметов в контейнере. Названия на языке игры не хранятся, если их можно собрать заново:
 * вместо них ключ перевода, зелье и зачарования. Объект после создания не меняют.
 */
public class Stored {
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
        this.name = name;
        this.key = key;
        this.potion = potion;
        if (enchants != null && !enchants.isEmpty()) {
            this.enchants = new ArrayList<>(enchants);
            this.enchants.sort(null);
        }
        this.count = count;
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
        return plain() && !stack.plain() && name != null && id.equals(stack.id) && Objects.equals(name, stackName);
    }
}
