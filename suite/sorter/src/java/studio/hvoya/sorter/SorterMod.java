package studio.hvoya.sorter;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;
import studio.hvoya.core.Config;
import studio.hvoya.core.ContainerView;
import studio.hvoya.core.Draw;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.core.SettingsScreen;
import studio.hvoya.sorter.plan.SortOrder;

public class SorterMod extends HvoyaMod {
    private static final String ID = "hvoya_sorter";
    private static final int BUTTON = 11;

    private SorterConfig config;
    private Sorting sorting;
    private KeyMapping sortKey;
    private KeyMapping depositKey;
    private KeyMapping lockKey;

    private Button sortChest;
    private Button deposit;
    private Button sortPlayer;

    @Override
    protected void init() {
        config = Config.load(ID, SorterConfig.class);
        config.clean();
        sorting = new Sorting(config);
        sortKey = key("sort", GLFW.GLFW_KEY_SEMICOLON);
        depositKey = key("deposit", GLFW.GLFW_KEY_APOSTROPHE);
        lockKey = key("lock", GLFW.GLFW_KEY_COMMA);
        key("settings", GLFW.GLFW_KEY_F10, client -> open(settingsScreen(null)));
    }

    @Override
    protected void tick(Minecraft client) {
        Origin.tick(client);
        sorting.tick();
    }

    @Override
    protected void disconnect() {
        sorting.cancel();
        Origin.GATE.clear();
    }

    @Override
    protected Screen settingsScreen(Screen parent) {
        SettingsScreen screen = new SettingsScreen(Component.translatable("screen.hvoya_sorter.settings"), parent,
                () -> Config.save(ID, config));
        screen.choice(Component.translatable("option.hvoya_sorter.order"), List.of(SortOrder.values()),
                () -> config.order, value -> config.order = value,
                value -> Component.translatable("order.hvoya_sorter." + value.name().toLowerCase(java.util.Locale.ROOT)));
        screen.toggle(Component.translatable("option.hvoya_sorter.buttons"), () -> config.showButtons, value -> config.showButtons = value);
        screen.toggle(Component.translatable("option.hvoya_sorter.hotbar"), () -> config.depositHotbar, value -> config.depositHotbar = value);
        screen.toggle(Component.translatable("option.hvoya_sorter.named"), () -> config.namedContainers,
                value -> config.namedContainers = value);
        screen.choice(Component.translatable("option.hvoya_sorter.speed"), List.of(SorterConfig.Speed.values()),
                () -> config.speed, value -> config.speed = value,
                value -> Component.translatable("speed.hvoya_sorter." + value.name().toLowerCase(java.util.Locale.ROOT)));
        screen.note(Component.translatable("screen.hvoya_sorter.named_help"));
        screen.note(Component.translatable("screen.hvoya_sorter.lock_help", lockKey.getTranslatedKeyMessage()));
        return screen;
    }

    @Override
    protected void containerOpened(ContainerView view) {
        sortChest = deposit = sortPlayer = null;
        AbstractContainerMenu menu = view.screen().getMenu();
        if (menu.getClass() != InventoryMenu.class) judge(view);
        if (!config.showButtons || !Storage.isSupported(menu) || !safe(menu)) return;
        if (Storage.isChest(menu)) {
            sortChest = button(view, "⇅", "button.hvoya_sorter.sort_chest",
                    () -> sorting.sort(view.screen(), menu, true));
            deposit = button(view, "↓", "button.hvoya_sorter.deposit",
                    () -> sorting.deposit(view.screen(), menu));
        }
        sortPlayer = button(view, "⇅", "button.hvoya_sorter.sort_player",
                () -> sorting.sort(view.screen(), menu, false));
        place(view);
    }

    /** Серверное окно открылось: настоящее это хранилище или меню сервера. */
    private void judge(ContainerView view) {
        AbstractContainerMenu menu = view.screen().getMenu();
        LocalPlayer player = Minecraft.getInstance().player;
        String title = view.screen().getTitle().getContents() instanceof TranslatableContents text
                ? text.getKey() : null;
        Origin.GATE.open(menu, menu.getClass() == ShulkerBoxMenu.class, menu.slots.size() - 36, title,
                player != null && player.isPassenger(), config.namedContainers, Origin.now());
    }

    /**
     * Можно ли щёлкать в этом окне. В чужом меню не трогаем ничего, даже инвентарь:
     * щелчок по своей вещи в окне скупщика её продаст.
     */
    private static boolean safe(AbstractContainerMenu menu) {
        return menu.getClass() == InventoryMenu.class || Origin.GATE.trusts(menu);
    }

    private static Button button(ContainerView view, String text, String tooltip, Runnable action) {
        Button button = Button.builder(Component.literal(text), b -> action.run())
                .bounds(0, 0, BUTTON, BUTTON)
                .tooltip(Tooltip.create(Component.translatable(tooltip)))
                .build();
        view.add(button);
        return button;
    }

    /** Кнопки у правого края: над сундуком и над инвентарём. Окно сдвигается (книга рецептов), поэтому каждый кадр. */
    private void place(ContainerView view) {
        if (sortPlayer == null) return;
        int right = view.left() + view.width() - 7;
        put(sortChest, right - BUTTON, view.top() + 4);
        put(deposit, right - BUTTON * 2 - 2, view.top() + 4);
        put(sortPlayer, right - BUTTON, view.top() + playerTop(view.screen().getMenu()) - BUTTON - 2);
    }

    private void put(Button button, int x, int y) {
        if (button == null) return;
        button.setX(x);
        button.setY(y);
    }

    /** Верх инвентаря игрока внутри окна. */
    private static int playerTop(AbstractContainerMenu menu) {
        List<Slot> slots = Storage.player(menu, false);
        return slots.isEmpty() ? 0 : slots.get(0).y;
    }

    @Override
    protected boolean containerKey(ContainerView view, Predicate<KeyMapping> pressed) {
        AbstractContainerMenu menu = view.screen().getMenu();
        if (view.screen() instanceof CreativeModeInventoryScreen
                && (pressed.test(sortKey) || pressed.test(depositKey))) {
            say(Component.translatable("message.hvoya_sorter.no_creative"));
            return true;
        }
        if (!Storage.isSupported(menu)) return false;
        Slot hovered = view.hoveredSlot();
        if ((pressed.test(sortKey) || pressed.test(depositKey)) && !safe(menu)) {
            say(Component.translatable("message.hvoya_sorter.not_storage"));
            return true;
        }
        if (pressed.test(sortKey)) {
            // Что сортировать, решает мышь: ячейка под ней, а мимо ячеек — выше или ниже инвентаря.
            boolean chest = Storage.isChest(menu) && (hovered != null ? !Storage.isPlayerSlot(hovered)
                    : view.mouseY() < view.top() + playerTop(menu) - BUTTON);
            sorting.sort(view.screen(), menu, chest);
            return true;
        }
        if (pressed.test(depositKey) && Storage.isChest(menu)) {
            sorting.deposit(view.screen(), menu);
            return true;
        }
        if (pressed.test(lockKey) && hovered != null && Storage.isPlayerSlot(hovered) && !sorting.isBusy()) {
            if (!config.locked.remove(hovered.getContainerSlot())) config.locked.add(hovered.getContainerSlot());
            Config.save(ID, config);
            return true;
        }
        return false;
    }

    @Override
    protected void containerDraw(ContainerView view, Draw draw) {
        place(view);
        AbstractContainerMenu menu = view.screen().getMenu();
        if (!Storage.isSupported(menu)) return;
        for (Slot slot : menu.slots) {
            if (sorting.isLocked(slot)) lockMark(draw, view.left() + slot.x, view.top() + slot.y);
        }
    }

    /** Замочек в углу закреплённой ячейки. */
    private static void lockMark(Draw draw, int x, int y) {
        draw.fill(x - 1, y - 1, x + 5, y + 6, 0xC0000000);
        draw.fill(x + 1, y, x + 3, y + 1, 0xFFFFD84A);
        draw.fill(x, y + 1, x + 1, y + 2, 0xFFFFD84A);
        draw.fill(x + 3, y + 1, x + 4, y + 2, 0xFFFFD84A);
        draw.fill(x, y + 2, x + 4, y + 5, 0xFFFFD84A);
    }

    @Override
    protected void containerClosed(ContainerView view) {
        sorting.cancel();
        sortChest = deposit = sortPlayer = null;
    }
}
