package studio.hvoya.core;

import java.util.function.Consumer;
import java.util.function.Predicate;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import studio.hvoya.core.mixin.ContainerScreenAccessor;
//? if <1.21.2
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import studio.hvoya.core.mixin.RecipeBookAccessor;
//? end

/** Связь миксина окна с модом. Моду этот класс не нужен. */
public final class Containers {
    public static final class View implements ContainerView {
        private final AbstractContainerScreen<?> screen;
        private final Consumer<AbstractWidget> adder;
        private int mouseX, mouseY;

        private View(AbstractContainerScreen<?> screen, Consumer<AbstractWidget> adder) {
            this.screen = screen;
            this.adder = adder;
        }

        @Override
        public AbstractContainerScreen<?> screen() {
            return screen;
        }

        @Override
        public int left() {
            return ((ContainerScreenAccessor) screen).__MOD_ID__$left();
        }

        @Override
        public int top() {
            return ((ContainerScreenAccessor) screen).__MOD_ID__$top();
        }

        @Override
        public int width() {
            return ((ContainerScreenAccessor) screen).__MOD_ID__$width();
        }

        @Override
        public Slot hoveredSlot() {
            //? if >=26.4
            var widget = ((ContainerScreenAccessor) screen).__MOD_ID__$hovered();
            return widget == null ? null : widget.slot();
            //? else
            return ((ContainerScreenAccessor) screen).__MOD_ID__$hovered();
            //? end
        }

        @Override
        public int mouseX() {
            return mouseX;
        }

        @Override
        public int mouseY() {
            return mouseY;
        }

        @Override
        public void add(AbstractWidget widget) {
            adder.accept(widget);
        }
    }

    /** Клавиша, первое нажатие которой забрал мод: игре не достаются и её повторы. */
    private static int taken = Integer.MIN_VALUE;
    private static boolean repeat;

    private Containers() {
    }

    /** Действие клавиатуры, которое сейчас разбирает игра. */
    public static void keyAction(int action) {
        repeat = action == InputConstants.REPEAT;
    }

    /** Нажатие клавиши в окне. Автоповтор до мода не доходит. */
    public static boolean key(View view, int code, Predicate<KeyMapping> pressed) {
        if (repeat) return view != null && code == taken;
        boolean used = pressed(view, pressed);
        if (used) taken = code;
        else if (code == taken) taken = Integer.MIN_VALUE;
        return used;
    }

    public static View opened(AbstractContainerScreen<?> screen, View view, Consumer<AbstractWidget> adder) {
        if (view == null) view = new View(screen, adder);
        HvoyaMod.instance().containerOpened(view);
        return view;
    }

    public static boolean pressed(View view, Predicate<KeyMapping> pressed) {
        if (view == null) return false;
        // Пока печатают в поле ввода, буквы принадлежат ему.
        for (GuiEventListener child : view.screen.children()) {
            if (child instanceof EditBox field && field.canConsumeInput()) return false;
        }
        if (typingInRecipeBook(view.screen)) return false;
        //? if >=26.3
        // Здесь книга рецептов — виджет, и клавиша доходит до окна раньше неё.
        if (view.screen.isInputCaptured()) return false;
        //? end
        return HvoyaMod.instance().containerKey(view, pressed);
    }

    /** До 1.21.2 миксин окна может получить клавишу раньше книги рецептов. */
    private static boolean typingInRecipeBook(AbstractContainerScreen<?> screen) {
        //? if <1.21.2
        if (screen instanceof RecipeUpdateListener listener) {
            var book = listener.getRecipeBookComponent();
            EditBox search = ((RecipeBookAccessor) book).__MOD_ID__$search();
            return book.isVisible() && search != null && search.canConsumeInput();
        }
        //? end
        return false;
    }

    public static void drawn(View view, __GRAPHICS__ graphics, int mouseX, int mouseY) {
        if (view == null) return;
        view.mouseX = mouseX;
        view.mouseY = mouseY;
        HvoyaMod.instance().containerDraw(view, Draw.overItems(graphics));
    }

    public static void closed(View view) {
        if (view != null) HvoyaMod.instance().containerClosed(view);
    }
}
