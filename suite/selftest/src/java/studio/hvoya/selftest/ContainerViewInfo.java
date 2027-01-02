package studio.hvoya.selftest;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Открытое окно с ячейками: куда вести мышь. */
public final class ContainerViewInfo {
    private final Game game;

    ContainerViewInfo(Game game) {
        this.game = game;
    }

    /** Наводит на ячейку: player — инвентаря игрока (0–8 хотбар), иначе хранилища; index — номер внутри. */
    public void hover(boolean player, int index) {
        double[] at = game.client(c -> {
            var view = SelfTestMod.view();
            if (!(Compat.screen(c) instanceof AbstractContainerScreen<?> screen) || view == null || view.screen() != screen) {
                throw new AssertionError("окно с ячейками не открыто");
            }
            for (Slot slot : screen.getMenu().slots) {
                if (slot.container instanceof Inventory == player && slot.getContainerSlot() == index) {
                    return new double[] {view.left() + slot.x + 8, view.top() + slot.y + 8};
                }
            }
            throw new AssertionError("нет ячейки " + index);
        });
        game.move(at[0], at[1]);
    }
}
