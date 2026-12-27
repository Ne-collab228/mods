package studio.hvoya.selftest.scenario;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import studio.hvoya.selftest.Game;

/** Вещи на стороне сервера: выдать, прочитать, посчитать. */
final class Items {
    private Items() {
    }

    /** Содержимое ячейки: предмет и количество. */
    record Stack(Item item, int count) {
        static Stack of(ItemStack stack) {
            return stack.isEmpty() ? new Stack(null, 0) : new Stack(stack.getItem(), stack.getCount());
        }

        boolean empty() {
            return item == null;
        }

        @Override
        public String toString() {
            return empty() ? "-" : BuiltInRegistries.ITEM.getKey(item).getPath() + "×" + count;
        }
    }

    static void give(Game game, int slot, Item item, int count) {
        game.onServer(server -> {
            Game.player(server).getInventory().setItem(slot, new ItemStack(item, count));
            Game.player(server).inventoryMenu.broadcastChanges();
        });
    }

    static void put(Game game, BlockPos pos, int slot, Item item, int count) {
        game.onServer(server -> {
            Container box = (Container) Game.overworld(server).getBlockEntity(pos);
            box.setItem(slot, new ItemStack(item, count));
            box.setChanged();
        });
    }

    /** 36 ячеек инвентаря: 0–8 хотбар. */
    static List<Stack> inventory(Game game) {
        return game.server(server -> {
            List<Stack> result = new ArrayList<>();
            Inventory inventory = Game.player(server).getInventory();
            for (int i = 0; i < 36; i++) result.add(Stack.of(inventory.getItem(i)));
            return result;
        });
    }

    /** Ячейки хранилища из открытого сейчас окна, в порядке самого окна. */
    static List<Stack> opened(Game game) {
        return game.server(Items::openedNow);
    }

    private static List<Stack> openedNow(MinecraftServer server) {
        List<Stack> result = new ArrayList<>();
        for (Slot slot : Game.player(server).containerMenu.slots) {
            if (!(slot.container instanceof Inventory)) result.add(Stack.of(slot.getItem()));
        }
        return result;
    }

    /** Всё вместе: инвентарь, хранилище и то, что на курсоре. */
    static Map<String, Integer> totals(List<Stack> inventory, List<Stack> chest) {
        Map<String, Integer> result = new TreeMap<>();
        for (List<Stack> part : List.of(inventory, chest)) {
            for (Stack stack : part) {
                if (!stack.empty()) {
                    result.merge(BuiltInRegistries.ITEM.getKey(stack.item()).toString(), stack.count(), Integer::sum);
                }
            }
        }
        return result;
    }

    /**
     * Что не так с порядком «по виду» в ячейках cells (номера в list): дыры, вид не на месте, лишние неполные
     * стопки. Пустая строка — всё в порядке.
     */
    static String disorder(List<Stack> list, List<Integer> cells) {
        boolean empty = false;
        int last = -1;
        Item partial = null;
        for (int cell : cells) {
            Stack stack = list.get(cell);
            if (stack.empty()) {
                empty = true;
                continue;
            }
            if (empty) return "дыра перед ячейкой " + cell;
            int id = BuiltInRegistries.ITEM.getId(stack.item());
            if (id < last) return "в ячейке " + cell + " вид идёт не по порядку: " + stack;
            last = id;
            if (stack.item() == partial) return "стопки не сложены: ячейка " + cell + " после неполной";
            partial = stack.count() < new ItemStack(stack.item()).getMaxStackSize() ? stack.item() : null;
        }
        return "";
    }

    static List<Integer> range(int from, int to) {
        List<Integer> result = new ArrayList<>();
        for (int i = from; i < to; i++) result.add(i);
        return result;
    }
}
