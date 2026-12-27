package studio.hvoya.sorter;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;

/** Какие ячейки открытого окна — простое хранилище. Печи, торговцев, наковальни и прочее не трогаем. */
final class Storage {
    private Storage() {
    }

    /** Сундук, бочка, эндер-сундук или шалкер. */
    static boolean isChest(AbstractContainerMenu menu) {
        // Только сами эти классы: у чужих наследников ячейки могут значить что угодно.
        return menu.getClass() == ChestMenu.class || menu.getClass() == ShulkerBoxMenu.class;
    }

    static boolean isSupported(AbstractContainerMenu menu) {
        return isChest(menu) || menu.getClass() == InventoryMenu.class;
    }

    static List<Slot> chest(AbstractContainerMenu menu) {
        List<Slot> result = new ArrayList<>();
        if (!isChest(menu)) return result;
        for (Slot slot : menu.slots) {
            if (!(slot.container instanceof Inventory)) result.add(slot);
        }
        return result;
    }

    /** Инвентарь игрока без брони и второй руки; хотбар — только если просят. */
    static List<Slot> player(AbstractContainerMenu menu, boolean hotbar) {
        List<Slot> result = new ArrayList<>();
        if (!isSupported(menu)) return result;
        for (Slot slot : menu.slots) {
            if (isPlayerSlot(slot) && (hotbar || slot.getContainerSlot() >= 9)) result.add(slot);
        }
        return result;
    }

    static boolean isPlayerSlot(Slot slot) {
        return slot.container instanceof Inventory && slot.getContainerSlot() >= 0 && slot.getContainerSlot() < 36;
    }
}
