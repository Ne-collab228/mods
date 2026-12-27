package studio.hvoya.finder.logic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Запомненный контейнер. Двойной сундук — одна запись: главный блок и вторая половина. */
public class Chest {
    public static final int MAX_KINDS = 54;
    private static final int MAX_NAME = 100;

    public String dimension;
    /** Вид контейнера (chest, trapped, barrel, shulker): по нему узнаём его снова. null — любой. */
    public String kind;
    public int x, y, z;
    /** Вторая половина двойного сундука; у одиночного все три null. */
    public Integer x2, y2, z2;
    /** Список после создания не меняют: его же видит поток, который пишет файл. */
    public List<Stored> items = new ArrayList<>();
    /** Когда видели в последний раз, мс. */
    public long seen;
    /** Когда запись менялась: при слиянии с файлом побеждает более свежая. */
    public long updated;
    /** На месте контейнера сейчас не видно: запись прячем, но храним. */
    public boolean missing;
    /** Половину сломали: содержимое надо перечитать, открыв сундук. */
    public boolean stale;
    /** С какого тика блока не видно; -1 — видно или неизвестно. */
    transient long goneSince = -1;

    public Chest() {
    }

    public Chest(String dimension, String kind, Pos first, Pos second, List<Stored> items, long seen) {
        if (second != null && Pos.before(second, first)) {
            Pos swap = first;
            first = second;
            second = swap;
        }
        this.dimension = dimension;
        this.kind = kind;
        place(first, second);
        this.items = merge(items);
        this.seen = seen;
        this.updated = seen;
    }

    void place(Pos first, Pos second) {
        x = first.x();
        y = first.y();
        z = first.z();
        x2 = second == null ? null : second.x();
        y2 = second == null ? null : second.y();
        z2 = second == null ? null : second.z();
    }

    Chest copy() {
        Chest copy = new Chest();
        copy.dimension = dimension;
        copy.kind = kind;
        copy.place(pos(), second());
        copy.items = items;
        copy.seen = seen;
        copy.updated = updated;
        copy.missing = missing;
        copy.stale = stale;
        return copy;
    }

    public Pos pos() {
        return new Pos(x, y, z);
    }

    public Pos second() {
        return x2 == null || y2 == null || z2 == null ? null : new Pos(x2, y2, z2);
    }

    public boolean covers(Pos pos) {
        return pos.equals(pos()) || pos.equals(second());
    }

    public boolean overlaps(Chest other) {
        return Objects.equals(dimension, other.dimension)
                && (covers(other.pos()) || other.second() != null && covers(other.second()));
    }

    public double distance(double px, double py, double pz) {
        double first = pos().distance(px, py, pz);
        return second() == null ? first : Math.min(first, second().distance(px, py, pz));
    }

    /** Одинаковые стопки складываются, пустые и битые отбрасываются, размер ограничен. */
    static List<Stored> merge(List<Stored> raw) {
        Map<String, Stored> merged = new LinkedHashMap<>();
        if (raw != null) {
            for (Stored item : raw) {
                if (item == null || item.id == null || item.id.isEmpty() || item.id.length() > 200 || item.count <= 0) continue;
                Stored sum = merged.get(item.identity());
                if (sum == null && merged.size() >= MAX_KINDS) continue;
                long count = item.count + (sum == null ? 0L : sum.count);
                Stored next = new Stored(item.id, cut(item.name), cut(item.key), cut(item.potion), item.enchants,
                        (int) Math.min(Integer.MAX_VALUE, count));
                merged.put(item.identity(), next);
            }
        }
        return new ArrayList<>(merged.values());
    }

    private static String cut(String text) {
        if (text == null || text.isEmpty()) return null;
        return text.length() > MAX_NAME ? text.substring(0, MAX_NAME) : text;
    }

    boolean isValid() {
        return dimension != null && !dimension.isEmpty();
    }
}
