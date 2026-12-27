package studio.hvoya.selftest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Надписи, нарисованные с прошлой очистки, и где они на экране (в единицах интерфейса). */
public final class TextSpy {
    private static final int LIMIT = 4000;
    private static final List<Line> SEEN = new ArrayList<>();
    private static boolean on;
    /** Значение поля ввода, в которое печатали последним. */
    public static volatile String typed = "";

    /** Прямоугольник надписи; высота строки — 9. */
    public record Line(Component text, double x1, double y1, double x2, double y2) {
        public boolean overlaps(double left, double top, double right, double bottom) {
            return x1 < right && x2 > left && y1 < bottom && y2 > top;
        }

        public boolean overlaps(Line other) {
            return overlaps(other.x1, other.y1, other.x2, other.y2);
        }

        @Override
        public String toString() {
            return "«" + text.getString() + "» " + Math.round(x1) + "," + Math.round(y1) + ".." + Math.round(x2) + ","
                    + Math.round(y2);
        }
    }

    private TextSpy() {
    }

    /** x, y — уже на экране; scale — масштаб, с которым рисуют. */
    public static void saw(Component text, double x, double y, double scale) {
        if (!on || SEEN.size() >= LIMIT) return;
        double width = Minecraft.getInstance().font.width(text) * scale;
        SEEN.add(new Line(text, x, y, x + width, y + 9 * scale));
    }

    static void start() {
        SEEN.clear();
        on = true;
    }

    static List<Line> stop() {
        on = false;
        return List.copyOf(SEEN);
    }
}
