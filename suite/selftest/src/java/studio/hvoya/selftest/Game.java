package studio.hvoya.selftest;

import com.mojang.blaze3d.platform.InputConstants;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.lwjgl.glfw.GLFW;
import studio.hvoya.core.ContainerView;
import studio.hvoya.selftest.scenario.Scenarios;

/**
 * Управление игрой так, как это делает игрок: клавиши, мышь, кнопки и команды сервера. Тест идёт в своём
 * потоке строго по очереди с тиками клиента: пока он работает, клиент стоит и только выполняет поручения.
 */
public final class Game {
    public static final int ESCAPE = GLFW.GLFW_KEY_ESCAPE;
    private static final Runnable END_OF_TURN = () -> {};

    private final Minecraft client;
    private final String scenario;
    private final Report report;
    private final LinkedBlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<Boolean> turns = new LinkedBlockingQueue<>();
    private boolean busy;
    private volatile boolean finished;

    Game(Minecraft client, String scenario) {
        this.client = client;
        this.scenario = scenario;
        report = new Report(client.gameDirectory.toPath().resolve("selftest.txt"));
    }

    void launch() {
        report.note("сценарий " + scenario);
        Thread test = new Thread(this::run, "hvoya-selftest");
        test.setDaemon(true);
        test.start();
        Thread watchdog = new Thread(this::watch, "hvoya-selftest-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    void onTick() {
        if (busy || finished) return; // тик внутри загрузки мира, которую запустил сам тест
        busy = true;
        turns.add(true);
        try {
            for (Runnable task = tasks.take(); task != END_OF_TURN; task = tasks.take()) task.run();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        } finally {
            busy = false;
        }
    }

    private void run() {
        try {
            turns.take();
            Scenarios.run(scenario, this);
        } catch (Throwable e) {
            e.printStackTrace();
            report.error("тест прерван", e);
            try {
                screenshot("failure");
            } catch (Throwable ignored) {
                // снимок не важнее отчёта
            }
        }
        report.finish();
        // Закрываем игру обычным путём, как кнопка «Выйти».
        finished = true;
        tasks.add(client::stop);
        tasks.add(END_OF_TURN);
    }

    /** Своё ограничение по времени: от запуска игры, меньше, чем у play.py. */
    private void watch() {
        long limit = Long.parseLong(System.getenv().getOrDefault("HVOYA_TEST_TIMEOUT", "390")) * 1000;
        try {
            while (!finished) {
                if (ManagementFactory.getRuntimeMXBean().getUptime() > limit) {
                    report.check(false, "время вышло (" + limit / 1000 + " с) на шаге «" + report.step + "»");
                    report.finish();
                    tasks.add(client::stop);
                    tasks.add(END_OF_TURN);
                    client.execute(client::stop);
                    Thread.sleep(20_000);
                    Runtime.getRuntime().halt(1);
                }
                Thread.sleep(500);
            }
        } catch (InterruptedException ignored) {
            // игра закрывается
        }
    }

    // ---- отчёт

    public void check(boolean ok, String what) {
        report.check(ok, what);
    }

    public void note(String what) {
        report.note(what);
    }

    public void step(String what) {
        report.step = what;
        report.note(what);
    }

    /** Часть сценария: упавшая не мешает остальным. */
    public void part(String name, Runnable body) {
        step(name);
        try {
            body.run();
        } catch (Throwable e) {
            e.printStackTrace();
            report.error("часть «" + name + "» прервана", e);
            try {
                screenshot("failure-" + name.replaceAll("[^\\p{L}\\p{N}]+", "-"));
                closeScreen();
            } catch (Throwable ignored) {
                // дальше как получится
            }
        }
    }

    // ---- потоки и ожидание

    public void waitTick() {
        try {
            tasks.add(END_OF_TURN);
            turns.take();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    public void waitTicks(int count) {
        for (int i = 0; i < count; i++) waitTick();
    }

    public <T> T client(Function<Minecraft, T> action) {
        var result = new CompletableFuture<T>();
        tasks.add(() -> {
            try {
                result.complete(action.apply(client));
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return result.join();
    }

    public void onClient(Consumer<Minecraft> action) {
        client(c -> {
            action.accept(c);
            return null;
        });
    }

    public <T> T server(Function<MinecraftServer, T> action) {
        MinecraftServer server = client(Minecraft::getSingleplayerServer);
        return server.submit(() -> action.apply(server)).join();
    }

    public void onServer(Consumer<MinecraftServer> action) {
        server(s -> {
            action.accept(s);
            return null;
        });
    }

    public static ServerLevel overworld(MinecraftServer server) {
        return server.overworld();
    }

    public static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    /** Ждёт условия на клиенте не дольше seconds секунд; false — не дождались. */
    public boolean await(Predicate<Minecraft> condition, int seconds) {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (true) {
            if (client(condition::test)) return true;
            if (System.nanoTime() > end) return false;
            waitTick();
        }
    }

    public void waitFor(String what, Predicate<Minecraft> condition, int seconds) {
        if (!await(condition, seconds)) {
            throw new AssertionError("не дождались: " + what + "; открыт " + client(c -> describe(c)));
        }
    }

    private static String describe(Minecraft c) {
        if (screen(c) == null) return "мир без окон";
        return screen(c).getClass().getName() + " «" + screen(c).getTitle().getString() + "», виджеты "
                + widgets(c).stream().map(w -> w.getMessage().getString()).toList();
    }

    public void waitNoScreen() {
        waitFor("окно закрылось", c -> screen(c) == null, 30);
        waitTicks(2);
    }

    /** Ждёт, пока то, что читает state, не перестанет меняться quiet тиков подряд. */
    public <T> T settle(Supplier<T> state, int quiet, int limit) {
        T last = state.get();
        int same = 0;
        for (int i = 0; i < limit && same < quiet; i++) {
            waitTick();
            T now = state.get();
            same = now.equals(last) ? same + 1 : 0;
            last = now;
        }
        return last;
    }

    // ---- команды

    public void command(String command) {
        onServer(server -> {
            var source = server.createCommandSourceStack();
            var parsed = server.getCommands().getDispatcher().parse(command, source);
            if (parsed.getReader().canRead()) throw new AssertionError("команда не разобрана: " + command);
            // Не performPrefixedCommand: в 1.20.2 у него другая подпись, а jar общий на 1.20.2–1.20.4.
            try {
                server.getCommands().getDispatcher().execute(parsed);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                // Как из консоли: «некого убирать» и подобное — не ошибка теста.
                System.out.println("[SELFTEST] команда «" + command + "»: " + e.getMessage());
            }
        });
    }

    // ---- клавиши и мышь

    public boolean hasKey(String name) {
        return client(c -> mapping(c, name) != null);
    }

    private static KeyMapping mapping(Minecraft c, String name) {
        for (KeyMapping key : c.options.keyMappings) {
            if (key.getName().equals(name)) return key;
        }
        return null;
    }

    private static KeyMapping need(Minecraft c, String name) {
        KeyMapping key = mapping(c, name);
        if (key == null) throw new AssertionError("нет клавиши " + name);
        return key;
    }

    private KeyMapping need(String name) {
        KeyMapping key = client(c -> mapping(c, name));
        if (key == null) throw new AssertionError("нет клавиши " + name);
        return key;
    }

    /** Нажатие назначенной клавиши (name — «key.…»). */
    public void press(String name) {
        KeyMapping key = need(name);
        String saved = client(c -> key.saveString());
        InputConstants.Key bound = InputConstants.getKey(saved);
        if (bound.getType() == InputConstants.Type.MOUSE) {
            // «Использовать» и «ломать»: щелчок, как от мыши в захваченном окне.
            onClient(c -> KeyMapping.click(bound));
            waitTicks(3);
        } else {
            pressGame(bound.getValue());
        }
    }

    /** Нажатие клавиши по коду GLFW: проходит через обычную обработку клавиатуры. */
    public void pressCode(int code) {
        pressGame(Compat.gameKey(code));
    }

    /** То же по коду клавиши игры. */
    private void pressGame(int code) {
        onClient(c -> Compat.key(c, code, GLFW.GLFW_PRESS));
        onClient(c -> Compat.key(c, code, GLFW.GLFW_RELEASE));
        waitTicks(3);
    }

    /** Печатает как с клавиатуры: нажатие клавиши и следом буква. Только латиница и цифры. */
    public void type(String text) {
        TextSpy.typed = "";
        for (char letter : text.toCharArray()) {
            int code = Compat.gameKey(Character.toUpperCase(letter));
            onClient(c -> Compat.key(c, code, GLFW.GLFW_PRESS));
            onClient(c -> Compat.type(c, letter));
            onClient(c -> Compat.key(c, code, GLFW.GLFW_RELEASE));
            waitTicks(2);
        }
    }

    public static String typed() {
        return TextSpy.typed;
    }

    public void use() {
        press("key.use");
    }

    /** Два щелчка «использовать» подряд, не дожидаясь окна. */
    public void useTwice() {
        String saved = client(c -> need(c, "key.use").saveString());
        InputConstants.Key bound = InputConstants.getKey(saved);
        onClient(c -> KeyMapping.click(bound));
        waitTick();
        onClient(c -> KeyMapping.click(bound));
        waitTicks(3);
    }

    public static String rule(String before, String now) {
        return Compat.rule(before, now);
    }

    public static String lock() {
        return Compat.lock();
    }

    /** Назначает клавише «Ctrl+X»; false — загрузчик так не умеет. */
    public boolean bindCtrlX(String name) {
        return client(c -> Compat.bindCtrlX(need(c, name)));
    }

    /** Возвращает клавише назначение по умолчанию. */
    public void resetKey(String name) {
        onClient(c -> {
            KeyMapping key = need(c, name);
            Compat.resetKey(key);
            KeyMapping.resetMapping();
        });
    }

    /** Держит клавишу: нажатие, несколько повторов от клавиатуры и отпускание. */
    public void holdWithRepeats(String name, int repeats) {
        String saved = client(c -> need(c, name).saveString());
        int code = InputConstants.getKey(saved).getValue();
        onClient(c -> Compat.key(c, code, GLFW.GLFW_PRESS));
        for (int i = 0; i < repeats; i++) {
            waitTick();
            onClient(c -> Compat.key(c, code, GLFW.GLFW_REPEAT));
        }
        onClient(c -> Compat.key(c, code, GLFW.GLFW_RELEASE));
        waitTicks(3);
    }

    /** Два щелчка «использовать», которые игра разберёт в один тик: так бывает при подлагивании. */
    public void useTwiceAtOnce() {
        String saved = client(c -> need(c, "key.use").saveString());
        InputConstants.Key bound = InputConstants.getKey(saved);
        onClient(c -> {
            KeyMapping.click(bound);
            KeyMapping.click(bound);
        });
        waitTicks(3);
    }

    public static String chestBoatId() {
        return Compat.chestBoatId();
    }

    public void toggleHitboxes() {
        onClient(Compat::toggleHitboxes);
        waitTicks(10);
    }

    /** Нажать и отпустить клавишу мира (движение): без ожидания после. code — из GLFW. */
    public void tap(int code) {
        hold(code);
        waitTick();
        release(code);
    }

    public void hold(int code) {
        int key = Compat.gameKey(code);
        onClient(c -> Compat.key(c, key, GLFW.GLFW_PRESS));
    }

    public void release(int code) {
        int key = Compat.gameKey(code);
        onClient(c -> Compat.key(c, key, GLFW.GLFW_RELEASE));
    }

    public void attack() {
        press("key.attack");
    }

    public void move(double x, double y) {
        onClient(c -> Compat.mouse(c, x, y));
        waitTicks(8);
        // Под нагрузкой игра догоняет тики без кадров, а ячейку под мышью она узнаёт только при рисовании.
        long drawn = System.nanoTime() + 700_000_000L;
        while (System.nanoTime() < drawn) waitTick();
    }

    public void click(double x, double y) {
        onClient(c -> {
            Compat.mouse(c, x, y);
            Compat.button(c, 0, GLFW.GLFW_PRESS);
            Compat.button(c, 0, GLFW.GLFW_RELEASE);
        });
        waitTicks(5);
    }

    public void click(AbstractWidget widget) {
        click(widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0);
    }

    // ---- виджеты

    /** Все видимые виджеты открытого экрана, включая вложенные. */
    public static List<AbstractWidget> widgets(Minecraft c) {
        List<AbstractWidget> result = new ArrayList<>();
        if (screen(c) != null) collect(screen(c), result, 0);
        return result;
    }

    private static void collect(ContainerEventHandler parent, List<AbstractWidget> into, int depth) {
        for (GuiEventListener child : parent.children()) {
            if (child instanceof AbstractWidget widget && widget.visible && !into.contains(widget)) into.add(widget);
            if (child instanceof ContainerEventHandler nested && depth < 6) collect(nested, into, depth + 1);
        }
    }

    /** Подпись — этот перевод сама или как название настройки («Название: значение»). */
    public static boolean isKey(Component text, String key) {
        if (!(text.getContents() instanceof TranslatableContents t)) return false;
        if (t.getKey().equals(key)) return true;
        return t.getArgs().length > 0 && t.getArgs()[0] instanceof Component first
                && first.getContents() instanceof TranslatableContents inner && inner.getKey().equals(key);
    }

    /** Ключ значения настройки «Название: значение» или пустая строка. */
    public static String valueKey(Component text) {
        if (text.getContents() instanceof TranslatableContents t && t.getArgs().length > 1
                && t.getArgs()[1] instanceof Component value
                && value.getContents() instanceof TranslatableContents inner) {
            return inner.getKey();
        }
        return "";
    }

    public AbstractWidget find(String key) {
        return client(c -> widgets(c).stream().filter(w -> isKey(w.getMessage(), key)).findFirst().orElse(null));
    }

    public AbstractWidget widget(String key) {
        waitFor("кнопка " + key, c -> widgets(c).stream().anyMatch(w -> isKey(w.getMessage(), key)), 20);
        return find(key);
    }

    public void clickButton(String key) {
        AbstractWidget button = widget(key);
        if (!client(c -> button.active)) throw new AssertionError("кнопка неактивна: " + key);
        click(button);
    }

    public List<AbstractWidget> literal(String text) {
        return client(c -> widgets(c).stream().filter(w -> w.getMessage().getString().equals(text)).toList());
    }

    /** Щёлкает по переключателю, пока значение не станет value (ключ перевода). */
    public void cycle(String key, String value) {
        for (int i = 0; i < 12; i++) {
            AbstractWidget button = widget(key);
            if (client(c -> valueKey(button.getMessage())).equals(value)) return;
            click(button);
        }
        throw new AssertionError("переключатель " + key + " не встал в " + value);
    }

    /** Переключатель «вкл/выкл» в нужное положение. */
    public void set(String key, boolean on) {
        cycle(key, on ? "options.on" : "options.off");
    }

    // ---- надписи и снимки

    /** Всё, что нарисовано за несколько следующих кадров. */
    public List<Component> drawn() {
        return drawnAt().stream().map(TextSpy.Line::text).toList();
    }

    /** То же с местом на экране. */
    public List<TextSpy.Line> drawnAt() {
        onClient(c -> TextSpy.start());
        waitTicks(12);
        return client(c -> TextSpy.stop());
    }

    /** Переводы без строки в языковом файле: на экране вместо слов виден ключ. */
    public static List<String> missingKeys(List<Component> texts, String containing) {
        List<String> missing = new ArrayList<>();
        for (Component text : texts) {
            if (text.getContents() instanceof TranslatableContents t && t.getKey().contains(containing)
                    && !Language.getInstance().has(t.getKey()) && !missing.contains(t.getKey())) {
                missing.add(t.getKey());
            }
        }
        return missing;
    }

    /** Снимок в screenshots/имя.png; возвращает файл, когда он дописан. */
    public File screenshot(String name) {
        waitTicks(15);
        File file = new File(client.gameDirectory, "screenshots/" + name + ".png");
        file.delete();
        onClient(c -> Compat.screenshot(c, name + ".png"));
        long[] size = {-1};
        for (int i = 0; i < 200; i++) {
            waitTick();
            if (file.length() > 0 && file.length() == size[0]) break;
            size[0] = file.length();
        }
        return file;
    }

    /** Сколько точек снимка близки к цвету rgb; верхние 40 строк не считаются (там строка состояния). */
    public int countColor(File file, int rgb) {
        try {
            BufferedImage image = ImageIO.read(file);
            int count = 0;
            for (int y = 80; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int p = image.getRGB(x, y);
                    if (Math.abs((p >> 16 & 255) - (rgb >> 16 & 255)) < 25 && Math.abs((p >> 8 & 255) - (rgb >> 8 & 255)) < 25
                            && Math.abs((p & 255) - (rgb & 255)) < 25) count++;
                }
            }
            return count;
        } catch (IOException e) {
            throw new AssertionError("не прочитать снимок " + file + ": " + e);
        }
    }

    /** Сколько ярких точек снимка внутри надписи (окно 1280×720 при масштабе 2). */
    public int bright(File file, TextSpy.Line line) {
        double scale = client(c -> (double) c.getWindow().getGuiScale());
        try {
            BufferedImage image = ImageIO.read(file);
            int count = 0;
            for (int x = (int) (line.x1() * scale); x < line.x2() * scale && x < image.getWidth(); x++) {
                for (int y = (int) (line.y1() * scale); y < line.y2() * scale && y < image.getHeight(); y++) {
                    int p = image.getRGB(x, y);
                    if (Math.max(p >> 16 & 255, Math.max(p >> 8 & 255, p & 255)) > 220) count++;
                }
            }
            return count;
        } catch (IOException e) {
            throw new AssertionError("не прочитать снимок " + file + ": " + e);
        }
    }

    /** Есть ли в квадрате 3×3 вокруг точки снимка цвет rgb. */
    public boolean near(File file, int px, int py, int rgb) {
        try {
            BufferedImage image = ImageIO.read(file);
            for (int x = px - 1; x <= px + 1; x++) {
                for (int y = py - 1; y <= py + 1; y++) {
                    int p = image.getRGB(x, y);
                    if (Math.abs((p >> 16 & 255) - (rgb >> 16 & 255)) < 25 && Math.abs((p >> 8 & 255) - (rgb >> 8 & 255)) < 25
                            && Math.abs((p & 255) - (rgb & 255)) < 25) return true;
                }
            }
            return false;
        } catch (IOException e) {
            throw new AssertionError("не прочитать снимок " + file + ": " + e);
        }
    }

    public static ContainerView view() {
        return SelfTestMod.view();
    }

    public static boolean allFourMods() {
        return Compat.allFourMods();
    }

    public static String renamed(String item, String name) {
        return Compat.renamed(item, name);
    }

    public static String book(String enchantment, int level) {
        return Compat.book(enchantment, level);
    }

    public static String potion(String potion) {
        return Compat.potion(potion);
    }

    // ---- окна игры

    public static Screen screen(Minecraft c) {
        return Compat.screen(c);
    }

    public static boolean loading(Minecraft c) {
        return Compat.loading(c);
    }

    /** Пересчитать размеры после смены масштаба. */
    public static void resize(Minecraft c) {
        Compat.resize(c);
    }

    public static void hideHud(Minecraft c, boolean hidden) {
        Compat.hideHud(c, hidden);
    }

    public void closeScreen() {
        for (int i = 0; i < 4 && client(c -> screen(c) != null && c.level != null); i++) pressCode(ESCAPE);
    }

    public ContainerViewInfo container() {
        return new ContainerViewInfo(this);
    }

    public void waitContainer() {
        waitFor("окно с ячейками", c -> screen(c) instanceof AbstractContainerScreen<?>, 20);
        waitTicks(10);
    }

    /** Новый мир через обычные окна: творческий (значит, с командами) и плоский. */
    public void createWorld() {
        step("создание мира");
        if (!client(c -> screen(c) instanceof TitleScreen)) onClient(c -> Compat.setScreen(c, new TitleScreen()));
        waitTicks(5);
        clickButton("menu.singleplayer");
        // Без единого мира игра сама переходит к созданию, иначе показывает список.
        if (!await(c -> screen(c) instanceof CreateWorldScreen, 5)) {
            waitFor("список миров", c -> screen(c) instanceof SelectWorldScreen, 20);
            clickButton("selectWorld.create");
        }
        waitFor("создание мира", c -> screen(c) instanceof CreateWorldScreen, 60);
        waitTicks(5);
        cycle("selectWorld.gameMode", "selectWorld.gameMode.creative");
        clickButton("createWorld.tab.world.title");
        cycle("selectWorld.mapType", "generator.minecraft.flat");
        clickButton("selectWorld.create");
        waitForWorld();
        calm();
    }

    private void waitForWorld() {
        waitFor("мир загрузился", c -> c.player != null && c.level != null && screen(c) == null && !loading(c), 150);
        waitTicks(20);
    }

    private void calm() {
        for (String rule : Compat.calmRules()) command(rule);
        command("difficulty peaceful");
        command("time set noon");
        command("weather clear");
    }

    /** «Сохранить и выйти» из меню паузы. */
    public void leaveWorld() {
        closeScreen();
        pressCode(ESCAPE);
        waitFor("меню паузы", c -> screen(c) instanceof PauseScreen, 10);
        clickButton("menu.returnToMenu");
        waitFor("главное меню", c -> screen(c) instanceof TitleScreen && c.level == null, 90);
        waitTicks(10);
    }

    /** Возвращается в единственный мир через список миров. */
    public void enterWorld() {
        enterWorldNow();
        waitTicks(20);
    }

    /** То же, но без паузы после загрузки. */
    public void enterWorldNow() {
        clickButton("menu.singleplayer");
        waitFor("список миров", c -> screen(c) instanceof SelectWorldScreen, 20);
        waitTicks(20);
        // Где именно строка списка, в разных версиях по-разному: щёлкаем сверху вниз, пока «Играть» не оживёт.
        for (int y = 40; y < 200; y += 12) {
            if (!client(c -> screen(c) instanceof SelectWorldScreen)) break;
            AbstractWidget play = find("selectWorld.select");
            if (play != null && client(c -> play.active)) {
                click(play);
                break;
            }
            click(client(c -> c.getWindow().getGuiScaledWidth()) / 2.0, y);
        }
        waitFor("мир загрузился", c -> c.player != null && c.level != null && screen(c) == null && !loading(c), 150);
    }
}
