package studio.hvoya.lyra.logic;

/** Картинки по точкам (ARGB, по строкам): значки, круги, градиенты и обложки нужного размера. */
public final class Raster {
    private Raster() {
    }

    /** Уменьшение усреднением по площади (увеличение — ближайшая точка). */
    public static int[] resample(int[] src, int sw, int sh, int dw, int dh) {
        int[] out = new int[dw * dh];
        for (int y = 0; y < dh; y++) {
            int y0 = y * sh / dh, y1 = Math.max(y0 + 1, (y + 1) * sh / dh);
            for (int x = 0; x < dw; x++) {
                int x0 = x * sw / dw, x1 = Math.max(x0 + 1, (x + 1) * sw / dw);
                long a = 0, r = 0, g = 0, b = 0;
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        int c = src[sy * sw + sx];
                        a += c >>> 24;
                        r += c >> 16 & 255;
                        g += c >> 8 & 255;
                        b += c & 255;
                    }
                }
                int n = (y1 - y0) * (x1 - x0);
                out[y * dw + x] = (int) (a / n) << 24 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
            }
        }
        return out;
    }

    /** Скругляет углы готовой картинки, край сглажен. */
    public static void round(int[] px, int w, int h, double radius) {
        double r = Math.min(radius, Math.min(w, h) / 2.0);
        for (int y = 0; y < h; y++) {
            double dy = Math.max(Math.max(r - (y + 0.5), (y + 0.5) - (h - r)), 0);
            for (int x = 0; x < w; x++) {
                double dx = Math.max(Math.max(r - (x + 0.5), (x + 0.5) - (w - r)), 0);
                if (dx == 0 || dy == 0) continue;
                double cover = Math.max(0, Math.min(1, r - Math.hypot(dx, dy) + 0.5));
                int i = y * w + x;
                px[i] = (int) ((px[i] >>> 24) * cover) << 24 | px[i] & 0xFFFFFF;
            }
        }
    }

    public static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int x = a >>> shift & 255, y = b >>> shift & 255;
            result |= (int) Math.round(x + (y - x) * t) << shift;
        }
        return result;
    }

    /** Прямоугольник со скруглением и горизонтальным градиентом через три цвета (или два одинаковых). */
    public static int[] pill(int w, int h, double radius, int left, int middle, int right) {
        int[] px = new int[w * h];
        for (int x = 0; x < w; x++) {
            double t = w == 1 ? 0 : (double) x / (w - 1);
            int color = t < 0.5 ? mix(left, middle, t * 2) : mix(middle, right, t * 2 - 1);
            for (int y = 0; y < h; y++) px[y * w + x] = color;
        }
        round(px, w, h, radius);
        return px;
    }

    /** Значок size×size одним цветом. Рисунки заданы в квадрате 24×24, край сглажен выборкой 4×4. */
    public static int[] icon(Icon icon, int size, int color) {
        int[] px = new int[size * size];
        int samples = 4;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int hit = 0;
                for (int i = 0; i < samples; i++) {
                    for (int j = 0; j < samples; j++) {
                        if (icon.inside((x + (i + 0.5) / samples) * 24 / size, (y + (j + 0.5) / samples) * 24 / size)) {
                            hit++;
                        }
                    }
                }
                px[y * size + x] = (color >>> 24) * hit / (samples * samples) << 24 | color & 0xFFFFFF;
            }
        }
        return px;
    }
}
