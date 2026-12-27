package studio.hvoya.finder.logic;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Что найдено и в каком порядке это показывать. Указатель строится один раз при открытии окна,
 * после этого каждая буква запроса перебирает только виды предметов, а не все сундуки.
 */
public final class Search {
    /** Расстояние для сундука из другого измерения. */
    public static final double ELSEWHERE = Double.POSITIVE_INFINITY;

    /** Один сундук с искомым предметом. */
    public record Place(Chest chest, int count, double distance) {
        public boolean here() {
            return distance != ELSEWHERE;
        }
    }

    /** Один вид предметов: сколько всего и где. */
    public static final class Result {
        private final Stored item;
        private final List<Place> places = new ArrayList<>();
        private String name, sortName;
        private Matcher.Text text;
        private long total;
        private double nearest = ELSEWHERE;
        private int rank;
        private boolean sorted;

        private Result(Stored item) {
            this.item = item;
        }

        /** Запись предмета без языка: по ней обводят слоты. */
        public Stored item() {
            return item;
        }

        public String id() {
            return item.id;
        }

        public String name() {
            return name;
        }

        public int total() {
            return (int) Math.min(total, Integer.MAX_VALUE);
        }

        public double nearest() {
            return nearest;
        }

        /** Сундуки, ближние первыми. */
        public List<Place> places() {
            if (!sorted) {
                places.sort(Comparator.comparingDouble(Place::distance)
                        .thenComparing(p -> p.chest().seen, Comparator.reverseOrder()));
                sorted = true;
            }
            return places;
        }
    }

    private final List<Result> all = new ArrayList<>();
    private final Map<String, Result> kinds = new LinkedHashMap<>();
    private final Map<String, String> standards = new HashMap<>();
    private final List<Chest> chests;
    private final String dimension;
    private final double px, py, pz;
    private final int radius;
    private final Function<String, String> standard, translate;
    private int nextChest;
    private Iterator<Result> naming;
    private boolean ready;

    /**
     * Указатель строится порциями через {@link #step}, чтобы открытие окна не подвешивало игру.
     *
     * @param radius    дальше этого сундуки своего измерения не показываются; 0 — без ограничения
     * @param standard  название предмета по id на языке игры (null, если такого предмета больше нет)
     * @param translate перевод по ключу или null
     */
    public Search(Memory memory, String dimension, double px, double py, double pz, int radius,
                  Function<String, String> standard, Function<String, String> translate) {
        chests = new ArrayList<>(memory.chests);
        this.dimension = dimension;
        this.px = px;
        this.py = py;
        this.pz = pz;
        this.radius = radius;
        this.standard = standard;
        this.translate = translate;
    }

    /** Строит дальше не дольше nanos (но хотя бы один шаг); true — готово. */
    public boolean step(long nanos) {
        if (ready) return true;
        long start = System.nanoTime();
        while (nextChest < chests.size()) {
            add(chests.get(nextChest++));
            if (System.nanoTime() - start >= nanos) return false;
        }
        if (naming == null) naming = kinds.values().iterator();
        while (naming.hasNext()) {
            name(naming.next());
            if (System.nanoTime() - start >= nanos) return false;
        }
        all.sort(Comparator.comparingDouble((Result r) -> r.nearest).thenComparing(r -> r.sortName));
        ready = true;
        return true;
    }

    private void add(Chest chest) {
        if (chest.missing) return;
        double distance = chest.dimension.equals(dimension) ? chest.distance(px, py, pz) : ELSEWHERE;
        if (radius > 0 && distance != ELSEWHERE && distance > radius) return;
        for (Stored item : chest.items) {
            Result result = kinds.computeIfAbsent(item.identity(), k -> new Result(item));
            result.places.add(new Place(chest, item.count, distance));
            result.total += item.count;
            if (distance < result.nearest) result.nearest = distance;
        }
    }

    private void name(Result result) {
        Stored item = result.item;
        String base = standards.computeIfAbsent(item.id, standard);
        result.name = Names.shown(item, base, translate);
        result.sortName = Matcher.normalize(result.name);
        List<String> names = new ArrayList<>();
        names.add(result.name);
        if (item.plain() && item.name == null) names.add(base);
        if (item.potion != null) names.add(item.potion);
        if (item.enchants != null) names.addAll(item.enchants);
        result.text = new Matcher.Text(item.id, names.toArray(String[]::new));
        all.add(result);
    }

    /** Пока указатель не достроен, ничего не находит. */
    public List<Result> find(String query) {
        if (!ready) return List.of();
        String q = Matcher.normalize(query);
        String[] words = q.split(" ");
        List<Result> found = new ArrayList<>();
        for (Result result : all) {
            result.rank = result.text.rank(q, words);
            if (result.rank >= 0) found.add(result);
        }
        // Уже по расстоянию и названию; устойчивая сортировка только поднимает точные совпадения.
        found.sort(Comparator.comparingInt(r -> r.rank));
        return found;
    }
}
