package studio.hvoya.farmer.test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.LinkedBlockingQueue;

/** Посредник между двумя играми: задерживает данные в обе стороны, как сеть до далёкого сервера. */
final class SlowLink {
    static final int PORT = 25598;
    static final int TARGET = 25599;
    /** В одну сторону, то есть пинг вдвое больше. */
    private static final long DELAY_NANOS = 75_000_000L;

    private record Chunk(byte[] data, long at) {}

    static void open() {
        try {
            ServerSocket server = new ServerSocket(PORT, 8, InetAddress.getByName("127.0.0.1"));
            daemon(() -> {
                while (true) {
                    Socket guest = server.accept();
                    Socket host = new Socket("127.0.0.1", TARGET);
                    guest.setTcpNoDelay(true);
                    host.setTcpNoDelay(true);
                    pipe(guest, host);
                    pipe(host, guest);
                }
            });
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean isOpen() {
        try (Socket probe = new Socket()) {
            probe.connect(new InetSocketAddress("127.0.0.1", PORT), 500);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void pipe(Socket from, Socket to) {
        LinkedBlockingQueue<Chunk> queue = new LinkedBlockingQueue<>();
        daemon(() -> {
            byte[] buffer = new byte[65536];
            try {
                for (int n = from.getInputStream().read(buffer); n >= 0; n = from.getInputStream().read(buffer)) {
                    queue.add(new Chunk(java.util.Arrays.copyOf(buffer, n), System.nanoTime() + DELAY_NANOS));
                }
            } finally {
                queue.add(new Chunk(new byte[0], System.nanoTime() + DELAY_NANOS));
            }
        });
        daemon(() -> {
            try (from; to) {
                for (Chunk chunk = queue.take(); chunk.data.length > 0; chunk = queue.take()) {
                    long wait = chunk.at - System.nanoTime();
                    if (wait > 0) Thread.sleep(wait / 1_000_000, (int) (wait % 1_000_000));
                    to.getOutputStream().write(chunk.data);
                }
            }
        });
    }

    private interface Work {
        void run() throws Exception;
    }

    private static void daemon(Work work) {
        Thread thread = new Thread(() -> {
            try {
                work.run();
            } catch (Exception e) {
                // соединение закрыто
            }
        }, "farmer-slow-link");
        thread.setDaemon(true);
        thread.start();
    }
}
