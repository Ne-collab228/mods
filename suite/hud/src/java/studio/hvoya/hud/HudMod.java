package studio.hvoya.hud;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
//? if >=1.20.2
import net.minecraft.world.scores.DisplaySlot;
//? end
import net.minecraft.world.scores.Objective;
import org.lwjgl.glfw.GLFW;
import studio.hvoya.core.Config;
import studio.hvoya.core.Draw;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.hud.logic.DayClock;
import studio.hvoya.hud.logic.Layout;
import studio.hvoya.hud.logic.WarnBook;
import studio.hvoya.hud.logic.Wear;
import studio.hvoya.hud.screen.HudSettingsScreen;
import studio.hvoya.hud.screen.PositionScreen;

public class HudMod extends HvoyaMod {
    /** Клавиши по умолчанию. */
    private static final int KEY_SETTINGS = GLFW.GLFW_KEY_F9;
    private static final int KEY_TOGGLE = GLFW.GLFW_KEY_F7;

    private HudConfig config;
    /** О каких вещах уже предупредили. */
    private final WarnBook warned = new WarnBook();
    private final DayClock clock = new DayClock();
    private ClientLevel level;

    @Override
    protected void init() {
        config = Config.load("hvoya_hud", HudConfig.class);
        config.clean();
        key("settings", KEY_SETTINGS, client -> open(settingsScreen(null)));
        key("toggle", KEY_TOGGLE, client -> {
            config.visible = !config.visible;
            save();
            say(Component.translatable(config.visible
                    ? "message.hvoya_hud.shown" : "message.hvoya_hud.hidden"));
        });
    }

    public HudConfig config() {
        return config;
    }

    public void save() {
        Config.save("hvoya_hud", config);
    }

    public DayClock clock() {
        return clock;
    }

    /** Всё к начальному виду. Счётчик урожая — не настройка, его это не трогает. */
    public void resetSettings() {
        config = new HudConfig();
        save();
    }

    @Override
    protected void tick(Minecraft client) {
        if (client.level != level) {
            level = client.level;
            clock.reset();
        }
        if (level != null) clock.tick(level.getDayTime(), level.getGameTime());
        Harvest.tick(client);
        warn(client);
    }

    @Override
    protected void hud(Draw draw) {
        Minecraft client = Minecraft.getInstance();
        if (!config.visible || client.player == null || debugOpen(client) || playerListShown(client)
                || client.screen instanceof PositionScreen) {
            return;
        }
        List<HudView.Panel> panels = HudView.panels(client, config, clock, false);
        List<Layout.Rect> rects = HudView.layout(panels, config, draw.width(), draw.height());
        Layout.Rect chat = client.screen instanceof ChatScreen ? chatArea(client, draw.height()) : null;
        for (int i = 0; i < panels.size(); i++) {
            // Открытый чат важнее: что на него наезжает, на это время убираем.
            if (chat != null && Layout.overlap(chat, rects.get(i))) continue;
            HudView.draw(draw, config, panels.get(i), rects.get(i));
        }
    }

    /** Место открытого чата вместе со строкой ввода. */
    private static Layout.Rect chatArea(Minecraft client, int screenH) {
        int width = ChatComponent.getWidth(client.options.chatWidth().get()) + 12;
        int height = (int) Math.ceil(ChatComponent.getHeight(client.options.chatHeightFocused().get())
                * client.options.chatScale().get());
        return new Layout.Rect(0, screenH - 40 - height, width, height + 40);
    }

    /** То же условие, по которому игра сама показывает список игроков по Tab. */
    private static boolean playerListShown(Minecraft client) {
        return client.options.keyPlayerList.isDown() && (!client.isLocalServer()
                || client.player.connection.getListedOnlinePlayers().size() > 1 || listObjective(client) != null);
    }

    private static Objective listObjective(Minecraft client) {
//? if <1.20.2
        return client.level.getScoreboard().getDisplayObjective(0);
//? else
        return client.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST);
//? end
    }

    @Override
    protected void disconnect() {
        Harvest.reset();
        warned.clear();
        clock.reset();
        HudView.WIDTHS.reset();
    }

    @Override
    protected Screen settingsScreen(Screen parent) {
        return new HudSettingsScreen(this, parent);
    }

    private static boolean debugOpen(Minecraft client) {
// С 1.21.9 showDebugScreen() отвечает «да» и без F3, если что-то из отладки закреплено на экране.
//? if <1.20.2
        return client.options.renderDebug;
//? elif <1.21.9
        return client.getDebugOverlay().showDebugScreen();
//? elif <1.21.11
        return client.debugEntries.isF3Visible();
//? else
        return client.debugEntries.isOverlayVisible();
//? end
    }

    private void warn(Minecraft client) {
        // Пока HUD спрятан, молчим и ничего не отмечаем: предупредим, когда покажут.
        if (client.player == null || !config.visible || !config.warning || !config.durability) return;
        Set<String> healthy = new HashSet<>();
        Set<String> low = new HashSet<>();
        Inventory inventory = client.player.getInventory();
        for (int i = 0; i <= inventory.getContainerSize(); i++) {
            ItemStack stack = i < inventory.getContainerSize()
                    ? inventory.getItem(i) : client.player.containerMenu.getCarried();
            if (stack.isDamageableItem()) (isLow(stack) ? low : healthy).add(kind(stack));
        }
        for (EquipmentSlot slot : HudView.SLOTS) {
            ItemStack stack = client.player.getItemBySlot(slot);
            if (!stack.isDamageableItem() || !isLow(stack)) continue;
            low.add(kind(stack));
            if (warned.warn(kind(stack), stack.getDamageValue())) {
                say(Component.translatable("message.hvoya_hud.low", stack.getHoverName(),
                        Wear.left(stack.getMaxDamage(), stack.getDamageValue())));
            }
        }
        warned.repaired(healthy, low);
    }

    private boolean isLow(ItemStack stack) {
        return Wear.isLow(stack.getMaxDamage(), stack.getDamageValue(), config.threshold);
    }

    private static String kind(ItemStack stack) {
        return stack.getItem() + "|" + stack.getHoverName().getString();
    }
}
