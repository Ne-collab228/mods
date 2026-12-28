package studio.hvoya.core;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
//? if fabric
import net.fabricmc.loader.api.FabricLoader;
//? elif neoforge
import net.neoforged.fml.loading.FMLPaths;
//? else
import net.minecraftforge.fml.loading.FMLPaths;
//? end

/** Основа мода. Наследник переопределяет только то, что ему нужно. */
public abstract class HvoyaMod {
    // Заводится при первом обращении, а не при загрузке класса: NeoForge создаёт моды параллельно,
    // а список разделов у игры на это не рассчитан.
    //? if >=1.21.9
    private static KeyMapping.Category category;

    static KeyMapping.Category category() {
        if (category == null) {
            category = KeyMapping.Category.register(
                    //? if >=1.21.11
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("__MOD_ID__", "main"));
                    //? else
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("__MOD_ID__", "main"));
                    //? end
        }
        return category;
    }
    //? else
    static String category() {
        return "key.category.__MOD_ID__.main";
    }
    //? end

    private static HvoyaMod instance;

    private record Binding(KeyMapping key, Consumer<Minecraft> onPress) {
    }

    private final List<KeyMapping> keys = new ArrayList<>();
    private final List<Binding> bindings = new ArrayList<>();

    protected HvoyaMod() {
        instance = this;
    }

    static HvoyaMod instance() {
        return instance;
    }

    List<KeyMapping> keys() {
        return keys;
    }

    void runTick(Minecraft client) {
        for (Binding binding : bindings) {
            while (binding.key.consumeClick()) binding.onPress.accept(client);
        }
        tick(client);
    }

    /** Вызывается один раз при запуске, до первого тика: здесь читают настройки и заводят клавиши. */
    protected void init() {
    }

    protected void tick(Minecraft client) {
    }

    /** Рисование HUD: под полоской босса, таблицей и чатом. Не вызывается, когда интерфейс скрыт клавишей F1. */
    protected void hud(Draw draw) {
    }

    /** Игрок вышел из мира или с сервера. */
    protected void disconnect() {
    }

    /** Экран настроек для списка модов; null — кнопки настроек нет. */
    protected Screen settingsScreen(Screen parent) {
        return null;
    }

    /** Открыто окно с ячейками. Зовётся и после изменения размера окна: кнопки нужно добавить заново. */
    protected void containerOpened(ContainerView view) {
    }

    /**
     * Нажата клавиша или кнопка мыши в окне с ячейками, и она не занята текстовым полем.
     * pressed отвечает, какая это из наших клавиш. true — игра нажатие не получит.
     */
    protected boolean containerKey(ContainerView view, Predicate<KeyMapping> pressed) {
        return false;
    }

    /** Каждый кадр поверх предметов; координаты экранные. */
    protected void containerDraw(ContainerView view, Draw draw) {
    }

    /** Окно закрыто или заменено другим. Ячейки ещё заполнены. */
    protected void containerClosed(ContainerView view) {
    }

    /** Клавиша «key.__MOD_ID__.name» в разделе мода; code — из GLFW. */
    protected final KeyMapping key(String name, int glfwCode) {
        KeyMapping key = new KeyMapping("key.__MOD_ID__." + name,
                //? if >=26.3
                InputConstants.Type.KEYBOARD,
                //? else
                InputConstants.Type.KEYSYM,
                //? end
                Keys.fromGlfw(glfwCode), category());
        keys.add(key);
        return key;
    }

    /** То же, но на нажатие вне экранов отзывается сам. */
    protected final KeyMapping key(String name, int glfwCode, Consumer<Minecraft> onPress) {
        KeyMapping key = key(name, glfwCode);
        bindings.add(new Binding(key, onPress));
        return key;
    }

    /** Открывает экран; null — закрывает. */
    public static void open(Screen screen) {
        //? if >=26.2
        Minecraft.getInstance().gui.setScreen(screen);
        //? else
        Minecraft.getInstance().setScreen(screen);
        //? end
    }

    /** Строка над хотбаром. */
    public static void say(Component message) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        //? if >=26.1
        client.player.sendOverlayMessage(message);
        //? else
        client.player.displayClientMessage(message, true);
        //? end
    }

    /** Интерфейс скрыт клавишей F1. */
    static boolean hudHidden() {
        //? if >=26.2
        return Minecraft.getInstance().gui.hud.isHidden();
        //? else
        return Minecraft.getInstance().options.hideGui;
        //? end
    }

    public static Path configDir() {
        //? if fabric
        return FabricLoader.getInstance().getConfigDir();
        //? else
        return FMLPaths.CONFIGDIR.get();
        //? end
    }

    /** «мир|измерение»: имя папки мира или адрес сервера. */
    public static String worldId(Minecraft client) {
        String name = "?";
        if (client.getSingleplayerServer() != null) {
            name = client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                    .getFileName().toString();
        } else if (client.getCurrentServer() != null) {
            name = client.getCurrentServer().ip;
        }
        String dimension = "?";
        if (client.level != null) {
            //? if >=1.21.11
            dimension = client.level.dimension().identifier().toString();
            //? else
            dimension = client.level.dimension().location().toString();
            //? end
        }
        return name + "|" + dimension;
    }
}
