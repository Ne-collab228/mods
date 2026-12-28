package studio.hvoya.selftest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import studio.hvoya.selftest.mixin.KeyboardInvoker;
import studio.hvoya.selftest.mixin.MouseInvoker;

/** Всё, что в разных версиях пишется по-разному. */
public final class Compat {
    private Compat() {
    }

    private static long window(Minecraft client) {
        //? if >=1.21.9
        return client.getWindow().handle();
        //? else
        return client.getWindow().getWindow();
        //? end
    }

    /** action: 1 — нажали, 0 — отпустили. */
    static void key(Minecraft client, int key, int scancode, int action) {
        KeyboardInvoker keyboard = (KeyboardInvoker) client.keyboardHandler;
        //? if >=1.21.9
        keyboard.hvoyaSelftest$key(window(client), action, new net.minecraft.client.input.KeyEvent(key, scancode, 0));
        //? else
        keyboard.hvoyaSelftest$key(window(client), key, scancode, action, 0);
        //? end
    }

    static void type(Minecraft client, int codepoint) {
        KeyboardInvoker keyboard = (KeyboardInvoker) client.keyboardHandler;
        //? if >=1.21.9
        keyboard.hvoyaSelftest$char(window(client), new net.minecraft.client.input.CharacterEvent(codepoint, 0));
        //? else
        keyboard.hvoyaSelftest$char(window(client), codepoint, 0);
        //? end
    }

    /**
     * То, что делает F3+B. Подделать удержанную F3 нельзя (игра спрашивает саму клавиатуру),
     * поэтому переключаем хитбоксы напрямую.
     */
    static void toggleHitboxes(Minecraft client) {
        //? if >=1.21.9
        client.debugEntries.toggleStatus(net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES);
        //? else
        var dispatcher = client.getEntityRenderDispatcher();
        dispatcher.setRenderHitBoxes(!dispatcher.shouldRenderHitBoxes());
        //? end
    }

    /** Ставит курсор; координаты — в единицах интерфейса. */
    static void mouse(Minecraft client, double x, double y) {
        MouseInvoker mouse = (MouseInvoker) client.mouseHandler;
        var window = client.getWindow();
        mouse.hvoyaSelftest$x(x * window.getScreenWidth() / window.getGuiScaledWidth());
        mouse.hvoyaSelftest$y(y * window.getScreenHeight() / window.getGuiScaledHeight());
    }

    static void button(Minecraft client, int button, int action) {
        MouseInvoker mouse = (MouseInvoker) client.mouseHandler;
        //? if >=1.21.9
        mouse.hvoyaSelftest$button(window(client), new net.minecraft.client.input.MouseButtonInfo(button, 0), action);
        //? else
        mouse.hvoyaSelftest$button(window(client), button, action, 0);
        //? end
    }

    static void screenshot(Minecraft client, String file) {
        //? if >=1.21.6
        Screenshot.grab(client.gameDirectory, file, client.getMainRenderTarget(), 1, message -> {});
        //? else
        Screenshot.grab(client.gameDirectory, file, client.getMainRenderTarget(), message -> {});
        //? end
    }

    /** Команды, после которых мир стоит на месте: ни времени, ни роста, ни мобов. */
    static String[] calmRules() {
        //? if >=1.21.11
        return new String[] {"gamerule advance_time false", "gamerule random_tick_speed 0", "gamerule spawn_mobs false",
                "gamerule advance_weather false", "gamerule fall_damage false",
                "gamerule send_command_feedback false"};
        //? else
        return new String[] {"gamerule doDaylightCycle false", "gamerule randomTickSpeed 0",
                "gamerule doMobSpawning false", "gamerule doWeatherCycle false",
                "gamerule fallDamage false", "gamerule sendCommandFeedback false"};
        //? end
    }

    /** Переименованная на наковальне вещь для «item replace». */
    public static String renamed(String item, String name) {
        //? if >=1.21.5
        return item + "[custom_name=\"" + name + "\"]";
        //? elif >=1.20.5
        return item + "[custom_name='\"" + name + "\"']";
        //? else
        return item + "{display:{Name:'\"" + name + "\"'}}";
        //? end
    }

    public static String book(String enchantment, int level) {
        //? if >=1.21.5
        return "enchanted_book[stored_enchantments={\"minecraft:" + enchantment + "\":" + level + "}]";
        //? elif >=1.20.5
        return "enchanted_book[stored_enchantments={levels:{\"minecraft:" + enchantment + "\":" + level + "}}]";
        //? else
        return "enchanted_book{StoredEnchantments:[{id:\"minecraft:" + enchantment + "\",lvl:" + level + "s}]}";
        //? end
    }

    public static String potion(String potion) {
        //? if >=1.20.5
        return "potion[potion_contents={potion:\"minecraft:" + potion + "\"}]";
        //? else
        return "potion{Potion:\"minecraft:" + potion + "\"}";
        //? end
    }

    /** HUD и Farmer для 26.x не выпускаются. */
    public static boolean allFourMods() {
        //? if >=26.1
        return false;
        //? else
        return true;
        //? end
    }

    /** Имя правила игры: с 1.21.11 они записываются иначе. */
    static String rule(String before, String now) {
        //? if >=1.21.11
        return now;
        //? else
        return before;
        //? end
    }

    /** Замок на сундуке для «data merge»: открыть пустой рукой нельзя. */
    static String lock() {
        //? if >=1.21.2
        return "{lock:{items:\"minecraft:nether_star\"}}";
        //? else
        return "{Lock:\"secret\"}";
        //? end
    }

    /** Назначает «Ctrl+X»; false — у клавиш этого загрузчика модификаторов нет (Fabric). */
    static boolean bindCtrlX(net.minecraft.client.KeyMapping key) {
        //? if fabric
        return false;
        //? else
        return ctrlX(key);
        //? end
    }

    static void resetKey(net.minecraft.client.KeyMapping key) {
        //? if neoforge
        key.setKeyModifierAndCode(net.neoforged.neoforge.client.settings.KeyModifier.NONE, key.getDefaultKey());
        //? elif forge
        key.setKeyModifierAndCode(net.minecraftforge.client.settings.KeyModifier.NONE, key.getDefaultKey());
        //? else
        key.setKey(key.getDefaultKey());
        //? end
    }

    //? if neoforge
    private static boolean ctrlX(net.minecraft.client.KeyMapping key) {
        key.setKeyModifierAndCode(net.neoforged.neoforge.client.settings.KeyModifier.CONTROL,
                com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.x"));
        net.minecraft.client.KeyMapping.resetMapping();
        return true;
    }
    //? end

    //? if forge
    private static boolean ctrlX(net.minecraft.client.KeyMapping key) {
        key.setKeyModifierAndCode(net.minecraftforge.client.settings.KeyModifier.CONTROL,
                com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.x"));
        net.minecraft.client.KeyMapping.resetMapping();
        return true;
    }
    //? end

    static String chestBoatId() {
        //? if >=1.21.2
        return "oak_chest_boat";
        //? else
        return "chest_boat";
        //? end
    }
}
