package studio.hvoya.finder.logic;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Пишет память в отдельном потоке. Несколько изменений подряд сливаются в одну запись. */
public class Saver {
    private final Map<Path, Memory> pending = new ConcurrentHashMap<>();
    private final ExecutorService thread = Executors.newSingleThreadExecutor(task -> {
        Thread result = new Thread(task, "hvoya-finder-save");
        result.setDaemon(true);
        return result;
    });

    /** memory — снимок, который больше никто не меняет. */
    public void submit(Path file, Memory memory) {
        pending.put(file, memory);
        thread.execute(() -> write(file));
    }

    private void write(Path file) {
        Memory memory = pending.remove(file);
        // Не вышло — оставляем до следующего раза.
        if (memory != null && !MemoryFile.save(file, memory)) pending.putIfAbsent(file, memory);
    }

    /**
     * Читает в том же потоке, после всех поставленных раньше записей: большая память не подвешивает игру.
     * То, что записать пока не удалось, не теряется. Результат — как у {@link MemoryFile#load}.
     */
    public Future<Memory> load(Path file, String world) {
        return thread.submit(() -> {
            Memory disk = MemoryFile.load(file, world);
            Memory unsaved = pending.get(file);
            return disk == null || unsaved == null ? disk : Memory.merge(disk, unsaved);
        });
    }

    /** Дождаться записи всего отложенного: перед выходом. */
    public void flush() {
        try {
            thread.submit(() -> pending.keySet().forEach(this::write)).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            System.err.println("[Hvoya Finder] не дождались записи: " + e);
        }
    }
}
