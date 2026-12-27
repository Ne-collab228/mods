package studio.hvoya.sorter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.sorter.plan.Cells;
import studio.hvoya.sorter.plan.ClickRunner;
import studio.hvoya.sorter.plan.DepositPlanner;
import studio.hvoya.sorter.plan.SortPlanner;

/** Запускает сортировку и перенос и ведёт их по тикам. */
class Sorting {
    private final SorterConfig config;
    private ClickRunner runner;
    /** Окно, в котором идёт работа; после его закрытия щёлкать нельзя. */
    private Object screen;
    /** Просьба, отложенная до того, как дойдёт ответ на щелчок игрока. */
    private Runnable queued;
    private long queuedUntil;

    Sorting(SorterConfig config) {
        this.config = config;
    }

    boolean isBusy() {
        return runner != null && runner.clicking();
    }

    /** Сортирует сундук (chest) или инвентарь игрока. */
    void sort(Object openScreen, AbstractContainerMenu menu, boolean chest) {
        if (!ready(menu, () -> sort(openScreen, menu, chest))) return;
        List<Slot> part = chest ? Storage.chest(menu) : Storage.player(menu, false);
        if (part.isEmpty()) return;
        List<Slot> all = all(menu, part);
        MenuWindow window = window(openScreen, menu, all);
        Cells cells = window.read();
        boolean[] inPart = new boolean[all.size()];
        boolean[] pinned = new boolean[all.size()];
        for (int i = 0; i < all.size(); i++) {
            Slot slot = all.get(i);
            inPart[i] = part.contains(slot);
            // Щелчок мешком по вещи (и вещью по мешку) кладёт её внутрь, поэтому мешки остаются на месте.
            pinned[i] = !inPart[i] || isLocked(slot) || slot.getItem().getItem() instanceof BundleItem
                    || !slot.getItem().isEmpty() && !slot.mayPickup(Minecraft.getInstance().player);
        }
        List<SortPlanner.Move> plan = SortPlanner.plan(cells, pinned, config.order);
        if (plan.isEmpty()) return;
        start(openScreen, ClickRunner.sort(window, cells, inPart, ranks(all, part), plan,
                config.speed.moves, config.speed.delay, confirmTicks()));
    }

    /** Перекладывает из инвентаря в открытый сундук то, что в нём уже есть. */
    void deposit(Object openScreen, AbstractContainerMenu menu) {
        if (!Storage.isChest(menu) || !ready(menu, () -> deposit(openScreen, menu))) return;
        List<Slot> chest = Storage.chest(menu);
        List<Slot> player = Storage.player(menu, config.depositHotbar);
        if (chest.isEmpty() || player.isEmpty()) return;
        // Сначала сундук: тогда предел стопки берётся у его ячеек.
        List<Slot> all = all(menu, chest);
        MenuWindow window = window(openScreen, menu, all);
        Cells cells = window.read();

        int[] chestKind = new int[chest.size()];
        int[] chestCount = new int[chest.size()];
        boolean[] inChest = new boolean[all.size()];
        for (int i = 0; i < chest.size(); i++) {
            chestKind[i] = cells.kind(i);
            chestCount[i] = cells.count(i);
            inChest[i] = true;
        }
        int[] kinds = new int[player.size()];
        boolean[] skip = new boolean[player.size()];
        for (int i = 0; i < player.size(); i++) {
            kinds[i] = cells.kind(all.indexOf(player.get(i)));
            skip[i] = isLocked(player.get(i)) || !player.get(i).mayPickup(Minecraft.getInstance().player);
        }
        List<Integer> clicks = new ArrayList<>();
        Cells inside = new Cells(cells.kinds, chestKind, chestCount, cells::accepts);
        for (int i : DepositPlanner.plan(inside, kinds, skip)) clicks.add(all.indexOf(player.get(i)));
        if (clicks.isEmpty()) {
            HvoyaMod.say(Component.translatable("message.hvoya_sorter.nothing_to_deposit"));
            return;
        }
        start(openScreen, ClickRunner.shift(window, cells, inChest, ranks(all, chest), clicks,
                config.speed.moves, config.speed.delay, confirmTicks()));
    }

    /** Все простые ячейки окна, сначала part. */
    private static List<Slot> all(AbstractContainerMenu menu, List<Slot> part) {
        List<Slot> all = new ArrayList<>(part);
        for (Slot slot : Storage.chest(menu)) {
            if (!all.contains(slot)) all.add(slot);
        }
        for (Slot slot : Storage.player(menu, true)) {
            if (!all.contains(slot)) all.add(slot);
        }
        return all;
    }

    /**
     * Очерёдность ячеек для застрявшей вещи: где работали, потом инвентарь, потом общий сундук,
     * хотбар и в последнюю очередь закреплённые.
     */
    private int[] ranks(List<Slot> all, List<Slot> part) {
        return all.stream().mapToInt(slot -> {
            if (isLocked(slot)) return 4;
            if (part.contains(slot)) return 0;
            if (!Storage.isPlayerSlot(slot)) return 2;
            return slot.getContainerSlot() < 9 ? 3 : 1;
        }).toArray();
    }

    private MenuWindow window(Object openScreen, AbstractContainerMenu menu, List<Slot> slots) {
        // screen меняется при запуске и отмене: по нему видно, что окно ещё то же.
        return new MenuWindow(menu, slots, () -> screen == openScreen);
    }

    private void start(Object openScreen, ClickRunner next) {
        screen = openScreen;
        runner = next;
        tick();
    }

    /** Через сколько тиков ответ сервера на щелчок уже пришёл бы. */
    private static int confirmTicks() {
        Minecraft client = Minecraft.getInstance();
        PlayerInfo info = client.getConnection() == null || client.player == null ? null
                : client.getConnection().getPlayerInfo(client.player.getUUID());
        return (info == null ? 0 : Math.max(0, info.getLatency())) / 50 + 2;
    }

    /** Можно ли начинать сейчас; retry выполнится позже, если пока рано. */
    private boolean ready(AbstractContainerMenu menu, Runnable retry) {
        Minecraft client = Minecraft.getInstance();
        if (isBusy() || client.player == null || client.player.isSpectator()
                || client.player.containerMenu != menu) {
            return false;
        }
        // Только что щёлкнул сам: ждём ответа сервера, чтобы не принять его вещь за свою.
        if (Origin.clickedWithin(settleMillis())) {
            queued = retry;
            queuedUntil = Origin.now() + settleMillis() + 1000;
            return false;
        }
        queued = null;
        if (!menu.getCarried().isEmpty()) {
            HvoyaMod.say(Component.translatable("message.hvoya_sorter.cursor_busy"));
            return false;
        }
        return true;
    }

    private static long settleMillis() {
        return (confirmTicks() - 2) * 50L + 100;
    }

    boolean isLocked(Slot slot) {
        return Storage.isPlayerSlot(slot) && config.locked.contains(slot.getContainerSlot());
    }

    void tick() {
        if (queued != null) {
            if (!Origin.clickedWithin(settleMillis())) {
                Runnable next = queued;
                queued = null;
                next.run();
            } else if (Origin.now() > queuedUntil) {
                queued = null;
                HvoyaMod.say(Component.translatable("message.hvoya_sorter.wait"));
            }
        }
        if (runner == null) return;
        switch (runner.tick()) {
            case STOPPED -> say("message.hvoya_sorter.stopped");
            case NO_ROOM -> say("message.hvoya_sorter.no_room");
            case END -> runner = null;
            default -> {
            }
        }
    }

    private void say(String key) {
        if (screen != null) HvoyaMod.say(Component.translatable(key));
    }

    /** Окно закрыто или сменилось: бросаем начатое. Щёлкать здесь больше нельзя. */
    void cancel() {
        runner = null;
        screen = null;
        queued = null;
    }
}
