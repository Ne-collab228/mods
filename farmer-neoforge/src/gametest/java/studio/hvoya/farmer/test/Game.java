package studio.hvoya.farmer.test;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import org.lwjgl.glfw.GLFW;

/**
 * Управление игрой из теста. Тест идёт в своём потоке строго по очереди с тиками клиента:
 * пока он работает, клиент стоит и только выполняет его поручения.
 */
final class Game {
    private static final Runnable END_OF_TURN = () -> {};
    private final Minecraft client = Minecraft.getInstance();
    private final LinkedBlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<Boolean> turns = new LinkedBlockingQueue<>();
    private boolean busy;
    private volatile boolean finished;

    /** Вызывается клиентом в конце каждого тика. */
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

    void start() throws InterruptedException {
        turns.take();
    }

    /** Отдаёт клиенту ход и ждёт конца следующего тика. */
    void waitTick() {
        try {
            tasks.add(END_OF_TURN);
            turns.take();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Закрывает игру обычным путём, как кнопка «Выйти». */
    void finish() {
        runOnClient(Minecraft::stop);
        finished = true;
        tasks.add(END_OF_TURN);
    }

    void waitTicks(int count) {
        for (int i = 0; i < count; i++) waitTick();
    }

    void waitFor(Predicate<Minecraft> condition, int limit) {
        for (int i = 0; i < limit; i++) {
            if (computeOnClient(condition::test)) return;
            waitTick();
        }
        throw new AssertionError("не дождались условия, открыт экран " + computeOnClient(c -> String.valueOf(c.screen)));
    }

    void waitForScreen(Class<? extends Screen> type) {
        waitFor(c -> type == null ? c.screen == null : type.isInstance(c.screen), 100);
        waitTicks(2);
    }

    <T> T computeOnClient(Function<Minecraft, T> action) {
        var result = new java.util.concurrent.CompletableFuture<T>();
        tasks.add(() -> {
            try {
                result.complete(action.apply(client));
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return result.join();
    }

    void runOnClient(java.util.function.Consumer<Minecraft> action) {
        computeOnClient(c -> {
            action.accept(c);
            return null;
        });
    }

    <T> T computeOnServer(Function<MinecraftServer, T> action) {
        MinecraftServer server = client.getSingleplayerServer();
        return server.submit(() -> action.apply(server)).join();
    }

    void command(String command) {
        computeOnServer(server -> {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            return null;
        });
    }

    /** Нажатие проходит через обычную обработку клавиатуры игры. */
    void pressKey(KeyMapping mapping) {
        int key = mapping.getKey().getValue();
        for (int action : new int[] {GLFW.GLFW_PRESS, GLFW.GLFW_RELEASE}) {
            runOnClient(c -> c.keyboardHandler.keyPress(c.getWindow().getWindow(), key, 0, action, 0));
        }
        waitTick();
    }

    void click(double x, double y) {
        runOnClient(c -> {
            Screen screen = c.screen;
            screen.mouseClicked(x, y, 0);
            screen.mouseReleased(x, y, 0);
        });
        waitTicks(3);
    }

    void clickScreenButton(String key) {
        AbstractWidget button = computeOnClient(c -> c.screen.children().stream()
                .filter(w -> w instanceof AbstractWidget a
                        && a.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals(key))
                .map(AbstractWidget.class::cast).findFirst()
                .orElseThrow(() -> new AssertionError("нет кнопки " + key)));
        click(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0);
    }

    void takeScreenshot(String name) {
        waitTicks(2);
        runOnClient(c -> Screenshot.grab(c.gameDirectory, name + ".png", c.getMainRenderTarget(), message -> {}));
    }
}
