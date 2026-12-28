package studio.hvoya.finder.logic;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Чтение и запись памяти мира: по файлу JSON на мир. */
public final class MemoryFile {
    public static final long MAX_BYTES = 16L * 1024 * 1024;
    /** Сколько ждать замок, занятый другим окном игры. */
    public static final long LOCK_WAIT_MS = 5000;
    /** Временные файлы старше этого остались от оборванных записей. */
    private static final long STALE_TEMP_MS = 10 * 60 * 1000;
    private static final Gson GSON = new Gson();

    private MemoryFile() {
    }

    /** Имя файла из названия мира: читаемая часть и хеш, чтобы разные миры не слиплись. */
    public static String fileName(String world) {
        String safe = world.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        if (safe.length() > 48) safe = safe.substring(0, 48);
        long hash = 0xcbf29ce484222325L;
        for (byte b : world.getBytes(StandardCharsets.UTF_8)) hash = (hash ^ (b & 0xFF)) * 0x100000001b3L;
        return safe + "-" + Long.toHexString(hash) + ".json";
    }

    /**
     * Нет файла — пустая память. Испорченный откладывается в сторону — тоже пустая.
     * null — файл есть, но сейчас не читается: тогда писать поверх него нельзя.
     */
    public static Memory load(Path file, String world) {
        if (Files.notExists(file)) return new Memory(world);
        byte[] data = null;
        try {
            if (Files.size(file) <= MAX_BYTES) data = Files.readAllBytes(file);
        } catch (IOException e) {
            System.err.println("[Hvoya Finder] пока не читается " + file + ": " + e);
            return null;
        }
        try {
            if (data == null) throw new IOException("файл слишком большой");
            Memory memory = GSON.fromJson(new String(data, StandardCharsets.UTF_8), Memory.class);
            if (memory == null) throw new IOException("пустой файл");
            memory.clean();
            memory.world = world;
            return memory;
        } catch (IOException | RuntimeException e) {
            System.err.println("[Hvoya Finder] не удалось прочитать " + file + ": " + e);
            return putAside(file) ? new Memory(world) : null;
        }
    }

    /** Испорченный файл переименовывается, не затирая прежние отложенные. */
    private static boolean putAside(Path file) {
        for (int i = 1; i < 1000; i++) {
            Path aside = file.resolveSibling(file.getFileName() + ".broken" + (i == 1 ? "" : String.valueOf(i)));
            if (Files.exists(aside)) continue;
            try {
                Files.move(file, aside);
                return true;
            } catch (IOException e) {
                return false;
            }
        }
        return false;
    }

    /**
     * Под замком: читаем файл, сливаем с нашим, пишем рядом и переставляем. Второе окно игры ничего не
     * теряет, оборванная запись не портит прежний файл. false — не вышло, файл не тронут.
     */
    public static boolean save(Path file, Memory memory) {
        try {
            Files.createDirectories(file.getParent());
            Path lockFile = file.resolveSibling(file.getFileName() + ".lock");
            try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock lock = lock(channel)) {
                if (lock == null) {
                    System.err.println("[Hvoya Finder] замок занят, сохраним позже: " + file);
                    return false;
                }
                removeStaleTemps(file.getParent());
                Memory disk = load(file, memory.world);
                if (disk == null) return false;
                write(file, Memory.merge(disk, memory));
                return true;
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("[Hvoya Finder] не удалось сохранить " + file + ": " + e);
            return false;
        }
    }

    /** null, если за отведённое время замок так и не освободился. */
    private static FileLock lock(FileChannel channel) throws IOException {
        long deadline = System.nanoTime() + LOCK_WAIT_MS * 1_000_000;
        while (true) {
            try {
                FileLock lock = channel.tryLock();
                if (lock != null) return lock;
            } catch (OverlappingFileLockException busy) {
                // держит кто-то в этом же процессе
            }
            if (System.nanoTime() >= deadline) return null;
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
    }

    private static void removeStaleTemps(Path folder) {
        long old = System.currentTimeMillis() - STALE_TEMP_MS;
        try (DirectoryStream<Path> temps = Files.newDirectoryStream(folder, "save-*.tmp")) {
            for (Path temp : temps) {
                if (Files.getLastModifiedTime(temp).toMillis() < old) Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            // уберём в другой раз
        }
    }

    private static void write(Path file, Memory memory) throws IOException {
        byte[] data = GSON.toJson(memory).getBytes(StandardCharsets.UTF_8);
        // Лишнее по давности, пока не уложимся в предел.
        while (data.length > MAX_BYTES && !memory.chests.isEmpty()) {
            memory.trim(memory.chests.size() * 3 / 4);
            data = GSON.toJson(memory).getBytes(StandardCharsets.UTF_8);
        }
        Path temp = Files.createTempFile(file.getParent(), "save-", ".tmp");
        try {
            // Сначала на диск, потом переименование: иначе после сбоя питания останется пустой файл.
            try (FileChannel out = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(data);
                while (buffer.hasRemaining()) out.write(buffer);
                out.force(true);
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
