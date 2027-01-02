package studio.hvoya.lyra;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import studio.hvoya.core.Config;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.lyra.logic.Client;
import studio.hvoya.lyra.logic.DataDir;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.Result;
import studio.hvoya.lyra.screen.LyraSettingsScreen;
import studio.hvoya.lyra.screen.PlayerScreen;
import studio.hvoya.lyra.screen.Session;

public class LyraMod extends HvoyaMod {
    /** Фирменный бирюзовый Lyra. */
    public static final int ACCENT = 0xFF2EE6C5;
    /** Версия Lyra, с которой появился пульт. */
    public static final String LYRA_VERSION = "0.1.8";

    private static LyraMod instance;

    private LyraConfig config;
    private Client client;
    private Model model;
    private Textures textures;
    private Covers covers;
    private MiniPlayer mini;
    private Session session;
    private net.minecraft.client.KeyMapping openKey;

    /** Для миксинов; до init — null. */
    public static LyraMod instance() {
        return instance;
    }

    @Override
    protected void init() {
        config = Config.load("hvoya_lyra", LyraConfig.class);
        config.clean();
        client = new Client(DataDir.find(System.getProperty("hvoya.lyra.dir"), System.getProperty("os.name"),
                System::getenv, System.getProperty("user.home")), "Hvoya Lyra 1.0.0", 3000, 5000);
        model = new Model(client, () -> System.nanoTime() / 1_000_000);
        textures = new Textures();
        covers = new Covers(model, textures);
        mini = new MiniPlayer(this);
        session = new Session();

        openKey = key("open", GLFW.GLFW_KEY_F8, mc -> openPlayer());
        key("toggle", GLFW.GLFW_KEY_UNKNOWN, mc -> {
            if (!ready()) return;
            boolean playing = model.state().playing();
            model.toggle(this::report);
            note(playing ? "paused" : "playing");
        });
        key("next", GLFW.GLFW_KEY_UNKNOWN, mc -> {
            if (!ready()) return;
            command("next");
            note("next");
        });
        key("previous", GLFW.GLFW_KEY_UNKNOWN, mc -> {
            if (!ready()) return;
            command("previous");
            note("previous");
        });
        key("like", GLFW.GLFW_KEY_UNKNOWN, mc -> {
            if (!ready() || model.track() == null) return;
            if (!model.state().canLike()) {
                note("login");
                return;
            }
            like();
            note(model.track().liked() ? "liked" : "unliked");
        });
        key("volume_up", GLFW.GLFW_KEY_UNKNOWN, mc -> step(0.05));
        key("volume_down", GLFW.GLFW_KEY_UNKNOWN, mc -> step(-0.05));
        key("mini", GLFW.GLFW_KEY_UNKNOWN, mc -> {
            config.mini = !config.mini;
            save();
            note(config.mini ? "mini_on" : "mini_off");
        });
        instance = this;
        client.start();
    }

    private boolean ready() {
        model.pump();
        if (model.connected()) return true;
        note("offline");
        return false;
    }

    private void step(double by) {
        if (!ready() || !model.has("volume")) return;
        double value = Math.max(0, Math.min(1, model.volume() + by));
        model.volume(value, this::report);
        say(Component.translatable("lyra.note.volume", Math.round(value * 100)));
    }

    private static void note(String key) {
        say(Component.translatable("lyra.note." + key));
    }

    public void like() {
        if (model.state().canLike() && model.has("like")) model.rate("LIKE", this::report);
    }

    /** Команда без полей. */
    public void command(String name) {
        model.request(name, null, this::report);
    }

    /** Отказ Lyra: в открытом плеере — плашкой, иначе строкой над хотбаром. */
    public void report(Result result) {
        if (result.ok()) return;
        Component text = problem(result);
        //? if >=26.2
        if (Minecraft.getInstance().gui.screen() instanceof PlayerScreen screen) screen.toast(text);
        //? else
        if (Minecraft.getInstance().screen instanceof PlayerScreen screen) screen.toast(text);
        //? end
        else say(text);
    }

    public static Component problem(Result result) {
        if (!result.message().isEmpty()) return Component.literal(result.message());
        String code = switch (result.error()) {
            case "bad_request", "unknown", "not_found", "offline", "login", "busy", "timeout" -> result.error();
            default -> "failed";
        };
        return Component.translatable("lyra.error." + code);
    }

    public void openPlayer() {
        open(new PlayerScreen(this, null));
    }

    public LyraConfig config() {
        return config;
    }

    public void save() {
        Config.save("hvoya_lyra", config);
    }

    public void resetSettings() {
        config = new LyraConfig();
        save();
    }

    public Model model() {
        return model;
    }

    public Textures textures() {
        return textures;
    }

    public Covers covers() {
        return covers;
    }

    public MiniPlayer mini() {
        return mini;
    }

    public Session session() {
        return session;
    }

    public net.minecraft.client.KeyMapping openKey() {
        return openKey;
    }

    @Override
    protected void tick(Minecraft mc) {
        model.pump();
        mini.tick(mc);
        textures.trim();
    }

    @Override
    protected Screen settingsScreen(Screen parent) {
        return new LyraSettingsScreen(this, parent);
    }

    static boolean hudHidden(Minecraft client) {
        //? if >=26.2
        return client.gui.hud.isHidden();
        //? else
        return client.options.hideGui;
        //? end
    }

    // Вызываются миксинами.

    public void drawHud(__GRAPHICS__ graphics) {
        model.pump();
        mini.hud(graphics);
    }

    public void drawOverScreen(__GRAPHICS__ graphics, Screen screen, int mouseX, int mouseY) {
        mini.overScreen(graphics, screen, mouseX, mouseY);
    }

    public boolean mousePressed(double x, double y, int button) {
        return mini.click(x, y, button);
    }

    /** Игра закрывается. */
    public void shutdown() {
        client.stop();
        covers.close();
        textures.clear();
    }

    //? if >=26.3
    /** С 26.3 кнопки мыши нумерует SDL; здесь — обратно в счёт GLFW: 0 — левая, 1 — правая, 2 — средняя. */
    public static int mouseButton(int button) {
        return button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT ? 0
                : button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT ? 1
                : button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE ? 2 : button - 1;
    }
    //? end
}
