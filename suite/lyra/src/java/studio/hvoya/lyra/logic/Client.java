package studio.hvoya.lyra.logic;

import com.google.gson.JsonObject;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Соединение с Lyra в своих потоках. Игровой поток только кладёт строки в очередь (send) и забирает
 * пришедшее (poll): ни то ни другое не блокируется.
 */
public final class Client {
    public sealed interface Incoming {
    }

    public record Connected(String app, Set<String> features) implements Incoming {
    }

    public record Message(JsonObject json) implements Incoming {
    }

    public record Lost() implements Incoming {
    }

    private static final int MAX_IN = 1 << 20;
    private static final int MAX_OUT = 64 * 1024;
    private static final int CONNECT_MS = 2000;

    private final Path dir;
    private final String name;
    private final long retryMs;
    private final int helloMs;
    private final BlockingQueue<Incoming> inbox = new LinkedBlockingQueue<>(512);
    private volatile boolean running;
    private volatile long pid;
    private volatile Socket socket;
    private volatile BlockingQueue<String> outbox;
    private Thread thread;

    public Client(Path dir, String name, long retryMs, int helloMs) {
        this.dir = dir;
        this.name = name;
        this.retryMs = retryMs;
        this.helloMs = helloMs;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(this::run, "Hvoya Lyra");
        thread.setDaemon(true);
        thread.start();
    }

    public synchronized void stop() {
        running = false;
        close(socket);
        if (thread != null) thread.interrupt();
        try {
            if (thread != null) thread.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** false — соединения нет, строка слишком длинна или Lyra перестала читать. */
    public boolean send(String line) {
        BlockingQueue<String> queue = outbox;
        return queue != null && line.getBytes(StandardCharsets.UTF_8).length < MAX_OUT && queue.offer(line);
    }

    public long pid() {
        return pid;
    }

    /** null — пока нечего. */
    public Incoming poll() {
        return inbox.poll();
    }

    private void run() {
        while (running) {
            boolean connected = false;
            Thread writer = null;
            try (Socket s = new Socket()) {
                List<String> file = Files.readAllLines(dir.resolve("remote.port"), StandardCharsets.UTF_8);
                int port = Integer.parseInt(file.get(0).trim());
                String token = file.get(1).trim();
                pid = pid(file);
                socket = s;
                if (!running) return;
                s.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), port), CONNECT_MS);
                s.setTcpNoDelay(true);
                s.setSoTimeout(helloMs);
                OutputStream out = s.getOutputStream();
                InputStream in = new BufferedInputStream(s.getInputStream());
                write(out, Protocol.hello(token, name));
                JsonObject hello = Protocol.parse(readLine(in, System.nanoTime() + helloMs * 1_000_000L));
                if (hello == null || !hello.has("hello")) throw new IOException("это не Lyra");
                s.setSoTimeout(0);
                BlockingQueue<String> queue = new LinkedBlockingQueue<>(128);
                writer = writer(s, out, queue);
                outbox = queue;
                connected = true;
                inbox.put(new Connected(Protocol.text(hello, "app"), Protocol.features(hello)));
                while (running) {
                    JsonObject json = Protocol.parse(readLine(in, 0));
                    if (json != null) inbox.put(new Message(json));
                }
            } catch (IOException | RuntimeException e) {
                // Lyra не запущена или ушла: не пишем об этом в журнал каждые три секунды.
            } catch (InterruptedException e) {
                return;
            } finally {
                outbox = null;
                if (writer != null) writer.interrupt();
                socket = null;
            }
            try {
                if (connected) inbox.put(new Lost());
                if (running) Thread.sleep(retryMs);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private static long pid(List<String> file) {
        try {
            return file.size() > 2 ? Math.max(0, Long.parseLong(file.get(2).trim())) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static Thread writer(Socket s, OutputStream out, BlockingQueue<String> queue) {
        Thread thread = new Thread(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    String line = queue.poll(1, TimeUnit.SECONDS);
                    if (line != null) write(out, line);
                }
            } catch (IOException e) {
                close(s);
            } catch (InterruptedException ignored) {
                // соединение закрыто
            }
        }, "Hvoya Lyra send");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void write(OutputStream out, String line) throws IOException {
        out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    /** deadline в наносекундах, 0 — без срока: иначе сервер, отдающий по байту, держал бы нас вечно. */
    private static String readLine(InputStream in, long deadline) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(256);
        while (true) {
            int b = in.read();
            if (b < 0) throw new IOException("соединение закрыто");
            if (b == '\n') return line.toString(StandardCharsets.UTF_8);
            line.write(b);
            if (line.size() > MAX_IN) throw new IOException("строка длиннее 1 МиБ");
            if (deadline != 0 && System.nanoTime() > deadline) throw new IOException("нет приветствия");
        }
    }

    private static void close(Socket s) {
        if (s == null) return;
        try {
            s.close();
        } catch (IOException ignored) {
            // уже закрыт
        }
    }
}
