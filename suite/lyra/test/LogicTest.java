import com.google.gson.JsonObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import studio.hvoya.lyra.logic.*;

public class LogicTest {
    static int n;
    static String script;
    static Path tmp;

    static void check(boolean ok, String what) {
        n++;
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        script = args[0];
        tmp = Path.of(args[1]);
        protocol();
        hostile();
        added();
        pure();
        normal();
        guest();
        slow();
        broken();
        silent();
        vanish();
        huge();
        restart();
        System.out.println("OK " + n);
    }

    static void protocol() {
        check(Protocol.parse("nonsense") == null && Protocol.parse("[1]") == null, "not object");
        check(Protocol.parse("[".repeat(100000)) == null, "deep nesting");
        State s = Protocol.state(Protocol.parse("{\"track\":null,\"volume\":7,\"repeat\":\"X\",\"positionMs\":-5}"));
        check(s.track() == null && s.volume() == 1 && s.repeat().equals("OFF") && s.positionMs() == 0, "defaults");
        s = Protocol.state(Protocol.parse("{\"track\":{\"id\":\"a\",\"title\":\"x§cy\\nz\",\"like\":\"DISLIKE\"},"
                + "\"colors\":{\"background\":\"#112233\",\"accent\":\"red\"},\"error\":\"нет сети\"}"));
        check(s.track().title().equals("xcy z") && s.track().disliked(), "cleaned title");
        check(s.background() == 0xFF112233 && s.accent() == 0 && "нет сети".equals(s.error()), "colors");
        QueueData q = Protocol.queue(Protocol.parse("{\"index\":5,\"offset\":3,\"items\":[{\"id\":\"a\"},7,{}]}"));
        check(q.index() == 5 && q.offset() == 3 && q.items().size() == 3, "queue keeps places");
        check(Protocol.items(Protocol.parse("{\"items\":[null,{\"kind\":\"TRACK\",\"track\":{\"id\":\"b\"}}]}"))
                .get(1).track().id().equals("b"), "items keep places");
        Lyrics l = Protocol.lyrics(Protocol.parse("{\"synced\":[{\"ms\":2000,\"text\":\"b\"},{\"ms\":1000,\"text\":\"a\"}]}"));
        check(l.synced() && l.current(0) == -1 && l.current(1000) == 0 && l.current(1999) == 0 && l.current(9999) == 1,
                "synced");
        l = Protocol.lyrics(Protocol.parse("{\"text\":\"a\\nb\"}"));
        check(!l.synced() && l.lines().size() == 2 && l.current(5) == -1, "plain");
        check(Protocol.lyrics(new JsonObject()).lines().isEmpty(), "no lyrics");
        check(Protocol.parse(Protocol.hello("abc", "c\"d")).get("client").getAsString().equals("c\"d"), "hello");
    }

    static void hostile() {
        State s = Protocol.state(Protocol.parse("{\"positionMs\":1e99999999999,\"durationMs\":1e2147483648,"
                + "\"track\":{\"durationMs\":" + "9".repeat(400) + "}}"));
        check(s.positionMs() > 0 && s.durationMs() > 0 && s.track().durationMs() > 0
                && s.positionMs() + System.currentTimeMillis() > 0, "huge numbers");
        check(Protocol.number(Protocol.parse("{\"id\":1e2147483648}"), "id", -1) == Long.MAX_VALUE, "huge id");
        QueueData q = Protocol.queue(Protocol.parse("{\"offset\":2147483647,\"index\":1e18,\"total\":1e30,\"items\":[{}]}"));
        check(q.offset() >= 0 && q.index() >= -1 && q.offset() + q.items().size() > 0 && q.total() >= q.offset() + 1,
                "huge queue numbers");
        byte[] png = {(byte) 137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 'I', 'H', 'D', 'R', 0, 0, 1, 0, 0, 0, 1, 0, 8};
        check(Protocol.pngFits(png, 1024), "png fits");
        check(!Protocol.pngFits(png, 255), "png too big");
        png[12] = 'C';
        check(!Protocol.pngFits(png, 1024), "png without IHDR first");
        check(!Protocol.pngFits(new byte[10], 1024), "png too short");
    }

    static void added() {
        State s = Protocol.state(Protocol.parse("{\"source\":{\"kind\":\"WAVE\"}}"));
        check(!s.canShuffle() && s.wave() == null, "old Lyra, wave");
        check(Protocol.state(Protocol.parse("{\"source\":{\"kind\":\"ALBUM\"}}")).canShuffle(), "old Lyra, album");
        s = Protocol.state(Protocol.parse("{\"source\":{\"kind\":\"ALBUM\"},\"canShuffle\":false,"
                + "\"wave\":{\"activity\":null,\"mood\":\"CALM\",\"character\":\"DEFAULT\",\"language\":null}}"));
        check(!s.canShuffle(), "canShuffle wins");
        check(s.wave().equals(new Wave("", "CALM", "", "")), "wave " + s.wave());
        check(Protocol.state(Protocol.parse("{\"canShuffle\":\"yes\",\"wave\":5}")).wave() == null, "wrong types");
        check(Protocol.queue(Protocol.parse("{\"items\":[{}]}")).total() == 0, "no total");
        check(Protocol.queue(Protocol.parse("{\"total\":742,\"offset\":100,\"items\":[{}]}")).total() == 742, "total");
        check(Protocol.subtitle("Playlist", "Плейлист · 32 трека").equals("Плейлист · 32 трека"), "other language");
        check(Protocol.subtitle("Альбом", "Сингл · Night Owls · 2024").equals("Сингл · Night Owls · 2024"), "single");
        check(Protocol.subtitle("Альбом", "Night Owls").equals("Альбом · Night Owls"), "kind added");
        check(Protocol.subtitle("Исполнитель", "").equals("Исполнитель"), "kind alone");
    }

    static void pure() {
        check(Times.clock(0).equals("0:00") && Times.clock(65999).equals("1:05"), "clock");
        check(Times.clock(3_725_000).equals("1:02:05"), "hours");
        check(Times.marquee(0, 999) == 0 && Times.marquee(50, 0) == 0, "marquee still");
        for (long t = 0; t < 30000; t += 100) {
            double v = Times.marquee(50, t);
            check(v >= 0 && v <= 50, "marquee range");
        }
        Place.Spot corner = Place.Spot.corner(Place.Anchor.TOP_RIGHT);
        Place.Rect r = Place.resolve(corner, 118, 40, 427, 240, 0);
        check(r.x() == 305 && r.y() == 4, "top right");
        check(Place.resolve(corner, 118, 40, 427, 240, 1).y() == 28, "one row of effects");
        check(Place.resolve(corner, 118, 40, 427, 240, 2).y() == 54, "two rows");
        check(Place.spotOf(r, 427, 240).equals(corner), "back to corner");
        Place.Spot free = Place.spotOf(new Place.Rect(100, 90, 118, 40), 427, 240);
        check(free.anchor() == Place.Anchor.FREE, "free");
        Place.Rect back = Place.resolve(free, 118, 40, 427, 240, 2);
        check(back.x() == 100 && back.y() == 90, "free round trip");
        check(Place.snap(new Place.Rect(7, 101, 100, 40), 427, 240).x() == 4, "snap edge");
        check(Place.resolve(free, 500, 400, 320, 200, 0).x() == 0, "too big");

        check(DataDir.find("/x", "Linux", k -> null, "/h").equals(Path.of("/x")), "override");
        check(DataDir.find(null, "Linux", k -> null, "/h").equals(Path.of("/h/.local/share/Lyra")), "linux");
        check(DataDir.find(null, "Linux", k -> "/d", "/h").equals(Path.of("/d/Lyra")), "xdg");
        check(DataDir.find(null, "Windows 11", k -> "C", "/h").equals(Path.of("C", "Lyra")), "windows");

        TextLine line = new TextLine(10);
        line.insert("ab\ncd\uD83C\uDFB5");
        check(line.text().equals("abcd\uD83C\uDFB5") && line.cursor() == 6, "insert");
        line.backspace(false);
        check(line.text().equals("abcd"), "surrogate backspace");
        line.home();
        line.move(1);
        line.insert("X");
        line.delete();
        check(line.text().equals("aXcd"), "edit inside");
        line.end();
        line.insert(" ef123456789");
        check(line.text().length() == 10, "limit");
        line.backspace(true);
        check(line.text().equals("aXcd "), "word");

        for (Icon icon : Icon.values()) {
            int[] px = Raster.icon(icon, 24, 0xFFFFFFFF);
            int on = 0;
            for (int c : px) on += (c >>> 24) > 127 ? 1 : 0;
            check(on > 20 && on < 420, "icon " + icon + " " + on);
        }
        int[] img = new int[64];
        java.util.Arrays.fill(img, 0xFF102030);
        int[] small = Raster.resample(img, 8, 8, 3, 3);
        check(small.length == 9 && small[4] == 0xFF102030, "resample");
        Raster.round(img, 8, 8, 4);
        check(img[0] >>> 24 < 64 && img[3 * 8 + 3] == 0xFF102030, "round");
        check(Raster.pill(10, 4, 2, 0xFF000000, 0xFF808080, 0xFFFFFFFF).length == 40, "pill");
    }

    // Соединение с поддельной Lyra

    static final class Server implements AutoCloseable {
        final Process process;
        final Path dir, log;

        Server(String name, String... extra) throws Exception {
            dir = tmp.resolve(name);
            log = tmp.resolve(name + ".log");
            List<String> cmd = new ArrayList<>(List.of("python3", script, "--dir", dir.toString(), "--log",
                    log.toString(), "--life", "60"));
            cmd.addAll(List.of(extra));
            process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String line = new BufferedReader(new InputStreamReader(process.getInputStream())).readLine();
            if (!"ready".equals(line)) throw new AssertionError("server: " + line);
        }

        String log() throws Exception {
            return Files.exists(log) ? Files.readString(log) : "";
        }

        @Override
        public void close() throws Exception {
            process.destroyForcibly();
            process.waitFor();
        }
    }

    static boolean waitFor(Model model, BooleanSupplier what, long ms) throws Exception {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            model.pump();
            if (what.getAsBoolean()) return true;
            Thread.sleep(10);
        }
        return false;
    }

    static long now() {
        return System.nanoTime() / 1_000_000;
    }

    static Result call(Model model, String command, JsonObject params) throws Exception {
        Result[] result = new Result[1];
        model.request(command, params, r -> result[0] = r);
        check(waitFor(model, () -> result[0] != null, 8000), "answer to " + command);
        return result[0];
    }

    static void normal() throws Exception {
        try (Server server = new Server("normal")) {
            Client client = new Client(server.dir, "Hvoya Lyra test", 200, 2000);
            Model model = new Model(client, LogicTest::now);
            check(!model.connected() && model.track() == null && model.position() == 0, "empty");
            check(!call(model, "next", null).ok(), "offline");
            client.start();
            check(waitFor(model, () -> model.track() != null && !model.queue().items().isEmpty(), 4000), "connect");
            check(model.has("lyrics") && model.app().equals("0.1.8"), "hello");
            long a = model.position();
            Thread.sleep(300);
            check(model.position() - a >= 250, "position runs");
            model.toggle(r -> {
            });
            check(!model.state().playing(), "predicted pause");
            a = model.position();
            Thread.sleep(150);
            check(model.position() == a, "paused position stands");
            model.seek(60000, r -> {
            });
            check(model.position() == 60000, "seek");
            check(call(model, "next", null).ok() && waitFor(model, () -> model.track().id().equals("t1"), 2000), "next");
            model.rate("LIKE", r -> {
            });
            check(model.track().liked(), "like");
            for (int i = 0; i <= 50; i++) model.volume(i / 100.0, r -> {
            });
            check(Math.abs(model.volume() - 0.5) < 1e-9, "volume held");
            Thread.sleep(150);
            model.pump();
            check(waitFor(model, () -> Math.abs(model.state().volume() - 0.5) < 1e-9, 2000), "last volume arrives");
            check(server.log().split("\"do\":\"volume\"").length <= 4, "volume throttled");
            Result found = call(model, "search", Model.params("query", "a", "filter", "ALL"));
            check(found.ok() && Protocol.items(found.body()).size() == 12, "search");
            check(Protocol.lyrics(call(model, "lyrics", Model.params("track", "t0")).body()).synced(), "lyrics");
            Result none = call(model, "lyrics", Model.params("track", "t2"));
            check(!none.ok() && none.error().equals("not_found") && !none.message().isEmpty(), "no lyrics");
            Result busy = call(model, "search", Model.params("query", "занято"));
            check(busy.ok(), "busy is retried");
            check(model.lyraPid() > 0, "pid");
            model.mute(r -> {
            });
            check(model.state().muted() && Math.abs(model.volume() - 0.5) < 1e-9, "muted keeps slider");
            Thread.sleep(200);
            model.pump();
            check(model.state().volume() == 0 && Math.abs(model.volume() - 0.5) < 1e-9, "muted state from Lyra");
            model.mute(r -> {
            });
            check(call(model, "shuffle", Model.params("value", true)).error().equals("failed"), "shuffle in wave");
            check(call(model, "cover", Model.params("key", "c-1", "size", 64)).body().has("png"), "cover");
            check(call(model, "queue.move", Model.params("from", 2, "to", 4, "track", "t2")).ok(), "move");
            check(waitFor(model, () -> model.queue().items().get(4).id().equals("t2"), 2000), "moved");
            check(!call(model, "queue.remove", Model.params("index", 0, "track", "zzz")).ok(), "stale");
            check(!client.send("x".repeat(70000)), "too long");
            client.stop();
        }
    }

    static void guest() throws Exception {
        try (Server server = new Server("guest", "--guest", "--idle")) {
            Client client = new Client(server.dir, "t", 200, 2000);
            Model model = new Model(client, LogicTest::now);
            client.start();
            check(waitFor(model, () -> model.connected() && !model.loading(), 4000), "guest connect");
            check(model.track() == null && !model.state().canLike(), "idle guest");
            check(call(model, "library", null).error().equals("login"), "login");
            client.stop();
        }
    }

    static void slow() throws Exception {
        try (Server server = new Server("slow", "--mode", "slow")) {
            Client client = new Client(server.dir, "t", 200, 4000);
            Model model = new Model(client, LogicTest::now);
            long start = now();
            client.start();
            for (int i = 0; i < 50; i++) model.pump();
            check(now() - start < 500, "game thread never waits");
            check(waitFor(model, () -> model.track() != null, 6000), "slow hello");
            start = now();
            model.toggle(r -> {
            });
            check(now() - start < 200, "command does not block");
            check(call(model, "next", null).ok(), "slow answer");
            client.stop();
        }
        // Ответ, который не пришёл вовсе, кончается по сроку.
        try (Server server = new Server("late", "--mode", "slow")) {
            long[] time = {0};
            Client client = new Client(server.dir, "t", 200, 4000);
            Model model = new Model(client, () -> time[0]);
            client.start();
            check(waitFor(model, () -> model.connected(), 6000), "late connect");
            Result[] result = new Result[1];
            model.request("next", null, r -> result[0] = r);
            time[0] = Model.TIMEOUT_MS + 1;
            model.pump();
            check(result[0] != null && result[0].error().equals("timeout"), "timeout");
            client.stop();
        }
    }

    static void broken() throws Exception {
        try (Server server = new Server("broken", "--mode", "broken")) {
            Client client = new Client(server.dir, "t", 200, 2000);
            Model model = new Model(client, LogicTest::now);
            client.start();
            check(waitFor(model, () -> model.track() != null && model.queue().items().size() == 8, 4000),
                    "survives garbage");
            check(call(model, "next", null).ok(), "still works");
            client.stop();
        }
    }

    static void silent() throws Exception {
        try (Server server = new Server("silent", "--mode", "silent")) {
            Client client = new Client(server.dir, "t", 100, 500);
            Model model = new Model(client, LogicTest::now);
            client.start();
            check(!waitFor(model, model::connected, 1500), "no hello, no connection");
            long start = now();
            client.stop();
            check(now() - start < 3000, "stop while waiting");
        }
        // Нет файла, мусор в файле, порт, где никого нет.
        for (String content : new String[] {null, "junk", "1\n00000000000000000000000000000000\n1\n", "99999999\nx\n"}) {
            Path dir = Files.createTempDirectory(tmp, "port");
            if (content != null) Files.writeString(dir.resolve("remote.port"), content);
            Client client = new Client(dir, "t", 50, 500);
            Model model = new Model(client, LogicTest::now);
            client.start();
            check(!waitFor(model, model::connected, 400), "nothing to connect to");
            long start = now();
            client.stop();
            check(now() - start < 3000, "clean stop");
        }
    }

    static void vanish() throws Exception {
        try (Server server = new Server("vanish", "--mode", "vanish")) {
            Client client = new Client(server.dir, "t", 100, 2000);
            Model model = new Model(client, LogicTest::now);
            client.start();
            check(waitFor(model, () -> model.track() != null, 4000), "connect");
            Result[] result = new Result[1];
            model.request("next", null, r -> result[0] = r);
            check(waitFor(model, () -> !model.connected() && result[0] != null, 4000), "noticed");
            check(result[0].error().equals("offline") && model.track() == null, "cleared");
            client.stop();
        }
    }

    static void huge() throws Exception {
        try (Server server = new Server("huge", "--mode", "huge")) {
            Client client = new Client(server.dir, "t", 100, 2000);
            Model model = new Model(client, LogicTest::now);
            client.start();
            check(waitFor(model, model::connected, 4000), "connect");
            int session = model.session();
            check(!call(model, "search", Model.params("query", "a")).ok(), "oversized line drops connection");
            check(waitFor(model, () -> model.connected() && model.session() > session, 4000), "reconnects");
            client.stop();
        }
    }

    static void restart() throws Exception {
        Path dir = tmp.resolve("again");
        Client client = new Client(dir, "t", 100, 2000);
        Model model = new Model(client, LogicTest::now);
        client.start();
        try (Server server = new Server("again")) {
            check(waitFor(model, () -> model.track() != null, 4000), "lyra started later");
        }
        check(waitFor(model, () -> !model.connected(), 4000), "lyra closed");
        try (Server server = new Server("again")) {
            check(waitFor(model, () -> model.track() != null, 4000), "new port and token");
        }
        client.stop();
    }
}
