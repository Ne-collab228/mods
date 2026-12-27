package studio.hvoya.core;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/** Открытое окно с ячейками. Один и тот же объект, пока окно открыто. */
public interface ContainerView {
    AbstractContainerScreen<?> screen();

    /** Левый край окна; координаты ячейки на экране — left() + slot.x. */
    int left();

    int top();

    int width();

    /** Ячейка под мышью или null. */
    Slot hoveredSlot();

    int mouseX();

    int mouseY();

    /** Добавляет кнопку или другой виджет на экран. */
    void add(AbstractWidget widget);
}
