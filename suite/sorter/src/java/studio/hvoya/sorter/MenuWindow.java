package studio.hvoya.sorter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import studio.hvoya.core.ItemHelper;
import studio.hvoya.sorter.plan.Cells;
import studio.hvoya.sorter.plan.ClickRunner;
import studio.hvoya.sorter.plan.Kind;
//? if >=26.1
import net.minecraft.world.inventory.ContainerInput;
//? else
import net.minecraft.world.inventory.ClickType;
//? end

/** Часть открытого окна: читает ячейки и щёлкает по ним так же, как это делает мышь. */
class MenuWindow implements ClickRunner.Window {
    private final Minecraft client = Minecraft.getInstance();
    private final AbstractContainerMenu menu;
    private final List<Slot> slots;
    private final BooleanSupplier open;
    /** Образцы встреченных предметов; номер в списке — это вид. */
    private final List<ItemStack> samples = new ArrayList<>();
    private final List<Kind> kinds = new ArrayList<>();

    MenuWindow(AbstractContainerMenu menu, List<Slot> slots, BooleanSupplier open) {
        this.menu = menu;
        this.slots = slots;
        this.open = open;
    }

    /** Вид предмета: тот же предмет с теми же компонентами (до 1.20.5 — с тем же NBT). */
    int kindOf(ItemStack stack) {
        if (stack.isEmpty()) return Cells.EMPTY;
        for (int i = 0; i < samples.size(); i++) {
            if (ItemHelper.same(samples.get(i), stack)) return i;
        }
        samples.add(stack.copy());
        int max = stack.getMaxStackSize();
        // Предел у всех ячеек хранилища общий.
        if (!slots.isEmpty()) max = Math.min(max, slots.get(0).getMaxStackSize(stack));
        kinds.add(new Kind(BuiltInRegistries.ITEM.getId(stack.getItem()), stack.getHoverName().getString(), max));
        return samples.size() - 1;
    }

    @Override
    public boolean valid() {
        return open.getAsBoolean() && client.player != null && client.gameMode != null
                && client.player.containerMenu == menu;
    }

    @Override
    public Cells read() {
        int[] kind = new int[slots.size()];
        int[] count = new int[slots.size()];
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = slots.get(i).getItem();
            kind[i] = kindOf(stack);
            count[i] = stack.getCount();
        }
        ItemStack carried = menu.getCarried();
        // Сундук может не принимать часть предметов (шалкер — другие шалкеры): спрашиваем саму ячейку.
        return new Cells(kinds, kind, count, (cell, what) -> slots.get(cell).mayPlace(samples.get(what)))
                .held(kindOf(carried), carried.getCount());
    }

    @Override
    public int playerClicks() {
        return Origin.playerClicks();
    }

    @Override
    public boolean mouseHeld() {
        //? if >=26.3
        // Здесь игра на SDL: кнопки 1–3 — младшие биты состояния мыши.
        return (org.lwjgl.sdl.SDLMouse.SDL_GetMouseState((java.nio.FloatBuffer) null, null) & 7) != 0;
        //? else
        //? if >=1.21.9
        long window = client.getWindow().handle();
        //? else
        long window = client.getWindow().getWindow();
        //? end
        for (int button = 0; button <= 2; button++) {
            if (org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, button) == org.lwjgl.glfw.GLFW.GLFW_PRESS) return true;
        }
        return false;
        //? end
    }

    @Override
    public void leftClick(int cell) {
        //? if >=26.1
        click(cell, ContainerInput.PICKUP);
        //? else
        click(cell, ClickType.PICKUP);
        //? end
    }

    @Override
    public void shiftClick(int cell) {
        //? if >=26.1
        click(cell, ContainerInput.QUICK_MOVE);
        //? else
        click(cell, ClickType.QUICK_MOVE);
        //? end
    }

    //? if >=26.1
    private void click(int cell, ContainerInput type) {
        Origin.click(() -> client.gameMode.handleContainerInput(
                menu.containerId, slots.get(cell).index, 0, type, client.player));
    }
    //? else
    private void click(int cell, ClickType type) {
        Origin.click(() -> client.gameMode.handleInventoryMouseClick(
                menu.containerId, slots.get(cell).index, 0, type, client.player));
    }
    //? end
}
