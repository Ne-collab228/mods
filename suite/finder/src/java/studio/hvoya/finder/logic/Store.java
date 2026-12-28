package studio.hvoya.finder.logic;

import java.nio.file.Path;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Function;

/**
 * Память того мира, где сейчас игрок. Поток игры ничего не ждёт: пока файл читается, узнанное копится
 * отдельно и добавляется, когда чтение закончится.
 */
public class Store {
    /** Через сколько тиков снова читать файл, который не прочитался. */
    public static final int RETRY = 100;

    private final Saver saver;
    private final Function<String, Path> file;
    private String world;
    private Memory memory;
    private Future<Memory> loading;
    /** Открытое и забытое, пока память не прочитана. */
    private Memory learned;
    private long retryAt;

    public Store(Saver saver, Function<String, Path> file) {
        this.saver = saver;
        this.file = file;
    }

    /** Память мира или null, если она ещё не прочитана. Заодно запускает чтение. */
    public Memory get(String current, long tick) {
        if (!current.equals(world)) {
            close();
            world = current;
        }
        if (memory != null) return memory;
        if (loading == null) {
            if (tick < retryAt) return null;
            loading = saver.load(file.apply(world), world);
        }
        if (!loading.isDone()) return null;
        try {
            memory = loading.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            System.err.println("[Hvoya Finder] не удалось прочитать память: " + e);
        }
        loading = null;
        if (memory == null) {
            retryAt = tick + RETRY;
        } else if (learned != null) {
            if (learned.clearedAt > 0) memory.clear(learned.clearedAt);
            learned.chests.forEach(memory::put);
            learned = null;
            save();
        }
        return memory;
    }

    /** Прочитанная память или null; чтения не запускает. */
    public Memory loaded() {
        return memory;
    }

    public void remember(String current, Chest chest, long tick) {
        Memory target = get(current, tick);
        if (target == null) {
            learned().put(chest);
        } else {
            target.put(chest);
            save();
        }
    }

    public void forget(String current, long now, long tick) {
        Memory target = get(current, tick);
        if (target == null) {
            learned().clear(now);
        } else {
            target.clear(now);
            save();
        }
    }

    private Memory learned() {
        if (learned == null) learned = new Memory(world);
        return learned;
    }

    public void save() {
        if (memory != null) saver.submit(file.apply(world), memory.snapshot());
    }

    /** Выход из мира: узнанное и не дождавшееся чтения пишется само, при записи оно сольётся с файлом. */
    public void close() {
        if (learned != null) saver.submit(file.apply(world), learned);
        learned = null;
        memory = null;
        loading = null;
        world = null;
        retryAt = 0;
    }
}
