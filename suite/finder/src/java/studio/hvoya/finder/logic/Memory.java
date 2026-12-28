package studio.hvoya.finder.logic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Всё, что запомнено в одном мире или на одном сервере. */
public class Memory {
    public static final int MAX_CHESTS = 4000;
    private static final int MAX_GRAVES = 1000;
    /** Сколько тиков блока должно не быть, прежде чем поверить: заведомо дольше пинга. */
    public static final long GRACE = 200;

    /** Отметка об удалении: чтобы слияние с файлом не вернуло забытое. */
    public record Grave(String dimension, int x, int y, int z, long at) {
    }

    public int version = 2;
    public String world;
    public List<Chest> chests = new ArrayList<>();
    public List<Grave> graves = new ArrayList<>();
    /** Когда память этого мира стирали целиком: всё более старое не возвращать. */
    public long clearedAt;

    public Memory() {
    }

    public Memory(String world) {
        this.world = world;
    }

    /** Новая запись заменяет все, что занимали те же блоки (сундуки объединяют и разбирают). */
    public void put(Chest chest) {
        chests.removeIf(chest::overlaps);
        chests.add(chest);
        trim(MAX_CHESTS);
    }

    public void clear(long now) {
        chests.clear();
        graves.clear();
        clearedAt = now;
    }

    /**
     * Сверяет записи измерения с тем, что сейчас видно в мире. Блоку верят только если его не видно
     * дольше {@link #GRACE} тиков подряд: сервер мог ещё не прислать чанк или отменить поломку.
     * Пропавшему с виду блоку всё равно верить нельзя: за прокси по тому же адресу может быть другой мир,
     * а анти-xray прячет сундуки. Поэтому запись только помечается и возвращается, когда контейнер снова
     * на месте. Насовсем удаляется, если это одиночная игра или игрок сам сломал блок. Если от двойного
     * сундука видна одна половина, кто бы ни сломал другую, запись остаётся на ней и ждёт, чтобы
     * сундук открыли.
     *
     * @param kindAt вид контейнера в блоке: "" — там не контейнер, null — мир здесь не загружен
     * @param broken блоки, которые игрок ломал; на устоявших отметка снимается
     * @return изменилось ли что-нибудь
     */
    public boolean check(String dimension, Function<Pos, String> kindAt, Set<Pos> broken, boolean singleplayer,
                         long tick, long now) {
        boolean changed = false;
        for (var it = chests.iterator(); it.hasNext(); ) {
            Chest chest = it.next();
            if (!chest.dimension.equals(dimension)) continue;
            Pos first = chest.pos(), second = chest.second();
            String a = kindAt.apply(first);
            String b = second == null ? a : kindAt.apply(second);
            if (a == null || b == null) {
                chest.goneSince = -1;
                continue;
            }
            boolean firstThere = matches(chest, a), secondThere = matches(chest, b);
            if (firstThere && secondThere) {
                chest.goneSince = -1;
                broken.remove(first);
                if (second != null) broken.remove(second);
                if (chest.missing) {
                    chest.missing = false;
                    chest.updated = now;
                    changed = true;
                }
                continue;
            }
            if (chest.goneSince < 0) chest.goneSince = tick;
            if (tick - chest.goneSince < GRACE) continue;
            boolean firstSure = !firstThere && (singleplayer || broken.contains(first));
            boolean secondSure = !secondThere && second != null && (singleplayer || broken.contains(second));
            if (!firstThere && !secondThere && (firstSure || secondSure)) {
                bury(chest, now);
                it.remove();
                changed = true;
            } else if (second != null && firstThere != secondThere) {
                chest.place(firstThere ? first : second, null);
                broken.remove(firstThere ? second : first);
                chest.stale = true;
                chest.missing = false;
                chest.goneSince = -1;
                chest.updated = now;
                changed = true;
            } else if (!chest.missing) {
                chest.missing = true;
                chest.updated = now;
                changed = true;
            }
        }
        return changed;
    }

    /** Мир сменился или игрок перенёсся: прежние наблюдения не в счёт. */
    public void unsettle() {
        for (Chest chest : chests) chest.goneSince = -1;
    }

    private static boolean matches(Chest chest, String kind) {
        return !kind.isEmpty() && (chest.kind == null || chest.kind.equals(kind));
    }

    private void bury(Chest chest, long now) {
        graves.add(new Grave(chest.dimension, chest.x, chest.y, chest.z, now));
        Pos second = chest.second();
        if (second != null) graves.add(new Grave(chest.dimension, second.x(), second.y(), second.z(), now));
        if (graves.size() > MAX_GRAVES) graves.subList(0, graves.size() - MAX_GRAVES).clear();
    }

    public Chest at(String dimension, Pos pos) {
        for (Chest chest : chests) {
            if (chest.dimension.equals(dimension) && chest.covers(pos)) return chest;
        }
        return null;
    }

    /** При переполнении сначала забываются пропавшие, потом те, что не открывали дольше всех. */
    void trim(int max) {
        if (chests.size() <= max) return;
        chests.sort((a, b) -> a.missing != b.missing ? Boolean.compare(a.missing, b.missing) : Long.compare(b.seen, a.seen));
        chests.subList(max, chests.size()).clear();
    }

    /** Копия для записи в другом потоке. */
    public Memory snapshot() {
        Memory copy = new Memory(world);
        copy.chests = new ArrayList<>(chests.size());
        for (Chest chest : chests) copy.chests.add(chest.copy());
        copy.graves = new ArrayList<>(graves);
        copy.clearedAt = clearedAt;
        return copy;
    }

    /** Объединяет то, что в файле (его могло записать второе окно игры), с тем, что знаем мы. */
    static Memory merge(Memory disk, Memory ours) {
        Memory result = new Memory(ours.world);
        result.clearedAt = Math.max(disk.clearedAt, ours.clearedAt);
        Map<String, Long> buried = new HashMap<>();
        List<Grave> graves = new ArrayList<>(disk.graves);
        graves.addAll(ours.graves);
        for (Grave grave : graves) {
            if (grave.at() > result.clearedAt) {
                buried.merge(grave.dimension() + new Pos(grave.x(), grave.y(), grave.z()), grave.at(), Math::max);
            }
        }
        for (Grave grave : new java.util.LinkedHashSet<>(graves)) {
            if (grave.at() > result.clearedAt) result.graves.add(grave);
        }
        result.graves.sort((a, b) -> Long.compare(a.at(), b.at()));
        if (result.graves.size() > MAX_GRAVES) result.graves.subList(0, result.graves.size() - MAX_GRAVES).clear();

        List<Chest> all = new ArrayList<>(ours.chests);
        all.addAll(disk.chests);
        // Содержимое свежее у того, кто открывал позже; при равенстве — у кого позже менялась отметка.
        // Сортировка устойчивая: при полном равенстве берётся наша запись.
        all.sort((a, b) -> a.seen != b.seen ? Long.compare(b.seen, a.seen) : Long.compare(b.updated, a.updated));
        Set<String> taken = new HashSet<>();
        for (Chest chest : all) {
            // Забытое возвращает только новое открытие, а не смена отметки.
            if (chest.seen < result.clearedAt) continue;
            String first = chest.dimension + chest.pos();
            String second = chest.second() == null ? first : chest.dimension + chest.second();
            if (taken.contains(first) || taken.contains(second)) continue;
            if (chest.seen <= Math.max(buried.getOrDefault(first, -1L), buried.getOrDefault(second, -1L))) continue;
            taken.add(first);
            taken.add(second);
            result.chests.add(chest);
        }
        result.trim(MAX_CHESTS);
        return result;
    }

    /** После чтения из файла: всё лишнее и битое выбрасывается. */
    void clean() {
        List<Chest> good = new ArrayList<>();
        if (chests != null) {
            for (Chest chest : chests) {
                if (chest == null || !chest.isValid()) continue;
                chest.items = Chest.merge(chest.items);
                chest.updated = Math.max(chest.updated, chest.seen);
                chest.goneSince = -1;
                good.add(chest);
            }
        }
        chests = good;
        List<Grave> kept = new ArrayList<>();
        if (graves != null) {
            for (Grave grave : graves) {
                if (grave != null && grave.dimension() != null) kept.add(grave);
            }
        }
        graves = kept;
        trim(MAX_CHESTS);
    }
}
