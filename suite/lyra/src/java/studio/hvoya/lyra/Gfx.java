package studio.hvoya.lyra;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
//? if >=1.21.11
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
//? else
import net.minecraft.resources.ResourceLocation;
//? end
import studio.hvoya.lyra.logic.Icon;
import studio.hvoya.lyra.logic.Raster;
import studio.hvoya.lyra.logic.Times;

/**
 * Рисование в собственных единицах: одна единица — ровно unit точек экрана, поэтому значки, скругления,
 * обложки и шрифт не размываются ни при каком масштабе интерфейса. Создать, нарисовать, вызвать end().
 */
public final class Gfx {
    public enum Type {
        SMALL("m7", 7), BODY("m8", 8), BOLD("b8", 8), LARGE("b10", 10), TITLE("b13", 13);

        private final String file;
        final int size;

        Type(String file, int size) {
            this.file = file;
            this.size = size;
        }
    }

    private static final Style[][] STYLES = new Style[Type.values().length][7];

    private final __GRAPHICS__ graphics;
    private final Textures textures;
    private final Font font = Minecraft.getInstance().font;
    public final int unit;
    /** Единиц в точке интерфейса. */
    public final float k;
    private float alpha = 1;

    public Gfx(__GRAPHICS__ graphics, Textures textures, int unit) {
        this.graphics = graphics;
        this.textures = textures;
        this.unit = unit;
        this.k = (float) (unit / (double) Minecraft.getInstance().getWindow().getGuiScale());
        push();
        scale(k);
    }

    public void end() {
        pop();
    }

    /** Прозрачность всего нарисованного дальше. */
    public void alpha(float value) {
        alpha = value;
    }

    private int faded(int color) {
        if (alpha >= 1) return color;
        return (int) ((color >>> 24) * alpha) << 24 | color & 0xFFFFFF;
    }

    private void push() {
        //? if >=1.21.11
        graphics.pose().pushMatrix();
        //? else
        graphics.pose().pushPose();
        //? end
    }

    private void pop() {
        //? if >=1.21.11
        graphics.pose().popMatrix();
        //? else
        graphics.pose().popPose();
        //? end
    }

    private void translate(float x, float y) {
        //? if >=1.21.11
        graphics.pose().translate(x, y);
        //? else
        graphics.pose().translate(x, y, 0);
        //? end
    }

    private void scale(float s) {
        //? if >=1.21.11
        graphics.pose().scale(s, s);
        //? else
        graphics.pose().scale(s, s, 1);
        //? end
    }

    public void fill(int x, int y, int w, int h, int color) {
        if (w > 0 && h > 0) graphics.fill(x, y, x + w, y + h, faded(color));
    }

    public void gradient(int x, int y, int w, int h, int top, int bottom) {
        graphics.fillGradient(x, y, x + w, y + h, faded(top), faded(bottom));
    }

    /** Заливка со скруглёнными углами. */
    public void round(int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        if (r <= 0) {
            fill(x, y, w, h, color);
            return;
        }
        // Всё в точках экрана: углы — четверти одного круга.
        int px = r * unit;
        Textures.Tex circle = textures.get("circle:" + px + ":" + color, () -> {
            int[] argb = new int[4 * px * px];
            java.util.Arrays.fill(argb, color);
            Raster.round(argb, 2 * px, 2 * px, px);
            return new Textures.Image(2 * px, 2 * px, argb);
        });
        int u = unit, x0 = x * u, y0 = y * u, pw = w * u, ph = h * u;
        push();
        scale(1f / u);
        blit(circle, x0, y0, px, px, 0, 0);
        blit(circle, x0 + pw - px, y0, px, px, px, 0);
        blit(circle, x0, y0 + ph - px, px, px, 0, px);
        blit(circle, x0 + pw - px, y0 + ph - px, px, px, px, px);
        fill(x0 + px, y0, pw - 2 * px, px, color);
        fill(x0, y0 + px, pw, ph - 2 * px, color);
        fill(x0 + px, y0 + ph - px, pw - 2 * px, px, color);
        pop();
    }

    /** Скруглённая плашка с градиентом в три цвета. */
    public void pill(int x, int y, int w, int h, int radius, int left, int middle, int right) {
        if (w <= 0 || h <= 0) return;
        image(textures.get("pill:" + w * unit + "x" + h * unit + ":" + radius + ":" + left + ":" + middle + ":" + right,
                () -> new Textures.Image(w * unit, h * unit,
                        Raster.pill(w * unit, h * unit, radius * unit, left, middle, right))), x, y);
    }

    public void icon(Icon icon, int x, int y, int size, int color) {
        int px = size * unit;
        image(textures.get("icon:" + icon + ":" + px + ":" + color,
                () -> new Textures.Image(px, px, Raster.icon(icon, px, color))), x, y);
    }

    /** Текстура точка в точку; x и y в единицах. */
    public void image(Textures.Tex tex, int x, int y) {
        push();
        scale(1f / unit);
        blit(tex, x * unit, y * unit, tex.width, tex.height, 0, 0);
        pop();
    }

    private void blit(Textures.Tex tex, int x, int y, int w, int h, int u, int v) {
        //? if >=1.21.11
        graphics.blit(RenderPipelines.GUI_TEXTURED, tex.id, x, y, u, v, w, h, w, h, tex.width, tex.height,
                faded(0xFFFFFFFF));
        //? else
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        graphics.setColor(1, 1, 1, alpha);
        graphics.blit(tex.id, x, y, w, h, u, v, w, h, tex.width, tex.height);
        graphics.setColor(1, 1, 1, 1);
        //? end
    }

    private Style style(Type type) {
        int sharp = Math.max(1, Math.min(6, unit));
        Style style = STYLES[type.ordinal()][sharp];
        if (style == null) {
            String path = type.file + "_" + sharp;
            //? if >=1.21.11
            style = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath("hvoya_lyra", path)));
            //? else
            style = Style.EMPTY.withFont(ResourceLocation.fromNamespaceAndPath("hvoya_lyra", path));
            //? end
            STYLES[type.ordinal()][sharp] = style;
        }
        return style;
    }

    private Component component(String text, Type type) {
        return Component.literal(text).withStyle(style(type));
    }

    public int width(String text, Type type) {
        return font.width(component(text, type));
    }

    /** Строка, выровненная по середине высоты centerY. */
    public void text(String text, int x, int centerY, Type type, int color) {
        color = faded(color);
        if ((color >>> 24) < 4 || text.isEmpty()) return;
        push();
        // Середина заглавной буквы — на 0,36 размера выше базовой линии, а та на 7 ниже верха строки.
        translate(x, Math.round((centerY - 7 + 0.36f * type.size) * unit) / (float) unit);
        //? if >=26.1
        graphics.text(font, component(text, type), 0, 0, color, false);
        //? else
        graphics.drawString(font, component(text, type), 0, 0, color, false);
        //? end
        pop();
    }

    public void centered(String text, int centerX, int centerY, Type type, int color) {
        text(text, centerX - width(text, type) / 2, centerY, type, color);
    }

    /** Обрезает с многоточием. */
    public String fit(String text, int max, Type type) {
        if (width(text, type) <= max) return text;
        int low = 0, high = text.length();
        while (low < high) {
            int middle = (low + high + 1) / 2;
            if (width(text.substring(0, middle) + "…", type) <= max) low = middle;
            else high = middle - 1;
        }
        if (low > 0 && Character.isHighSurrogate(text.charAt(low - 1))) low--;
        return text.substring(0, low).stripTrailing() + "…";
    }

    /** Длинная строка ездит туда и обратно внутри своего места. */
    public void marquee(String text, int x, int centerY, int max, Type type, int color) {
        int width = width(text, type);
        if (width <= max) {
            text(text, x, centerY, type, color);
            return;
        }
        double shift = Times.marquee(width - max, System.currentTimeMillis());
        clip(x, centerY - type.size, max, 2 * type.size + 1);
        push();
        translate((float) -(Math.round(shift * unit) / (double) unit), 0);
        text(text, x, centerY, type, color);
        pop();
        unclip();
    }

    public void clip(int x, int y, int w, int h) {
        //? if >=1.21.11
        graphics.enableScissor(x, y, x + Math.max(0, w), y + Math.max(0, h));
        //? else
        graphics.enableScissor((int) Math.floor(x * k), (int) Math.floor(y * k),
                (int) Math.ceil((x + Math.max(0, w)) * k), (int) Math.ceil((y + Math.max(0, h)) * k));
        //? end
    }

    public void unclip() {
        graphics.disableScissor();
    }
}
