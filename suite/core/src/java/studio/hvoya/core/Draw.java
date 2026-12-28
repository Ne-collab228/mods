package studio.hvoya.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Рисование на экране. Цвета — ARGB, непрозрачный белый — 0xFFFFFFFF. */
public final class Draw {
    private final __GRAPHICS__ graphics;
    private final Font font = Minecraft.getInstance().font;
    //? if <1.21.6
    /** Предметы рисуются выше плоскости: всё, что после них, надо поднимать над ними. */
    private boolean raised;
    //? end

    Draw(__GRAPHICS__ graphics) {
        this.graphics = graphics;
    }

    /** Рисование поверх уже нарисованных предметов. */
    static Draw overItems(__GRAPHICS__ graphics) {
        Draw draw = new Draw(graphics);
        draw.itemDrawn();
        return draw;
    }

    public int width() {
        return graphics.guiWidth();
    }

    public int height() {
        return graphics.guiHeight();
    }

    public int textWidth(Component text) {
        return font.width(text);
    }

    public void fill(int x1, int y1, int x2, int y2, int color) {
        above(() -> graphics.fill(x1, y1, x2, y2, color));
    }

    /** Рамка толщиной в точку. */
    public void outline(int x, int y, int width, int height, int color) {
        fill(x, y, x + width, y + 1, color);
        fill(x, y + height - 1, x + width, y + height, color);
        fill(x, y + 1, x + 1, y + height - 1, color);
        fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    public void text(Component text, int x, int y, int color) {
        text(text, x, y, color, true);
    }

    public void text(Component text, int x, int y, int color, boolean shadow) {
        //? if >=26.1
        above(() -> graphics.text(font, text, x, y, color, shadow));
        //? else
        above(() -> graphics.drawString(font, text, x, y, color, shadow));
        //? end
    }

    public void text(String text, int x, int y, int color) {
        text(Component.literal(text), x, y, color, true);
    }

    public void centered(Component text, int x, int y, int color) {
        text(text, x - font.width(text) / 2, y, color, true);
    }

    /** Только значок, 16×16. */
    public void item(ItemStack stack, int x, int y) {
        icon(stack, x, y);
        itemDrawn();
    }

    /** Значок с количеством и полоской прочности, как в инвентаре. */
    public void itemWithCount(ItemStack stack, int x, int y) {
        icon(stack, x, y);
        //? if >=26.1
        graphics.itemDecorations(font, stack, x, y);
        //? else
        graphics.renderItemDecorations(font, stack, x, y);
        //? end
        itemDrawn();
    }

    /** То же со своей подписью вместо количества. */
    public void item(ItemStack stack, int x, int y, String label) {
        icon(stack, x, y);
        //? if >=26.1
        graphics.itemDecorations(font, stack, x, y, label);
        //? else
        graphics.renderItemDecorations(font, stack, x, y, label);
        //? end
        itemDrawn();
    }

    public void push() {
        //? if >=1.21.6
        graphics.pose().pushMatrix();
        //? else
        graphics.pose().pushPose();
        //? end
    }

    public void translate(float x, float y) {
        //? if >=1.21.6
        graphics.pose().translate(x, y);
        //? else
        graphics.pose().translate(x, y, 0);
        //? end
    }

    public void scale(float scale) {
        //? if >=1.21.6
        graphics.pose().scale(scale, scale);
        //? else
        graphics.pose().scale(scale, scale, 1);
        //? end
    }

    public void pop() {
        //? if >=1.21.6
        graphics.pose().popMatrix();
        //? else
        graphics.pose().popPose();
        //? end
    }

    private void icon(ItemStack stack, int x, int y) {
        //? if >=26.1
        graphics.item(stack, x, y);
        //? else
        graphics.renderItem(stack, x, y);
        //? end
    }

    private void itemDrawn() {
        //? if <1.21.6
        raised = true;
        //? end
    }

    /**
     * HUD нарисован, дальше игра рисует своё поверх него. До 1.21.6 интерфейс идёт с проверкой глубины,
     * а значки и подписи над ними подняты над плоскостью и закрыли бы полоску босса, таблицу и чат.
     * Поэтому после них глубина очищается: на уже нарисованные точки это не влияет.
     */
    void sink() {
        //? if <1.21.6
        if (raised) {
            graphics.flush();
            //? if <1.21.2
            com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            //? elif <1.21.5
            com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
            //? else
            com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder()
                    .clearDepthTexture(Minecraft.getInstance().getMainRenderTarget().getDepthTexture(), 1.0);
            //? end
        }
        //? end
    }

    private void above(Runnable drawing) {
        //? if <1.21.6
        if (raised) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 250);
            drawing.run();
            graphics.pose().popPose();
            return;
        }
        //? end
        drawing.run();
    }
}
