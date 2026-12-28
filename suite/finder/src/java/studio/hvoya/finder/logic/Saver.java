package studio.hvoya.finder.logic;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Пишет и читает память в отдельном потоке. Несколько изменений подряд сливаются в одну запись. */
public class Saver {
    private static final long FIRST_RETRY_MS = 500, LAST_RETRY_MS = 30_000;

    private final Map<Path, Memory> pending = new ConcurrentHashMap<>();
    /** Через сколько повторить неудавшуюся запись; трогает только поток записи. */
    private final Map<Path, Long> retries = new HashMap<>();
    private final ScheduledExecutorService thread = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread result = new Thread(task, "hvoya-finder-save");
        result.setDaemon(true);
        return result;
    });

    /** memory — снимок, который больше никто не меняет. */
    public void submit(Path file, Memory memory) {
        // Прежний снимок мог ещё не записаться: дополняем его, а не выбрасываем.
        pending.merge(file, memory, Memory::merge);
        thread.execute(() -> {
            if (!write(file)) retry(file);
        });
    }

    private boolean write(Path file) {
        Memory memory = pending.remove(file);
        if (memory == null) return true;
        if (MemoryFile.save(file, memory)) {
            retries.remove(file);
            return true;
        }
        // Пока писали, мог прийти снимок новее: он главный.
        pending.merge(file, memory, (newer, failed) -> Memory.merge(failed, newer));
        return false;
    }

    /** Не вышло — пробуем ещё, всё реже, не дожидаясь следующего изменения. */
    private void retry(Path file) {
        if (retries.containsKey(file)) return;
        schedule(file, FIRST_RETRY_MS);
    }

    private void schedule(Path file, long delay) {
        retries.put(file, delay);
        thread.schedule(() -> {
            if (!write(file)) schedule(file, Math.min(LAST_RETRY_MS, delay * 2));
        }, delay, TimeUnit.MILLISECONDS);
    }

    /**
     * Читает после всех поставленных раньше записей. То, что записать пока не удалось, не теряется.
     * Результат — как у {@link MemoryFile#load}; объекты в нём ни с кем не общие.
     */
    public Future<Memory> load(Path file, String world) {
        return thread.submit(() -> {
            Memory disk = MemoryFile.load(file, world);
            Memory unsaved = pending.get(file);
            return disk == null || unsaved == null ? disk : Memory.merge(disk, unsaved.snapshot());
        });
    }

    /** Дождаться записи всего отложенного: перед выходом. */
    public void flush() {
        try {
            thread.submit(() -> {
                for (int attempt = 0; attempt < 5 && !pending.isEmpty(); attempt++) {
                    if (attempt > 0) Thread.sleep(200);
                    pending.keySet().forEach(this::write);
                }
                return null;
            }).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            System.err.println("[Hvoya Finder] не дождались записи: " + e);
        }
    }
}
