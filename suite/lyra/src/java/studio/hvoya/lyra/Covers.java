package studio.hvoya.lyra;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.Protocol;
import studio.hvoya.lyra.logic.Raster;

/**
 * Обложки: PNG просим у Lyra, разбираем в стороннем потоке, текстуру под нужный размер делаем
 * в потоке отрисовки. Памяти не больше MAX_PIXELS.
 */
public final class Covers {
    private static final int MAX_PIXELS = 6_000_000;
    private static final int AT_ONCE = 4;
    private static final long RETRY_MS = 30_000;

    private record Decoded(String key, int session, Textures.Image image) {
    }

    private final Model model;
    private final Textures textures;
    private final LinkedHashMap<String, Textures.Image> images = new LinkedHashMap<>(32, 0.75f, true);
    private final Set<String> waiting = new HashSet<>();
    private final Map<String, Long> failed = new HashMap<>();
    private final ConcurrentLinkedQueue<Decoded> decoded = new ConcurrentLinkedQueue<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Hvoya Lyra covers");
        thread.setDaemon(true);
        return thread;
    });
    private int pixels;
    private int session;

    public Covers(Model model, Textures textures) {
        this.model = model;
        this.textures = textures;
    }

    /** null — ещё не пришла. px — сторона в точках экрана, radius — скругление в них же. */
    public Textures.Tex get(String cover, int px, int radius) {
        if (cover == null || cover.isEmpty() || px <= 0) return null;
        take();
        int ask = px <= 96 ? 96 : px <= 256 ? 256 : 512;
        String key = ask + ":" + cover;
        Textures.Image image = images.get(key);
        if (image == null) {
            request(cover, ask, key);
            // Пока нужный размер в пути, годится любой уже полученный.
            for (int other : new int[] {512, 256, 96}) {
                image = images.get(other + ":" + cover);
                if (image != null) {
                    key = other + ":" + cover;
                    break;
                }
            }
            if (image == null) return null;
        }
        Textures.Image source = image;
        return textures.get("cover:" + key + ":" + px + ":" + radius, () -> {
            int[] argb = Raster.resample(source.argb(), source.width(), source.height(), px, px);
            Raster.round(argb, px, px, radius);
            return new Textures.Image(px, px, argb);
        });
    }

    private void request(String cover, int size, String key) {
        if (waiting.size() >= AT_ONCE || waiting.contains(key) || !model.connected()) return;
        Long until = failed.get(key);
        if (until != null && System.currentTimeMillis() < until) return;
        waiting.add(key);
        int asked = session;
        model.request("cover", Model.params("key", cover, "size", size), result -> {
            String png = Protocol.raw(result.body(), "png");
            if (!result.ok() || png.isEmpty()) {
                fail(key);
                return;
            }
            if (!worker.isShutdown()) worker.execute(() -> decode(key, asked, png));
        });
    }

    private void fail(String key) {
        waiting.remove(key);
        if (failed.size() > 500) failed.clear();
        failed.put(key, System.currentTimeMillis() + RETRY_MS);
    }

    private void decode(String key, int asked, String png) {
        Textures.Image image = null;
        try {
            byte[] bytes = Base64.getDecoder().decode(png);
            // Размер из заголовка проверяем до разбора: картинка на гигабайт не должна занять память.
            if (bytes.length > 24 && side(bytes, 16) <= 1024 && side(bytes, 20) <= 1024) {
                try (NativeImage read = NativeImage.read(new ByteArrayInputStream(bytes))) {
                    int w = read.getWidth(), h = read.getHeight();
                    int[] argb = new int[w * h];
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            //? if >=1.21.11
                            argb[y * w + x] = read.getPixel(x, y);
                            //? else
                            argb[y * w + x] = swap(read.getPixelRGBA(x, y));
                            //? end
                        }
                    }
                    image = new Textures.Image(w, h, argb);
                }
            }
        } catch (Exception e) {
            // испорченная картинка: останется заглушка
        }
        decoded.add(new Decoded(key, asked, image));
    }

    private static int side(byte[] png, int at) {
        int value = (png[at] & 255) << 24 | (png[at + 1] & 255) << 16 | (png[at + 2] & 255) << 8 | png[at + 3] & 255;
        return value <= 0 ? Integer.MAX_VALUE : value;
    }

    private static int swap(int abgr) {
        return abgr & 0xFF00FF00 | (abgr & 0xFF) << 16 | abgr >> 16 & 0xFF;
    }

    private void take() {
        if (session != model.session()) {
            // Новая Lyra — новые ключи и ни одного ожидаемого ответа.
            session = model.session();
            waiting.clear();
            failed.clear();
        }
        Decoded done;
        while ((done = decoded.poll()) != null) {
            if (done.session() != session) continue;
            waiting.remove(done.key());
            if (done.image() == null) {
                fail(done.key());
                continue;
            }
            Textures.Image old = images.put(done.key(), done.image());
            pixels += done.image().argb().length - (old == null ? 0 : old.argb().length);
            for (Iterator<Textures.Image> it = images.values().iterator(); pixels > MAX_PIXELS && it.hasNext(); ) {
                pixels -= it.next().argb().length;
                it.remove();
            }
        }
    }

    public void close() {
        worker.shutdownNow();
        images.clear();
        pixels = 0;
    }
}
