import studio.hvoya.finder.logic.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;

public class LogicTest {
    static int n;
    static void check(boolean ok, String what) { n++; if (!ok) throw new AssertionError(what); }
    static final Stored GEM = new Stored("minecraft:diamond", null, 1);
    static Chest chest(String dim, int x, long seen, Stored... items) {
        return new Chest(dim, "chest", new Pos(x, 64, 0), null, Arrays.asList(items), seen);
    }
    static Chest pair(int x, long seen, Stored... items) {
        return new Chest("o", "chest", new Pos(x, 64, 0), new Pos(x + 1, 64, 0), Arrays.asList(items), seen);
    }
    static final Map<String, String> EN = Map.of("item.minecraft.potion.effect.healing", "Potion of Healing",
            "enchantment.minecraft.sharpness", "Sharpness", "enchantment.minecraft.mending", "Mending",
            "enchantment.level.5", "V", "label.hvoya_finder.potion.strong", "strong");
    static final Map<String, String> RU = Map.of("item.minecraft.potion.effect.healing", "Зелье лечения",
            "enchantment.minecraft.sharpness", "Острота", "enchantment.minecraft.mending", "Починка",
            "enchantment.level.5", "V", "label.hvoya_finder.potion.strong", "усиленное");
    static final Map<String, String> STD = Map.of("minecraft:diamond", "Алмаз", "minecraft:diamond_axe", "Алмазный топор",
            "minecraft:potion", "Зелье", "minecraft:enchanted_book", "Зачарованная книга", "minecraft:name_tag", "Бирка");

    static List<Search.Result> find(Memory m, String q, int radius, Map<String, String> lang) {
        Search search = new Search(m, "o", 0.5, 64.5, 0.5, radius, STD::get, lang::get);
        while (!search.step(1_000_000_000)) { }
        return search.find(q);
    }

    static Map<Pos, String> world = new HashMap<>();
    static Set<Pos> broke = new HashSet<>();
    static long tick = 1000;
    /** Проверка, потом ещё одна после выдержки. */
    static boolean settled(Memory m, boolean single) {
        boolean a = m.check("o", world::get, broke, single, tick, tick);
        tick += Memory.GRACE;
        boolean b = m.check("o", world::get, broke, single, tick, tick);
        return a || b;
    }

    /** Щелчок по блоку вместе с номером пакета. */
    static void click(Gate<String> gate, String block, int sequence, long at) {
        gate.click(block, at);
        gate.sent(sequence);
    }

    /** Сервер отработал щелчок: состояние блока и подтверждение. */
    static void answered(Gate<String> gate, String block, int sequence, long at) {
        gate.updated(block::equals, at);
        gate.acked(sequence, at);
    }

    static final java.util.function.Predicate<String> ANY = block -> true;

    static String take(Gate<String> gate, long at) {
        return gate.take(ANY, false, at);
    }

    static void gates() {
        Gate<String> gate = new Gate<>();
        click(gate, "A", 1, 0);
        check("A".equals(take(gate, 5)) && take(gate, 6) == null, "one click one window");

        gate.reset();
        click(gate, "A", 1, 10); click(gate, "B", 2, 12);
        check(take(gate, 20) == null, "A then B, one window: whose is unknown");
        check("B".equals(take(gate, 21)), "the second window is certainly B's");

        gate.reset();
        click(gate, "A", 1, 40); click(gate, "A", 2, 42);
        check("A".equals(take(gate, 50)) && "A".equals(take(gate, 51)) && take(gate, 52) == null, "double click");

        // вид, размер и название подходят только одному
        gate.reset();
        click(gate, "single", 1, 0); click(gate, "double", 2, 1);
        check("double".equals(gate.take("double"::equals, false, 5)), "only one fits");
        check(take(gate, 6) == null, "own window clears older clicks");

        // случай из ревью: закрытый замком A, потом 50 сундуков раз в секунду
        gate.reset();
        click(gate, "A", 1, 0);
        answered(gate, "A", 1, 2);
        int remembered = 0;
        for (int i = 0; i < 50; i++) {
            long at = 20 + 20L * i;
            String chest = "B" + i;
            click(gate, chest, i + 2, at);
            String got = take(gate, at + 1);
            check(got == null || got.equals(chest), "never another chest");
            if (got != null) remembered++;
            answered(gate, chest, i + 2, at + 2);
        }
        check(remembered == 50, "locked chest does not block others: " + remembered);

        // то же без состояния блока: выручает подтверждение, чуть позже
        gate.reset();
        click(gate, "A", 1, 0);
        gate.acked(1, 2);
        click(gate, "B", 2, 100);
        check("B".equals(take(gate, 101)), "ack alone, later");

        // сервер, который присылает состояния блоков: одного подтверждения мало и при долгом лаге
        gate.reset();
        click(gate, "C", 1, 0);
        check("C".equals(take(gate, 2)), "open");
        gate.updated("C"::equals, 2); gate.acked(1, 3);
        click(gate, "A", 2, 10);
        gate.updated("C"::equals, 11);
        click(gate, "C", 3, 12);
        gate.updated("C"::equals, 13);
        gate.acked(3, 14);
        check("A".equals(take(gate, 200)), "no state for A yet: still waiting");
        gate.reset();
        click(gate, "C", 1, 0); answered(gate, "C", 1, 1);
        click(gate, "A", 2, 20); gate.acked(2, 21);
        click(gate, "B", 3, 150);
        check(take(gate, 160) == null, "3 s lag behind a translator: A not taken for B");

        // переводчик протокола подтверждает сразу, а окно и состояние блока приходят потом
        gate.reset();
        click(gate, "A", 1, 0);
        gate.acked(1, 1);
        click(gate, "B", 2, 30);
        gate.acked(2, 31);
        check(take(gate, 40) == null, "early ack: A's late window is not B's");

        // долгий пинг: сервер молчит 20 секунд
        gate.reset();
        click(gate, "A", 1, 1000); click(gate, "B", 2, 1300);
        check(take(gate, 1400) == null, "long lag: A not taken for B");

        // щелчки не по контейнеру
        gate.reset();
        gate.other(0); gate.sent(1);
        click(gate, "A", 2, 3);
        check("A".equals(take(gate, 8)), "placing a block first does not matter for a default title");
        gate.reset();
        click(gate, "A", 1, 0);
        gate.other(2); gate.sent(2);
        check(gate.take(ANY, true, 8) == null, "custom title: the other click may own the window");
        gate.reset();
        gate.other(0);
        check(gate.take(ANY, true, 5) == null, "other window alone");
        gate.reset();
        gate.other(0);
        click(gate, "A", 1, Gate.OTHER + 5);
        check("A".equals(gate.take(ANY, true, Gate.OTHER + 8)), "item use without number is forgotten soon");

        // пропущенный щелчок не крадёт номер следующего пакета
        gate.reset();
        click(gate, "A", 1, 0);
        gate.skip(); gate.sent(2);
        gate.acked(1, 2); gate.updated("A"::equals, 2);
        check(take(gate, 2 + Gate.LATE) == null, "skip keeps A's number");

        gate.reset();
        click(gate, "A", 1, 200);
        check(take(gate, 200 + Gate.TIMEOUT + 1) == null, "timeout");
        gate.foreign(1000); click(gate, "A", 2, 1005);
        check(take(gate, 1010) == null, "entity window may come");
        click(gate, "A", 3, 1100);
        check("A".equals(take(gate, 1105)), "later fine");
    }

    static void await(java.util.function.BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 2000 && !done.getAsBoolean(); i++) Thread.sleep(10);
        check(done.getAsBoolean(), "timed out waiting");
    }

    /** Чтение без ожидания, занятый замок, повтор записи, копии объектов. */
    static void store(Path dir) throws Exception {
        Saver saver = new Saver();
        Function<String, Path> file = w -> dir.resolve("store-" + w + ".json");
        Memory old = new Memory("w");
        old.put(chest("o", 1, 1, GEM));
        check(MemoryFile.save(file.apply("w"), old), "seed");
        Path temp = Files.createFile(dir.resolve("save-old.tmp"));
        temp.toFile().setLastModified(System.currentTimeMillis() - 3_600_000);

        Path lockFile = dir.resolve("store-busy.json.lock");
        try (var channel = java.nio.channels.FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.lock()) {
            // поток записи занят: ждёт чужой замок
            saver.submit(file.apply("busy"), old.snapshot());
            Store store = new Store(saver, file);
            long start = System.nanoTime();
            check(store.get("w", 0) == null, "not loaded yet");
            store.remember("w", chest("o", 2, 2, GEM), 1);
            check(System.nanoTime() - start < 500_000_000L, "game thread does not wait");
            await(() -> store.get("w", 2) != null);
            long waited = (System.nanoTime() - start) / 1_000_000;
            check(waited >= MemoryFile.LOCK_WAIT_MS - 500, "lock wait is limited: " + waited);
            check(store.loaded().chests.size() == 2, "learned while loading is merged");
        }
        // замок отпустили: запись повторяется сама, без нового изменения
        await(() -> Files.exists(file.apply("busy")) && MemoryFile.load(file.apply("busy"), "w").chests.size() == 1);
        await(() -> MemoryFile.load(file.apply("w"), "w").chests.size() == 2);
        check(!Files.exists(temp), "stale temp removed");

        // вышли из мира раньше, чем память прочиталась
        Store quick = new Store(saver, file);
        quick.remember("w", chest("o", 3, 3, GEM), 0);
        quick.close();
        saver.flush();
        check(MemoryFile.load(file.apply("w"), "w").chests.size() == 3, "closed before loaded: kept");

        // забыть мир, пока он читается
        Store forgetting = new Store(saver, file);
        forgetting.forget("w", 100, 0);
        forgetting.remember("w", chest("o", 9, 200, GEM), 1);
        await(() -> forgetting.get("w", 2) != null);
        saver.flush();
        check(forgetting.loaded().chests.size() == 1 && MemoryFile.load(file.apply("w"), "w").chests.size() == 1, "forget while loading");

        // прочитанное не делит объекты с тем, что ещё ждёт записи
        Path held = dir.resolve("store-held.json");
        try (var channel = java.nio.channels.FileChannel.open(dir.resolve("store-held.json.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.lock()) {
            Memory waiting = old.snapshot();
            saver.submit(held, waiting);
            Memory read = saver.load(held, "w").get();
            check(read.chests.size() == 1 && read.chests.get(0) != waiting.chests.get(0), "load copies pending chests");
        }
        saver.flush();

        // длинное название обрезается одинаково в записи и в стопке
        String longName = "x".repeat(99) + "😀" + "y".repeat(20);
        Stored stack = new Stored("minecraft:diamond", longName, 1);
        Memory named = new Memory("w");
        named.put(chest("o", 1, 1, stack));
        Path n = dir.resolve("long.json");
        check(MemoryFile.save(n, named), "save long name");
        check(MemoryFile.load(n, "w").chests.get(0).items.get(0).matches(stack, longName), "long name still matches");
    }

    public static void main(String[] args) throws Exception {
        // поиск
        check(Matcher.rank("ЕЛ", "minecraft:spruce_log", "Ёлка") == 1, "ё/е prefix");
        check(Matcher.rank("ёлка", "x:y", "елка") == 0, "ё in query");
        check(Matcher.rank("spruce log", "minecraft:spruce_log", "Еловое бревно") >= 0, "id words");
        check(Matcher.rank("minecraft:spruce_log", "minecraft:spruce_log", "Бревно") == 0, "full id");
        check(Matcher.rank("бревно ело", "minecraft:spruce_log", "Еловое бревно") == 2, "word order");
        check(Matcher.rank("алмаз", "minecraft:stick", "Палка") == -1, "no match");
        Memory s = new Memory("w");
        s.put(chest("o", 100, 1, new Stored("minecraft:diamond", null, 5)));
        s.put(chest("o", 10, 1, new Stored("minecraft:diamond", null, 2), new Stored("minecraft:diamond_axe", null, 1)));
        s.put(chest("nether", 1, 1, new Stored("minecraft:diamond", null, 30)));
        var r = find(s, "алмаз", 0, RU);
        check(r.size() == 2 && r.get(0).name().equals("Алмаз") && r.get(0).total() == 37, "total");
        check(r.get(0).nearest() == 10.0 && r.get(0).places().get(0).count() == 2, "nearest first");
        check(!r.get(0).places().get(2).here(), "elsewhere last");
        check(find(s, "алмаз", 50, RU).get(0).total() == 32, "radius");

        // 3 и 5: переименованные, зелья, книги
        Stored renamed = new Stored("minecraft:diamond", "Алмаз", null, null, null, 1);
        Stored plain = new Stored("minecraft:diamond", null, 1);
        check(!renamed.identity().equals(plain.identity()) && !renamed.matches(plain, "Алмаз"), "renamed is not plain");
        check(!plain.matches(renamed, "Алмаз"), "plain is not renamed");
        String healing = "item.minecraft.potion.effect.healing";
        Stored potion = new Stored("minecraft:potion", null, healing, "minecraft:healing", null, 1);
        Stored strong = new Stored("minecraft:potion", null, healing, "minecraft:strong_healing", null, 2);
        Stored sharp = new Stored("minecraft:enchanted_book", null, null, null, List.of("minecraft:sharpness=5"), 1);
        Stored mend = new Stored("minecraft:enchanted_book", null, null, null, List.of("minecraft:mending=1"), 1);
        Memory k = new Memory("w");
        k.put(chest("o", 3, 1, potion, strong, sharp, mend, renamed));
        check(k.chests.get(0).items.size() == 5, "kinds kept apart");
        r = find(k, "зелье лечения", 0, RU);
        check(r.size() == 2 && r.stream().anyMatch(x -> x.name().equals("Зелье лечения (усиленное)")), "potion by ru name");
        check(find(k, "healing", 0, EN).size() == 2 && find(k, "potion of healing", 0, EN).size() == 2, "potion by en name");
        r = find(k, "острота", 0, RU);
        check(r.size() == 1 && r.get(0).name().equals("Зачарованная книга (Острота V)"), "book by enchant");
        check(find(k, "mending", 0, RU).size() == 1 && find(k, "починка", 0, RU).get(0).name().endsWith("(Починка)"), "level 1 hidden");
        check(find(k, "sharpness", 0, EN).size() == 1, "same memory, other language");
        Stored target = find(k, "острота", 0, RU).get(0).item();
        check(target.matches(new Stored("minecraft:enchanted_book", null, null, null, List.of("minecraft:sharpness=5"), 9), "x"), "same book");
        check(!target.matches(mend, "x"), "other book not outlined");
        Stored old = new Stored("minecraft:potion", "Зелье лечения", 1);
        check(old.matches(potion, "Зелье лечения") && !old.matches(potion, "Healing"), "legacy record");

        Path dir = Files.createTempDirectory(Path.of("."), "mem");
        Path f = dir.resolve("sub").resolve(MemoryFile.fileName("play.example.org"));
        Files.createDirectories(f.getParent());
        Files.writeString(f, "{\"version\":1,\"chests\":[{\"dimension\":\"o\",\"x\":1,\"y\":2,\"z\":3,\"seen\":5,"
                + "\"items\":[{\"id\":\"minecraft:potion\",\"name\":\"Зелье лечения\",\"count\":2}]}]}");
        Memory back = MemoryFile.load(f, "w");
        check(back.chests.size() == 1 && back.chests.get(0).items.get(0).plain() && back.chests.get(0).updated == 5, "old file loads");
        Files.delete(f);
        check(MemoryFile.save(f, k), "save");
        back = MemoryFile.load(f, "w");
        check(back.chests.get(0).items.size() == 5 && find(back, "острота", 0, RU).size() == 1, "roundtrip");

        // 1: незагруженное не трогаем; после переноса ждём
        Memory u = new Memory("w");
        u.put(chest("o", 1, 1, GEM));
        world.clear();
        check(!settled(u, true) && u.chests.size() == 1 && !u.chests.get(0).missing, "unloaded untouched");
        Settle settle = new Settle();
        Object level = new Object();
        check(!settle.ready(level, 0, 64, 0, 0) && !settle.ready(level, 1, 64, 0, Settle.WAIT - 1), "wait after join");
        check(settle.ready(level, 2, 64, 0, Settle.WAIT), "ready");
        check(!settle.ready(level, 500, 64, 0, Settle.WAIT + 1), "teleport");
        check(!settle.ready(new Object(), 500, 64, 0, Settle.WAIT * 3), "level change");

        // 4: выдержка, половины, отменённая поломка
        Memory m = new Memory("w");
        Chest one = chest("o", 1, 1, GEM);
        m.put(one);
        world.clear(); broke.clear();
        world.put(new Pos(1, 64, 0), "");
        broke.add(new Pos(1, 64, 0));
        check(!m.check("o", world::get, broke, true, 0, 0) && !m.check("o", world::get, broke, true, Memory.GRACE - 1, 1), "grace");
        world.put(new Pos(1, 64, 0), "chest");
        m.check("o", world::get, broke, true, Memory.GRACE, 2);
        check(m.chests.size() == 1 && broke.isEmpty(), "server reverted the break");
        world.put(new Pos(1, 64, 0), "");
        check(!m.check("o", world::get, broke, true, Memory.GRACE + 1, 3), "count restarts");
        world.remove(new Pos(1, 64, 0));
        m.check("o", world::get, broke, true, Memory.GRACE * 2, 4);
        world.put(new Pos(1, 64, 0), "");
        check(!m.check("o", world::get, broke, true, Memory.GRACE * 3, 5), "unloaded restarts count");
        check(settled(m, false) && one.missing && m.chests.contains(one), "server: hidden, kept");
        world.put(new Pos(1, 64, 0), "barrel");
        m.check("o", world::get, broke, false, tick, tick);
        check(one.missing, "other kind does not restore");
        world.put(new Pos(1, 64, 0), "chest");
        check(m.check("o", world::get, broke, false, tick, tick) && !one.missing, "restored");
        world.put(new Pos(1, 64, 0), "");
        check(settled(m, true) && m.chests.isEmpty() && m.graves.size() == 1, "singleplayer deletes");

        for (boolean single : new boolean[] {true, false}) {
            Memory d = new Memory("w");
            Chest two = pair(10, 1, GEM);
            d.put(two);
            world.clear(); broke.clear();
            world.put(new Pos(10, 64, 0), "chest");
            world.put(new Pos(11, 64, 0), "");
            // на сервере половину сломал другой игрок
            settled(d, single);
            check(d.chests.size() == 1 && two.second() == null && two.pos().equals(new Pos(10, 64, 0))
                    && two.stale && !two.missing && two.items.size() == 1, "half remains " + single);
            settled(d, single);
            check(d.chests.size() == 1, "and stays");
        }

        // 8: два окна, чтение, отложенные файлы
        Path g = dir.resolve("two.json");
        Memory a = new Memory("w"), b = new Memory("w");
        a.put(chest("o", 1, 10, GEM));
        b.put(chest("o", 2, 20, GEM));
        check(MemoryFile.save(g, a) && MemoryFile.save(g, b), "two saves");
        check(MemoryFile.load(g, "w").chests.size() == 2, "merged");
        b = MemoryFile.load(g, "w");
        world.clear(); world.put(new Pos(1, 64, 0), ""); world.put(new Pos(2, 64, 0), "chest");
        tick = 100_000;
        settled(b, true);
        MemoryFile.save(g, b);
        MemoryFile.save(g, a);
        check(MemoryFile.load(g, "w").chests.size() == 1, "deletion is not resurrected by the other window");
        a.put(chest("o", 1, 900_000, GEM));
        MemoryFile.save(g, a);
        check(MemoryFile.load(g, "w").chests.size() == 2, "reopened later comes back");
        Memory c = MemoryFile.load(g, "w");
        Memory stale = MemoryFile.load(g, "w");
        stale.chests.forEach(x -> x.updated = 2_000_000);
        c.clear(1_000_000);
        MemoryFile.save(g, c);
        MemoryFile.save(g, a);
        MemoryFile.save(g, stale);
        check(MemoryFile.load(g, "w").chests.isEmpty(), "forget world survives the other window");
        Memory w1 = new Memory("w"), w2 = new Memory("w");
        w1.put(chest("o", 7, 2_000_000, new Stored("minecraft:diamond", null, 64)));
        w2.put(chest("o", 7, 1_500_000, GEM));
        w2.chests.get(0).missing = true;
        w2.chests.get(0).updated = 3_000_000;
        MemoryFile.save(g, w1);
        MemoryFile.save(g, w2);
        check(MemoryFile.load(g, "w").at("o", new Pos(7, 64, 0)).items.get(0).count == 64, "newer contents win");

        Path locked = dir.resolve("busy.json");
        Files.createDirectories(locked.resolve("inside"));
        check(MemoryFile.load(locked, "w") == null && !MemoryFile.save(locked, a) && Files.isDirectory(locked.resolve("inside")),
                "read error: nothing overwritten");
        Path bad = dir.resolve("bad.json");
        for (String text : new String[] {"{oops", "", "null"}) {
            Files.writeString(bad, text);
            check(MemoryFile.load(bad, "w").chests.isEmpty() && !Files.exists(bad), "aside " + text);
        }
        check(Files.readString(dir.resolve("bad.json.broken")).equals("{oops") && Files.exists(dir.resolve("bad.json.broken3")), "older .broken kept");
        try (var files = Files.list(dir)) {
            check(files.noneMatch(p -> p.toString().endsWith(".tmp")), "no temp left");
        }

        // половина пропала у другого игрока: запись находится и помечена
        Memory half = new Memory("w");
        half.put(pair(30, 1, GEM));
        world.clear(); broke.clear();
        world.put(new Pos(30, 64, 0), "");
        world.put(new Pos(31, 64, 0), "chest");
        settled(half, false);
        var found = find(half, "алмаз", 0, RU);
        check(found.size() == 1 && found.get(0).places().get(0).chest().stale
                && half.chests.get(0).pos().equals(new Pos(31, 64, 0)), "surviving half stays findable");

        // 7: ключ мира
        check(Places.address("Play.Example.ORG:25565").equals("play.example.org"), "address case, port");
        check(Places.address("play.example.org.").equals("play.example.org"), "trailing dot");
        check(Places.address("play.example.org.:25565").equals("play.example.org"), "dot and port");
        check(Places.address("host:25566").equals("host:25566"), "other port kept");
        check(Places.address("[::1]:25565").equals("[::1]") && Places.address("::1").equals("::1"), "ipv6");
        check(Places.server("192.168.1.5:50123", true, "Vasya - World").equals(Places.server("192.168.1.9:61000", true, "Vasya - World")),
                "LAN: port and address change, the key does not");
        check(!Places.server("192.168.1.5:50123", true, "Vasya - Other").equals(Places.server("192.168.1.5:50123", true, "Vasya - World")), "LAN worlds differ");
        check(Places.server("Play.Example.org:25565", false, "My server").equals("play.example.org"), "not LAN: address");
        Path saves = Files.createDirectory(dir.resolve("saves")).toAbsolutePath();
        Path save = Files.createDirectory(saves.resolve("New World"));
        String first = Places.singleplayer(save);
        check(first != null && first.equals(Places.singleplayer(save)), "stable marker");
        Path moved = Files.move(save, saves.resolve("Renamed"));
        check(first.equals(Places.singleplayer(moved)), "renamed folder keeps memory");
        Path copy = Files.createDirectory(saves.resolve("Renamed copy"));
        Files.copy(moved.resolve("hvoya_finder.id"), copy.resolve("hvoya_finder.id"));
        String copied = Places.singleplayer(copy);
        check(!copied.equals(first) && copied.equals(Places.singleplayer(copy)) && first.equals(Places.singleplayer(moved)),
                "copy gets its own key");
        Files.delete(moved.resolve("hvoya_finder.id"));
        Files.delete(moved);
        Files.createDirectory(moved);
        check(!first.equals(Places.singleplayer(moved)), "recreated world differs");
        check(Places.singleplayer(saves.resolve("nowhere/x")) == null, "cannot write marker: no key yet");
        Path unreadable = Files.createDirectory(saves.resolve("Unreadable"));
        Files.createDirectory(unreadable.resolve("hvoya_finder.id"));
        check(Places.singleplayer(unreadable) == null, "cannot read marker: no other file");
        Files.delete(unreadable.resolve("hvoya_finder.id"));
        check(Places.singleplayer(unreadable) != null, "and read later");

        // чтение в потоке записи: после очереди и вместе с тем, что записать не вышло
        Saver reader = new Saver();
        Path queued = dir.resolve("queued.json");
        reader.submit(queued, a.snapshot());
        check(reader.load(queued, "w").get().chests.size() == a.chests.size(), "load sees queued save");
        Path blocked = dir.resolve("blocked.json");
        Files.createDirectory(dir.resolve("blocked.json.lock"));
        Memory unsaved = new Memory("w");
        unsaved.put(chest("o", 1, 5, GEM));
        reader.submit(blocked, unsaved.snapshot());
        check(reader.load(blocked, "w").get().chests.size() == 1 && !Files.exists(blocked), "failed save is not lost");
        Files.delete(dir.resolve("blocked.json.lock"));
        reader.flush();
        check(MemoryFile.load(blocked, "w").chests.size() == 1, "and written later");

        store(dir.toAbsolutePath());

        // потолок
        Memory cap = new Memory("w");
        for (int i = 0; i < Memory.MAX_CHESTS; i++) cap.chests.add(chest("o", i, i + 10));
        cap.chests.get(Memory.MAX_CHESTS - 1).missing = true;
        cap.put(chest("o", -1, 1_000_000));
        check(cap.at("o", new Pos(Memory.MAX_CHESTS - 1, 64, 0)) == null && cap.at("o", new Pos(0, 64, 0)) != null, "cap drops missing first");

        gates();

        check(Compass.arrow(0, 0, 5).equals("↑") && Compass.arrow(0, -5, 0).equals("→") && Compass.arrow(0, 5, 0).equals("←")
                && Compass.arrow(0, 0, -5).equals("↓") && Compass.arrow(90, -5, 0).equals("↑") && Compass.arrow(-720, 0, 5).equals("↑"), "compass");

        // строка подсветки: 854x480 при масштабе 2 — это 427x240
        java.util.function.ToIntFunction<String> six = t -> t.length() * 6;
        check(StatusLine.maxWidth(427) == 171 && StatusLine.maxWidth(960) == 704, "line width");
        check(StatusLine.fit("Алмаз", 100, six).equals("Алмаз"), "short name kept");
        String cut = StatusLine.fit("Зачарованная книга (Острота V)", 85, six);
        check(cut.endsWith("…") && six.applyAsInt(cut) <= 85 && cut.length() > 8, "long name cut");
        check(StatusLine.y(0, 240) == 4 && StatusLine.y(1, 240) == 21 && StatusLine.y(2, 240) == 40, "under boss bars");
        check(StatusLine.y(9, 240) == 78, "game stops drawing bars at a third of the screen");

        // 9: поток записи и скорость на 4000 сундуках
        Memory big = new Memory("w");
        Random random = new Random(1);
        for (int i = 0; i < Memory.MAX_CHESTS; i++) {
            List<Stored> items = new ArrayList<>();
            for (int j = 0; j < 54; j++) items.add(new Stored("minecraft:item_" + random.nextInt(1400), null, 1 + j));
            big.chests.add(new Chest("o", "chest", new Pos(i, 64, 0), null, items, i));
        }
        Saver saver = new Saver();
        Path h = dir.resolve("big.json");
        long worstSubmit = 0;
        for (int i = 0; i < 20; i++) {
            long t = System.nanoTime();
            saver.submit(h, big.snapshot());
            if (i >= 5) worstSubmit = Math.max(worstSubmit, System.nanoTime() - t);
        }
        Memory snap = big.snapshot();
        big.chests.get(0).missing = true;
        check(!snap.chests.get(0).missing, "snapshot is independent");
        saver.flush();
        check(MemoryFile.load(h, "w").chests.size() == Memory.MAX_CHESTS, "flushed");
        long load = System.nanoTime();
        saver.load(h, "w").get();
        load = System.nanoTime() - load;
        long build = 0, query = 0, frame = 0;
        Search index = null;
        for (int i = 0; i < 5; i++) {
            long t = System.nanoTime();
            index = new Search(big, "o", 0, 64, 0, 0, id -> "Предмет " + id, key -> null);
            check(index.find("").isEmpty(), "not ready");
            frame = 0;
            for (boolean done = false; !done; ) {
                long slice = System.nanoTime();
                done = index.step(4_000_000);
                frame = Math.max(frame, System.nanoTime() - slice);
            }
            build = System.nanoTime() - t;
        }
        String[] queries = {"", "п", "пр", "предмет", "item_13", "zzz", "предмет minecraft:item_7"};
        for (int i = 0; i < 20; i++) {
            for (String q : queries) {
                long t = System.nanoTime();
                index.find(q);
                if (i >= 10) query = Math.max(query, System.nanoTime() - t);
            }
        }
        System.out.printf("4000 chests: snapshot+submit %.1f ms, background load %.0f ms, index %.1f ms over frames, longest slice %.1f ms, worst query %.1f ms%n",
                worstSubmit / 1e6, load / 1e6, build / 1e6, frame / 1e6, query / 1e6);
        check(query < 20_000_000, "query fast");
        System.out.println("OK, checks: " + n);
    }
}
