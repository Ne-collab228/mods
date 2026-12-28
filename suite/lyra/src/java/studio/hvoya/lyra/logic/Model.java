package studio.hvoya.lyra.logic;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** Состояние плеера, каким его видит игра. Только для одного потока — игрового. */
public final class Model {
    /** Столько ждём ответа на команду. */
    public static final long TIMEOUT_MS = 20_000;
    /** Громкость шлём не чаще. */
    private static final long VOLUME_STEP_MS = 100;
    /** Столько после своей команды не верим старой громкости из событий. */
    private static final long VOLUME_HOLD_MS = 600;

    /** Lyra занята (не больше 8 долгих запросов сразу): повторяем ту же строку чуть позже. */
    private static final long BUSY_WAIT_MS = 500;
    private static final int BUSY_TRIES = 6;

    private static final class Pending {
        final Consumer<Result> callback;
        final String line;
        long deadline;
        long retryAt;
        int tries;

        Pending(Consumer<Result> callback, String line, long deadline) {
            this.callback = callback;
            this.line = line;
            this.deadline = deadline;
        }
    }

    private final Client client;
    private final LongSupplier clock;
    private final Map<Integer, Pending> pending = new HashMap<>();
    private int nextId;

    private boolean connected;
    private String app = "";
    private Set<String> features = Set.of();
    private State state;
    private long stateAt;
    private QueueData queue = QueueData.EMPTY;
    /** Меняется при каждом подключении: номера списков Lyra после него недействительны. */
    private int session;

    /** Громкость до выключения звука: пока звук выключен, Lyra присылает 0. */
    private double audible;
    private double volume = -1;
    private long volumeUntil;
    private long volumeSentAt;
    private boolean volumeUnsent;

    public Model(Client client, LongSupplier clockMs) {
        this.client = client;
        this.clock = clockMs;
    }

    public boolean connected() {
        return connected;
    }

    /** Подключены, но первого state ещё не было. */
    public boolean loading() {
        return connected && state == null;
    }

    public String app() {
        return app;
    }

    public boolean has(String feature) {
        return features.contains(feature);
    }

    public int session() {
        return session;
    }

    public State state() {
        return state == null ? State.EMPTY : state;
    }

    public Track track() {
        return state().track();
    }

    public QueueData queue() {
        return queue;
    }

    public long duration() {
        State s = state();
        if (s.durationMs() > 0) return s.durationMs();
        return s.track() == null ? 0 : s.track().durationMs();
    }

    /** Время между событиями мод ведёт сам. */
    public long position() {
        State s = state();
        long position = s.positionMs();
        if (s.playing() && !s.buffering()) position += clock.getAsLong() - stateAt;
        long duration = duration();
        return Math.max(0, duration > 0 ? Math.min(position, duration) : position);
    }

    /** Положение ползунка: при выключенном звуке — прежняя громкость. */
    public double volume() {
        if (volume >= 0 && clock.getAsLong() < volumeUntil) return volume;
        return state().muted() ? audible : state().volume();
    }

    /** Есть ли что играть: при пустой очереди Lyra не принимает toggle, next и seek. */
    public boolean playable() {
        return track() != null || !queue.items().isEmpty();
    }

    /** Номер процесса Lyra из remote.port; 0 — неизвестен. */
    public long lyraPid() {
        return client.pid();
    }

    /** Разбирает пришедшее и просроченное. Зовётся каждый тик и перед кадром. */
    public void pump() {
        // Не больше стольких за раз: болтливый сервер не должен останавливать кадр.
        for (int i = 0; i < 64; i++) {
            Client.Incoming incoming = client.poll();
            if (incoming == null) break;
            if (incoming instanceof Client.Connected hello) {
                reset();
                connected = true;
                app = hello.app();
                features = hello.features();
                session++;
            } else if (incoming instanceof Client.Lost) {
                reset();
            } else if (incoming instanceof Client.Message message) {
                message(message.json());
            }
        }
        long now = clock.getAsLong();
        List<Integer> late = new ArrayList<>();
        pending.forEach((id, p) -> {
            if (now >= p.deadline) {
                late.add(id);
            } else if (p.retryAt != 0 && now >= p.retryAt && client.send(p.line)) {
                p.retryAt = 0;
            }
        });
        for (int id : late) {
            Pending p = pending.remove(id);
            if (p != null) p.callback.accept(Result.failed("timeout"));
        }
        if (volumeUnsent && now - volumeSentAt >= VOLUME_STEP_MS) sendVolume(null);
    }

    private void reset() {
        connected = false;
        state = null;
        queue = QueueData.EMPTY;
        features = Set.of();
        volume = -1;
        volumeUnsent = false;
        List<Pending> lost = new ArrayList<>(pending.values());
        pending.clear();
        for (Pending p : lost) p.callback.accept(Result.failed("offline"));
    }

    private void message(JsonObject json) {
        String event = Protocol.raw(json, "event");
        if (event.equals("state")) {
            state = Protocol.state(json);
            if (!state.muted()) audible = state.volume();
            stateAt = clock.getAsLong();
        } else if (event.equals("queue")) {
            queue = Protocol.queue(json);
        } else if (event.isEmpty() && json.has("id")) {
            int id = (int) Protocol.number(json, "id", -1);
            Pending p = pending.get(id);
            if (p == null) return;
            if (!Protocol.flag(json, "ok") && Protocol.raw(json, "error").equals("busy") && p.tries < BUSY_TRIES) {
                p.tries++;
                p.retryAt = clock.getAsLong() + BUSY_WAIT_MS;
                return;
            }
            pending.remove(id);
            p.callback.accept(new Result(Protocol.flag(json, "ok"), Protocol.raw(json, "error"),
                    Protocol.text(json, "message"), json));
        }
    }

    /** params может быть null. Ответ или отказ приходит в callback из pump (или сразу, если связи нет). */
    public void request(String command, JsonObject params, Consumer<Result> callback) {
        JsonObject json = params == null ? new JsonObject() : params.deepCopy();
        int id = ++nextId;
        json.addProperty("id", id);
        json.addProperty("do", command);
        String line = json.toString();
        if (!connected || !client.send(line)) {
            callback.accept(Result.failed("offline"));
            return;
        }
        pending.put(id, new Pending(callback, line, clock.getAsLong() + TIMEOUT_MS));
    }

    public static JsonObject params(Object... pairs) {
        JsonObject json = new JsonObject();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String key = (String) pairs[i];
            Object value = pairs[i + 1];
            if (value instanceof Number n) json.addProperty(key, n);
            else if (value instanceof Boolean b) json.addProperty(key, b);
            else if (value != null) json.addProperty(key, value.toString());
        }
        return json;
    }

    // Команды с упреждающим изменением: интерфейс отвечает сразу, событие Lyra потом поправит.

    private void predict(Track track, boolean playing, long position, double volume, boolean muted, String repeat,
                         boolean shuffle) {
        if (state == null || state.track() == null) return;
        state = state.with(track, playing, position, volume, muted, repeat, shuffle);
        stateAt = clock.getAsLong();
    }

    public void toggle(Consumer<Result> callback) {
        State s = state();
        predict(s.track(), !s.playing(), position(), s.volume(), s.muted(), s.repeat(), s.shuffle());
        request("toggle", null, callback);
    }

    public void seek(long ms, Consumer<Result> callback) {
        State s = state();
        long target = Math.max(0, duration() > 0 ? Math.min(ms, duration()) : ms);
        predict(s.track(), s.playing(), target, s.volume(), s.muted(), s.repeat(), s.shuffle());
        request("seek", params("positionMs", target), callback);
    }

    public void shuffle(Consumer<Result> callback) {
        State s = state();
        predict(s.track(), s.playing(), position(), s.volume(), s.muted(), s.repeat(), !s.shuffle());
        request("shuffle", params("value", !s.shuffle()), callback);
    }

    public void repeat(Consumer<Result> callback) {
        State s = state();
        String next = s.repeat().equals("OFF") ? "ALL" : s.repeat().equals("ALL") ? "ONE" : "OFF";
        predict(s.track(), s.playing(), position(), s.volume(), s.muted(), next, s.shuffle());
        request("repeat", params("value", next), callback);
    }

    public void mute(Consumer<Result> callback) {
        State s = state();
        predict(s.track(), s.playing(), position(), s.muted() ? audible : 0, !s.muted(), s.repeat(), s.shuffle());
        request("mute", params("value", !s.muted()), callback);
    }

    /** value LIKE или DISLIKE; повторное нажатие снимает оценку. */
    public void rate(String value, Consumer<Result> callback) {
        State s = state();
        if (s.track() == null) return;
        String next = s.track().like().equals(value) ? "NONE" : value;
        predict(s.track().withLike(next), s.playing(), position(), s.volume(), s.muted(), s.repeat(), s.shuffle());
        request("like", params("value", next, "track", s.track().id()), callback);
    }

    /** Не чаще раза в 100 мс; последнее значение уйдёт из pump. */
    public void volume(double value, Consumer<Result> callback) {
        State s = state();
        volume = Math.max(0, Math.min(1, value));
        volumeUntil = clock.getAsLong() + VOLUME_HOLD_MS;
        if (s.muted()) {
            predict(s.track(), s.playing(), position(), volume, false, s.repeat(), s.shuffle());
            request("mute", params("value", false), callback);
        }
        volumeUnsent = true;
        if (clock.getAsLong() - volumeSentAt >= VOLUME_STEP_MS) sendVolume(callback);
    }

    private void sendVolume(Consumer<Result> callback) {
        volumeUnsent = false;
        volumeSentAt = clock.getAsLong();
        request("volume", params("value", Math.round(volume * 1000) / 1000.0),
                callback == null ? r -> {
                } : callback);
    }
}
