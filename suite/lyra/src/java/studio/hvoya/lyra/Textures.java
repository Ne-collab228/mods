package studio.hvoya.lyra;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
//? if >=1.21.11
import net.minecraft.resources.Identifier;
//? else
import net.minecraft.resources.ResourceLocation;
//? end

/**
 * Свои текстуры: значки, круги, градиенты и обложки, нарисованные под точный размер на экране.
 * Только поток отрисовки. Лишнее удаляется между кадрами (trim), а не во время рисования.
 */
public final class Textures {
    private static final int KEEP = 160;
    private static final long FRESH_MS = 3000;
    /** Даже свежих не держим больше: перетаскивание ползунка не должно копить текстуры без конца. */
    private static final int MOST = 600;

    public static final class Tex {
        //? if >=1.21.11
        final Identifier id;
        //? else
        final ResourceLocation id;
        //? end
        public final int width, height;
        private long used;

        private Tex(int number, int width, int height) {
            //? if >=1.21.11
            id = Identifier.fromNamespaceAndPath("hvoya_lyra", "live/" + number);
            //? else
            id = ResourceLocation.fromNamespaceAndPath("hvoya_lyra", "live/" + number);
            //? end
            this.width = width;
            this.height = height;
        }
    }

    /** Пиксели ARGB по строкам. */
    public record Image(int width, int height, int[] argb) {
    }

    private final Map<String, Tex> map = new HashMap<>();
    private int counter;

    public Tex get(String key, Supplier<Image> make) {
        Tex tex = map.get(key);
        if (tex == null) {
            Image image = make.get();
            NativeImage pixels = new NativeImage(image.width(), image.height(), false);
            for (int y = 0; y < image.height(); y++) {
                for (int x = 0; x < image.width(); x++) {
                    int c = image.argb()[y * image.width() + x];
                    //? if >=1.21.11
                    pixels.setPixel(x, y, c);
                    //? else
                    pixels.setPixelRGBA(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF);
                    //? end
                }
            }
            tex = new Tex(++counter, image.width(), image.height());
            //? if >=1.21.11
            DynamicTexture texture = new DynamicTexture(() -> "hvoya_lyra", pixels);
            //? else
            DynamicTexture texture = new DynamicTexture(pixels);
            //? end
            Minecraft.getInstance().getTextureManager().register(tex.id, texture);
            map.put(key, tex);
        }
        tex.used = System.nanoTime() / 1_000_000;
        return tex;
    }

    public void trim() {
        if (map.size() <= KEEP) return;
        long now = System.nanoTime() / 1_000_000;
        for (Iterator<Tex> it = map.values().iterator(); it.hasNext(); ) {
            Tex tex = it.next();
            if (now - tex.used > FRESH_MS || map.size() > MOST) {
                Minecraft.getInstance().getTextureManager().release(tex.id);
                it.remove();
            }
        }
    }

    public void clear() {
        for (Tex tex : map.values()) Minecraft.getInstance().getTextureManager().release(tex.id);
        map.clear();
    }

    public int size() {
        return map.size();
    }
}
