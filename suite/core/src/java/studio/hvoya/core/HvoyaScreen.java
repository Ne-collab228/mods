package studio.hvoya.core;

import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//? if >=1.21.9
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//? end

/** Экран мода. Наследник создаёт виджеты в init(), как обычно, и рисует в draw(). */
public abstract class HvoyaScreen extends Screen {
    protected final Screen parent;

    protected HvoyaScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    @Override
    public void onClose() {
        HvoyaMod.open(parent);
    }

    /** Поверх виджетов. */
    protected abstract void draw(Draw draw, int mouseX, int mouseY);

    /** Клавиша (код GLFW) раньше, чем её получит поле ввода. */
    protected boolean key(int glfwCode) {
        return false;
    }

    /** Щелчок, который не забрал ни один виджет; button: 0 — левая, 1 — правая. */
    protected boolean click(double x, double y, int button) {
        return false;
    }

    /** amount больше нуля — колёсико вверх. */
    protected boolean scroll(double x, double y, double amount) {
        return false;
    }

    protected boolean drag(double x, double y, int button, double dx, double dy) {
        return false;
    }

    /** Кнопку мыши отпустили; виджеты получат это тоже. */
    protected void release(double x, double y, int button) {
    }

    //? if >=26.4
    @Override
    public void extractRenderState(__GRAPHICS__ graphics) {
        super.extractRenderState(graphics);
        draw(new Draw(graphics), graphics.mouseX(), graphics.mouseY());
    }
    //? elif >=26.1
    @Override
    public void extractRenderState(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        draw(new Draw(graphics), mouseX, mouseY);
    }
    //? else
    @Override
    public void render(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
        //? if <1.20.2
        renderBackground(graphics);
        //? end
        super.render(graphics, mouseX, mouseY, delta);
        draw(new Draw(graphics), mouseX, mouseY);
    }
    //? end

    //? if >=1.21.9
    @Override
    public boolean keyPressed(KeyEvent event) {
        return key(Keys.toGlfw(event.key())) || super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        return super.mouseClicked(event, doubled) || click(event.x(), event.y(), Keys.button(event.button()));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return drag(event.x(), event.y(), Keys.button(event.button()), dx, dy) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        release(event.x(), event.y(), Keys.button(event.button()));
        return super.mouseReleased(event);
    }
    //? else
    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        return key(key) || super.keyPressed(key, scancode, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return super.mouseClicked(x, y, button) || click(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return drag(x, y, button, dx, dy) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        release(x, y, button);
        return super.mouseReleased(x, y, button);
    }
    //? end

    //? if >=1.20.2
    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return scroll(x, y, vertical) || super.mouseScrolled(x, y, horizontal, vertical);
    }
    //? else
    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        return scroll(x, y, amount) || super.mouseScrolled(x, y, amount);
    }
    //? end
}
