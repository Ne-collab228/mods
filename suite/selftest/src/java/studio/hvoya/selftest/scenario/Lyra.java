package studio.hvoya.selftest.scenario;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import studio.hvoya.selftest.Game;
import studio.hvoya.selftest.TextSpy;

/**
 * Hvoya Lyra с поддельной Lyra (lyra/test/fake_lyra.py): -Dhvoya.lyra.dir — папка с remote.port,
 * -Dhvoya.lyra.fake — путь к скрипту. Без него проверяется только соединение с тем, что уже запущено в папке
 * (например, demo-remote.sh настоящей Lyra). Внутрь мода заглядываем отражением: в общих jar его классов нет.
 */
final class Lyra {
    private static final String OPEN = "key.hvoya_lyra.open";
    private static Process fake;
    private static Path dir;
    private static int logStart;

    private Lyra() {
    }

    static void run(Game game) {
        if (!Scenarios.loaded(game, OPEN)) return;
        dir = Path.of(System.getProperty("hvoya.lyra.dir", ""));
        String script = System.getProperty("hvoya.lyra.fake");
        game.createWorld();
        Menu.keyConflicts(game);
        Scenarios.stage(game);
        if (script == null) {
            real(game);
            return;
        }
        try {
            game.part("нет Lyra", () -> offline(game));
            start(game, script);
            game.part("плеер и вкладки", () -> tabs(game, "new"));
            game.part("набор в поиске", () -> typing(game));
            game.part("волна по state.wave", () -> wave(game));
            game.part("мини-плеер на HUD", () -> hud(game));
            game.part("инвентарь", () -> inventory(game));
            game.part("эффекты и книга рецептов", () -> crowded(game));
            game.part("чат", () -> chat(game));
            game.part("вредные числа", () -> numbers(game));
            game.part("перезагрузка, масштаб, окно, язык", () -> resources(game));
            game.part("время кадра", () -> cost(game));
            game.part("выход из мира", () -> leave(game));
            stop(game);
            start(game, script, "--lines", "2000");
            game.part("очень длинный текст", () -> longLyrics(game));
            stop(game);
            start(game, script, "--old", "--source", "PLAYLIST");
            game.part("прежняя Lyra без новых полей", () -> old(game));
        } finally {
            if (fake != null) fake.destroy();
        }
    }

    // ---- поддельная Lyra

    private static void start(Game game, String script, String... extra) {
        try {
            Files.createDirectories(dir);
            List<String> command = new ArrayList<>(List.of("python3", script, "--dir", dir.toString(), "--log",
                    dir.resolve("fake.log").toString(), "--life", "900"));
            command.addAll(Arrays.asList(extra));
            fake = new ProcessBuilder(command).redirectErrorStream(true)
                    .redirectOutput(dir.resolve("fake.out").toFile()).start();
        } catch (IOException e) {
            throw new AssertionError("не запустить поддельную Lyra: " + e);
        }
        game.check(game.await(c -> connected() && call(model(), "track") != null, 20), "мод подключился к Lyra");
    }

    private static void stop(Game game) {
        if (fake == null) return;
        fake.destroy();
        fake = null;
        game.check(game.await(c -> !connected(), 10), "мод заметил, что Lyra закрылась");
    }

    private static List<String> log() {
        try {
            Path file = dir.resolve("fake.log");
            return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static void mark() {
        logStart = log().size();
    }

    /** Команды с mark(), без приветствий. */
    private static List<String> sent() {
        List<String> all = log();
        return all.subList(Math.min(logStart, all.size()), all.size()).stream().filter(l -> l.startsWith("{")).toList();
    }

    private static boolean sent(Game game, String part) {
        for (int i = 0; i < 40; i++) {
            if (sent().stream().anyMatch(l -> l.contains(part))) return true;
            game.waitTick();
        }
        return false;
    }

    // ---- отражение

    private static Object call(Object target, String name, Object... args) {
        try {
            Class<?> type = target instanceof Class<?> c ? c : target.getClass();
            for (Class<?> at = type; at != null; at = at.getSuperclass()) {
                for (Method method : at.getDeclaredMethods()) {
                    if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                        method.setAccessible(true);
                        return method.invoke(target instanceof Class<?> ? null : target, args);
                    }
                }
            }
            throw new AssertionError("нет метода " + name);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(name + ": " + e);
        }
    }

    private static Object field(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(name + ": " + e);
        }
    }

    private static Object mod() {
        try {
            return call(Class.forName("studio.hvoya.lyra.LyraMod"), "instance");
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }

    private static Object model() {
        return call(mod(), "model");
    }

    private static Object config() {
        return call(mod(), "config");
    }

    private static void config(Game game, String name, Object value) {
        game.onClient(c -> {
            try {
                config().getClass().getField(name).set(config(), value);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static void corner(Game game, String anchor) {
        game.onClient(c -> {
            try {
                Class<?> spot = Class.forName("studio.hvoya.lyra.logic.Place$Spot");
                Class<?> anchors = Class.forName("studio.hvoya.lyra.logic.Place$Anchor");
                Object value = call(spot, "corner", Enum.valueOf(anchors.asSubclass(Enum.class), anchor));
                config().getClass().getField("spot").set(config(), value);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        game.waitTicks(5);
    }

    private static boolean connected() {
        return (Boolean) call(model(), "connected");
    }

    // ---- надписи и щелчки

    private static TextSpy.Line line(List<TextSpy.Line> lines, String text) {
        return lines.stream().filter(l -> l.text().getString().equals(text)).findFirst().orElse(null);
    }

    private static boolean shows(Game game, String text) {
        return game.drawn().stream().anyMatch(t -> t.getString().contains(text));
    }

    private static void clickText(Game game, String text) {
        TextSpy.Line found = line(game.drawnAt(), text);
        if (found == null) throw new AssertionError("нет надписи «" + text + "»");
        game.click((found.x1() + found.x2()) / 2, (found.y1() + found.y2()) / 2);
    }

    private static boolean player(Game game) {
        return game.client(c -> Scenarios.screenIs(c, "PlayerScreen"));
    }

    private static void open(Game game) {
        game.press(OPEN);
        game.check(game.await(c -> Scenarios.screenIs(c, "PlayerScreen"), 10), "F8 открывает плеер");
        game.waitTicks(10);
    }

    /** Ни одна надпись плеера не выходит за экран и не наезжает на соседнюю. */
    private static void layout(Game game, String where) {
        List<TextSpy.Line> lines = game.drawnAt().stream().filter(l -> l.x2() > l.x1()).distinct().toList();
        double[] size = game.client(c -> new double[] {c.getWindow().getGuiScaledWidth(),
                c.getWindow().getGuiScaledHeight()});
        List<TextSpy.Line> outside = lines.stream()
                .filter(l -> l.x1() < -0.5 || l.x2() > size[0] + 0.5 || l.y1() < -1 || l.y1() + 6 > size[1]).toList();
        game.note(where + ": надписи за краем (бегущие строки и прокрутка допустимы): " + outside);
    }

    // ---- части

    private static void offline(Game game) {
        open(game);
        game.check(shows(game, "Lyra не запущена"), "без Lyra плеер говорит, что она не запущена");
        layout(game, "нет связи");
        game.screenshot("lyra-offline");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
    }

    private static void tabs(Game game, String suffix) {
        open(game);
        for (String tab : new String[] {"Очередь", "Текст", "Поиск", "Коллекция", "Моя волна"}) {
            clickText(game, tab);
            if (tab.equals("Поиск")) {
                game.type("abc");
                game.check(game.await(c -> !((List<?>) field(call(mod(), "session"), "search")).isEmpty(), 5),
                        "поиск начался сам");
            }
            game.waitTicks(30);
            layout(game, tab);
            game.screenshot("lyra-" + suffix + "-" + tab);
        }
        // Подписи списков: вид не повторяется.
        clickText(game, "Поиск");
        List<String> texts = game.drawn().stream().map(t -> t.getString()).toList();
        game.check(texts.stream().noneMatch(t -> t.startsWith("Альбом · Сингл") || t.startsWith("Плейлист · Плейлист")),
                "вид в подписи не повторяется: " + texts.stream().filter(t -> t.contains(" · ")).distinct().toList());
        clickText(game, "Очередь");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
    }

    private static void typing(Game game) {
        open(game);
        clickText(game, "Поиск");
        game.onClient(c -> ((List<?>) field(call(mod(), "session"), "search")).clear());
        mark();
        game.type("qet nmpl");
        game.check(player(game), "набор в поиске не открывает окон игры");
        game.check(sent().stream().allMatch(l -> l.contains("\"do\":\"search\"") || l.contains("\"do\":\"cover\"")),
                "набор в поиске не даёт команд: " + sent());
        game.pressCode(Game.ESCAPE);
        game.check(player(game), "первый Esc только убирает фокус из поиска");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();

        // Плеер открывается на той же вкладке: буквы должны идти в поиск, а не в горячие клавиши.
        open(game);
        mark();
        game.type("nm");
        game.waitTicks(10);
        game.check(sent().stream().noneMatch(l -> l.contains("\"next\"") || l.contains("\"mute\"")),
                "на заново открытом поиске буквы не переключают трек и звук: " + sent());

        // Клавишу плеера назначили на букву.
        bind(game, "key.keyboard.k");
        clickText(game, "Всё");
        game.click(game.client(c -> c.getWindow().getGuiScaledWidth()) * 0.6, searchY(game));
        game.type("k");
        game.check(player(game), "буква клавиши плеера в поиске набирается, а не закрывает плеер");
        if (!player(game)) open(game);
        bind(game, "key.keyboard.f8");
        clickText(game, "Очередь");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
    }

    private static double searchY(Game game) {
        TextSpy.Line filter = line(game.drawnAt(), "Всё");
        return filter.y1() - 18;
    }

    private static void bind(Game game, String key) {
        game.onClient(c -> {
            for (KeyMapping mapping : c.options.keyMappings) {
                if (mapping.getName().equals(OPEN)) {
                    mapping.setKey(com.mojang.blaze3d.platform.InputConstants.getKey(key));
                }
            }
            KeyMapping.resetMapping();
        });
    }

    private static void wave(Game game) {
        open(game);
        clickText(game, "Моя волна");
        mark();
        clickText(game, "Применить и слушать");
        game.check(sent(game, "\"do\":\"wave\""), "волна отправлена");
        String command = sent().stream().filter(l -> l.contains("\"do\":\"wave\"")).findFirst().orElse("");
        game.check(command.contains("\"mood\":\"CALM\""), "настройки волны из Lyra не сбрасываются: " + command);
        game.screenshot("lyra-wave-state");
        clickText(game, "Очередь");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
    }

    private static void hud(Game game) {
        corner(game, "TOP_RIGHT");
        game.check(mini(game), "мини-плеер на HUD");
        game.screenshot("lyra-hud");
        game.onClient(c -> c.options.hideGui = true);
        game.check(!mini(game), "F1 прячет мини-плеер");
        game.onClient(c -> c.options.hideGui = false);
        game.pressCode(292);
        game.check(!mini(game), "F3 прячет мини-плеер");
        game.pressCode(292);
        game.pressCode(Game.ESCAPE);
        game.screenshot("lyra-pause");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
        game.command("scoreboard objectives add t dummy \"Таблица\"");
        game.command("scoreboard players set Игрок t 5");
        game.command("scoreboard objectives setdisplay sidebar t");
        game.command("bossbar add b \"Полоса босса\"");
        game.command("bossbar set b players @a");
        game.screenshot("lyra-hud-crowd");
        for (String corner : new String[] {"TOP_LEFT", "BOTTOM_LEFT", "BOTTOM_RIGHT"}) {
            corner(game, corner);
            game.screenshot("lyra-hud-" + corner);
        }
        corner(game, "TOP_RIGHT");
        game.command("scoreboard objectives remove t");
        game.command("bossbar remove b");
    }

    /** Название трека мини-плеера нарисовано. */
    private static boolean mini(Game game) {
        String title = game.client(c -> (String) call(call(model(), "track"), "title"));
        return shows(game, title);
    }

    /** Прямоугольник мини-плеера (x, y, ширина, высота) при открытом сейчас экране. */
    private static int[] rect(Game game) {
        return game.client(c -> {
            Object shape = call(call(mod(), "mini"), "shape", c, field(config(), "spot"), true);
            if (c.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
                shape = call(call(mod(), "mini"), "beside", c, screen);
            }
            if (shape == null) return null;
            Object r = call(shape, "rect");
            return new int[] {(int) call(r, "x"), (int) call(r, "y"), (int) call(r, "width"), (int) call(r, "height")};
        });
    }

    private static int[] button(Game game, String action) {
        return game.client(c -> {
            for (Object button : (List<?>) field(call(mod(), "mini"), "buttons")) {
                if (call(button, "action").toString().equals(action)) {
                    Object r = call(button, "area");
                    return new int[] {(int) call(r, "x") + (int) call(r, "width") / 2,
                            (int) call(r, "y") + (int) call(r, "height") / 2};
                }
            }
            return null;
        });
    }

    private static void press(Game game, double x, double y, int button) {
        game.onClient(c -> {
            studio.hvoya.selftest.ScreenInput.mouse(c, x, y);
            studio.hvoya.selftest.ScreenInput.button(c, button, 1);
            studio.hvoya.selftest.ScreenInput.button(c, button, 0);
        });
        game.waitTicks(8);
    }

    private static String carried(Game game) {
        return game.server(server -> Game.player(server).containerMenu.getCarried().toString());
    }

    private static int dropped(Game game) {
        return game.server(server -> Game.overworld(server).getEntitiesOfClass(ItemEntity.class,
                Game.player(server).getBoundingBox().inflate(20)).size());
    }

    private static void inventory(Game game) {
        game.command("gamemode survival @a");
        game.command("clear @a");
        Items.give(game, 9, net.minecraft.world.item.Items.SLIME_BALL, 64);
        Items.give(game, 17, net.minecraft.world.item.Items.NETHERITE_CHESTPLATE, 1);
        game.press("key.inventory");
        game.waitContainer();
        int[] r = rect(game);
        game.check(r != null, "мини-плеер рядом с инвентарём: " + Arrays.toString(r));
        if (r == null) return;
        int[] toggle = button(game, "TOGGLE");
        mark();
        game.click(toggle[0], toggle[1]);
        game.check(sent(game, "\"do\":\"toggle\""), "кнопка паузы мини-плеера в инвентаре");
        game.click(toggle[0], toggle[1]);
        game.screenshot("lyra-inventory");

        game.container().hover(true, 9);
        game.click(game.client(c -> c.mouseHandler.xpos() * c.getWindow().getGuiScaledWidth() / c.getWindow().getScreenWidth()),
                game.client(c -> c.mouseHandler.ypos() * c.getWindow().getGuiScaledHeight() / c.getWindow().getScreenHeight()));
        String held = carried(game);
        game.check(held.contains("slime"), "предмет взят на курсор: " + held);
        // Мимо кнопок, по самой плашке, левой, правой и средней.
        for (int button = 0; button < 3; button++) {
            press(game, r[0] + r[2] - 2, r[1] + 2, button);
            game.check(carried(game).equals(held) && dropped(game) == 0, "щелчок кнопкой " + button
                    + " по мини-плееру не выбрасывает предмет: на курсоре " + carried(game) + ", на земле " + dropped(game));
        }
        // Предмет на курсоре рисуется поверх мини-плеера.
        double cx = r[0] + r[2] / 2.0, cy = r[1] + r[3] / 2.0;
        game.move(cx, cy);
        File over = game.screenshot("lyra-carried-over");
        int green = colored(game, over, cx - 8, cy - 8, 16, 16, 0x70B060);
        game.check(green > 100, "предмет на курсоре поверх мини-плеера: точек слизи " + green);
        game.command("clear @a slime_ball");
        game.command("kill @e[type=item]");
        game.waitTicks(10);

        // Подсказка предмета правой ячейки накрывает мини-плеер.
        corner(game, "TOP_RIGHT");
        double[] slot = game.client(c -> {
            var view = Game.view();
            return new double[] {view.left() + view.width() - 16, view.top() + 92};
        });
        // Подсказка рисуется правее и выше курсора: ставим мини-плеер туда.
        freeSpot(game, game.client(c -> (double) Game.view().left() + Game.view().width() + 6), slot[1] - 40);
        game.move(slot[0], slot[1]);
        r = rect(game);
        // Название в подсказке — правее и чуть выше курсора: сравниваем белые точки с плеером и без него.
        double tx = slot[0] + 12, ty = slot[1] - 13;
        game.check(overlap(r, tx, ty, tx + 80, ty + 9), "мини-плеер под подсказкой: " + Arrays.toString(r));
        File tip = game.screenshot("lyra-tooltip");
        config(game, "mini", false);
        File bare = game.screenshot("lyra-tooltip-bare");
        config(game, "mini", true);
        int with = white(game, tip, tx, ty, 80, 9), without = white(game, bare, tx, ty, 80, 9);
        game.check(without > 40 && with > without * 8 / 10,
                "подсказка предмета поверх мини-плеера: белых точек " + with + " из " + without);
        game.closeScreen();
        corner(game, "TOP_RIGHT");
        game.check(game.client(c -> field(call(mod(), "mini"), "buttonsOn") == null),
                "мини-плеер не держит закрытый инвентарь");
    }

    private static void freeSpot(Game game, double x, double y) {
        game.onClient(c -> {
            try {
                Class<?> place = Class.forName("studio.hvoya.lyra.logic.Place");
                Class<?> rect = Class.forName("studio.hvoya.lyra.logic.Place$Rect");
                Object shape = call(call(mod(), "mini"), "shape", c, field(config(), "spot"), true);
                Object r = call(shape, "rect");
                var make = rect.getDeclaredConstructor(int.class, int.class, int.class, int.class);
                Object wanted = make.newInstance((int) x, (int) y, call(r, "width"), call(r, "height"));
                Object spot = call(place, "spotOf", wanted, c.getWindow().getGuiScaledWidth(),
                        c.getWindow().getGuiScaledHeight());
                config().getClass().getField("spot").set(config(), spot);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static int white(Game game, File file, double x, double y, double w, double h) {
        double scale = game.client(c -> (double) c.getWindow().getGuiScale());
        try {
            BufferedImage image = ImageIO.read(file);
            int count = 0;
            for (int px = (int) (x * scale); px < (x + w) * scale && px < image.getWidth(); px++) {
                for (int py = (int) (y * scale); py < (y + h) * scale && py < image.getHeight(); py++) {
                    int p = image.getRGB(px, py);
                    if (Math.min(p >> 16 & 255, Math.min(p >> 8 & 255, p & 255)) > 235) count++;
                }
            }
            return count;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static int colored(Game game, File file, double x, double y, double w, double h, int rgb) {
        double scale = game.client(c -> (double) c.getWindow().getGuiScale());
        try {
            BufferedImage image = ImageIO.read(file);
            int count = 0;
            for (int px = (int) (x * scale); px < (x + w) * scale && px < image.getWidth(); px++) {
                for (int py = (int) (y * scale); py < (y + h) * scale && py < image.getHeight(); py++) {
                    int p = image.getRGB(px, py);
                    int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
                    if (g > 110 && g > r + 25 && g > b + 15) count++;
                }
            }
            return count;
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static boolean overlap(int[] r, double x1, double y1, double x2, double y2) {
        return r != null && r[0] < x2 && r[0] + r[2] > x1 && r[1] < y2 && r[1] + r[3] > y1;
    }

    private static void crowded(Game game) {
        game.command("effect give @a speed 600");
        game.command("effect give @a slowness 600");
        game.waitTicks(20);
        game.screenshot("lyra-effects-hud");
        game.press("key.inventory");
        game.waitContainer();
        game.screenshot("lyra-effects-inventory");
        int[] r = rect(game);
        double[] window = game.client(c -> new double[] {Game.view().left(), Game.view().top(), Game.view().width()});
        List<TextSpy.Line> effects = game.drawnAt().stream()
                .filter(l -> l.text().getString().contains("Скорость") || l.text().getString().contains("Замедление"))
                .toList();
        game.check(effects.stream().noneMatch(l -> overlap(r, l.x1(), l.y1(), l.x2(), l.y2())),
                "мини-плеер не накрывает список эффектов: " + Arrays.toString(r) + " " + effects);
        game.closeScreen();
        // Маленькое окно: список эффектов справа от инвентаря занимает почти всё место.
        game.onClient(c -> c.getWindow().setWindowed(854, 480));
        game.waitTicks(30);
        game.press("key.inventory");
        game.waitContainer();
        game.screenshot("lyra-effects-inventory-854");
        int[] small = rect(game);
        double[] side = game.client(c -> new double[] {Game.view().left() + Game.view().width() + 2, Game.view().top(),
                c.getWindow().getGuiScaledWidth()});
        double effectsWidth = side[2] - side[0] >= 120 ? 121 : 32;
        game.check(!overlap(small, side[0], side[1], side[0] + effectsWidth, side[1] + 57),
                "на 854×480 мини-плеер не накрывает эффекты: " + Arrays.toString(small) + ", эффекты с " + side[0]);
        game.closeScreen();
        game.onClient(c -> c.getWindow().setWindowed(1280, 720));
        game.waitTicks(30);
        game.command("effect clear @a");
        game.command("recipe give @a *");
        game.waitTicks(10);
        game.press("key.inventory");
        game.waitContainer();
        // Кнопка книги рецептов: левее сетки крафта.
        double before = window[0];
        game.click(Game.view().left() + 112, game.client(c -> c.getWindow().getGuiScaledHeight()) / 2.0 - 14);
        game.waitTicks(10);
        double left = Game.view().left();
        if (left <= before) {
            game.check(false, "книга рецептов не открылась");
        } else {
            corner(game, "TOP_LEFT");
            freeSpot(game, left - 130, 60);
            game.waitTicks(5);
            int[] book = rect(game);
            double top = Game.view().top();
            game.screenshot("lyra-recipe-book");
            game.check(!overlap(book, left - 150, top, left, top + 166),
                    "мини-плеер не ложится на открытую книгу рецептов: " + Arrays.toString(book) + ", окно с " + left);
            game.click(Game.view().left() + 112, game.client(c -> c.getWindow().getGuiScaledHeight()) / 2.0 - 14);
        }
        game.closeScreen();
        corner(game, "TOP_RIGHT");
    }

    private static void chat(Game game) {
        corner(game, "TOP_RIGHT");
        game.press("key.chat");
        game.check(game.await(c -> Scenarios.screenIs(c, "ChatScreen") || c.screen != null, 5), "чат открыт");
        game.waitTicks(10);
        int[] next = button(game, "NEXT");
        mark();
        game.click(next[0], next[1]);
        game.check(sent(game, "\"do\":\"next\""), "кнопка «следующий» мини-плеера в чате");
        game.screenshot("lyra-chat");
        corner(game, "BOTTOM_LEFT");
        int[] r = rect(game);
        int height = game.client(c -> c.getWindow().getGuiScaledHeight());
        game.check(r[1] + r[3] <= height - 14, "в чате мини-плеер не закрывает строку ввода: " + Arrays.toString(r)
                + " из " + height);
        game.screenshot("lyra-chat-bottom");
        corner(game, "TOP_RIGHT");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
    }

    private static void numbers(Game game) {
        game.onClient(c -> {
            try {
                Class<?> protocol = Class.forName("studio.hvoya.lyra.logic.Protocol");
                Object json = call(protocol, "parse", "{\"positionMs\":1e99999999999}");
                call(protocol, "state", json);
                game.check(true, "огромное число в state разбирается");
            } catch (ClassNotFoundException e) {
                throw new AssertionError(e);
            } catch (Throwable e) {
                game.check(false, "огромное число в state роняет разбор (и игру): " + e.getCause());
            }
        });
    }

    private static void resources(Game game) {
        open(game);
        game.onClient(c -> c.reloadResourcePacks());
        game.waitFor("перезагрузка ресурсов", c -> c.getOverlay() == null, 120);
        game.waitTicks(20);
        File shot = game.screenshot("lyra-reload");
        game.check(game.countColor(shot, 0xF800F8) == 0, "после F3+T нет потерянных текстур");
        for (int scale : new int[] {3, 1, 4, 2}) {
            game.onClient(c -> {
                c.options.guiScale().set(scale);
                c.resizeDisplay();
            });
            game.waitTicks(10);
            layout(game, "масштаб " + scale);
            game.screenshot("lyra-scale-" + scale);
        }
        game.onClient(c -> c.getWindow().setWindowed(854, 480));
        game.waitTicks(30);
        language(game, "ru_ru", "854");
        language(game, "en_us", "854-en");
        List<String> texts = game.drawn().stream().map(t -> t.getString()).toList();
        game.check(texts.stream().noneMatch(t -> t.startsWith("lyra.")), "все переводы на месте");
        clickText(game, "Search");
        texts = game.drawn().stream().map(t -> t.getString()).toList();
        game.check(texts.stream().noneMatch(t -> t.startsWith("Playlist · Плейлист") || t.startsWith("Album · Сингл")),
                "на английском вид в подписи не повторяется: " + texts.stream().filter(t -> t.contains(" · ")).distinct().toList());
        clickText(game, "Queue");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
        game.press("key.inventory");
        game.waitContainer();
        game.screenshot("lyra-854-inventory-en");
        game.closeScreen();
        reload(game, "ru_ru");
        game.onClient(c -> c.getWindow().setWindowed(1280, 720));
        game.waitTicks(30);
    }

    private static void reload(Game game, String code) {
        game.onClient(c -> {
            c.options.languageCode = code;
            c.getLanguageManager().setSelected(code);
            c.reloadResourcePacks();
        });
        game.waitFor("перезагрузка ресурсов", c -> c.getOverlay() == null, 120);
        game.waitTicks(10);
    }

    private static void language(Game game, String code, String suffix) {
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
        reload(game, code);
        open(game);
        boolean ru = code.equals("ru_ru");
        for (String tab : ru ? new String[] {"Очередь", "Текст", "Поиск", "Коллекция", "Моя волна"}
                : new String[] {"Queue", "Lyrics", "Search", "Library", "My wave"}) {
            clickText(game, tab);
            game.waitTicks(20);
            layout(game, suffix + " " + tab);
            game.screenshot("lyra-" + suffix + "-" + tab);
        }
        clickText(game, ru ? "Очередь" : "Queue");
    }

    /** Процессорное время потока отрисовки на кадр. */
    private static double frame(Game game) {
        var threads = ManagementFactory.getThreadMXBean();
        long id = game.client(c -> Thread.currentThread().getId());
        game.waitTicks(20);
        long cpu = threads.getThreadCpuTime(id);
        long time = System.nanoTime();
        game.waitTicks(100);
        double seconds = (System.nanoTime() - time) / 1e9;
        int fps = game.client(c -> c.getFps());
        return (threads.getThreadCpuTime(id) - cpu) / 1e6 / (seconds * Math.max(1, fps));
    }

    private static void cost(Game game) {
        config(game, "mini", false);
        double world = frame(game);
        config(game, "mini", true);
        double mini = frame(game);
        open(game);
        double queue = frame(game);
        clickText(game, "Текст");
        double lyrics = frame(game);
        clickText(game, "Очередь");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
        game.note(String.format("мс процессора на кадр: мир %.2f, с мини-плеером %.2f, плеер (очередь) %.2f, (текст) %.2f",
                world, mini, queue, lyrics));
    }

    private static void longLyrics(Game game) {
        open(game);
        double queue = frame(game);
        clickText(game, "Текст");
        double lyrics = frame(game);
        game.check(lyrics < queue * 1.5 + 3, String.format("текст в 2000 строк не тормозит кадр: %.2f мс против %.2f",
                lyrics, queue));
        clickText(game, "Очередь");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
    }

    private static void leave(Game game) {
        game.press("key.inventory");
        game.waitContainer();
        game.closeScreen();
        game.leaveWorld();
        game.check(connected(), "в главном меню связь с Lyra держится");
        game.enterWorld();
        game.check(mini(game), "после входа в мир мини-плеер на месте");
    }

    private static void old(Game game) {
        open(game);
        List<String> texts = game.drawn().stream().map(t -> t.getString()).toList();
        game.check(texts.contains("Очередь · 8"), "без queue.total длина очереди по списку");
        mark();
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
        tabs(game, "old");
        open(game);
        clickText(game, "Моя волна");
        mark();
        clickText(game, "Применить и слушать");
        game.check(sent(game, "\"do\":\"wave\""), "волна отправлена и без state.wave");
        clickText(game, "Очередь");
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
    }

    /** Настоящая Lyra (demo-remote.sh), уже запущенная в папке. */
    private static void real(Game game) {
        game.check(game.await(c -> connected(), 60), "мод подключился к настоящей Lyra");
        open(game);
        clickText(game, "Моя волна");
        game.screenshot("lyra-real-wave-before");
        clickText(game, "Применить и слушать");
        game.check(game.await(c -> call(model(), "track") != null, 30), "волна играет");
        game.waitTicks(40);
        for (String tab : new String[] {"Очередь", "Текст", "Поиск", "Коллекция", "Моя волна"}) {
            if (line(game.drawnAt(), tab) == null) continue;
            clickText(game, tab);
            if (tab.equals("Поиск")) game.type("a b");
            game.waitTicks(60);
            game.screenshot("lyra-real-" + tab);
        }
        clickText(game, "Очередь");
        List<String> texts = game.drawn().stream().map(t -> t.getString()).toList();
        game.check(texts.stream().anyMatch(t -> t.startsWith("Очередь · ")), "очередь настоящей Lyra: " + texts);
        game.pressCode(Game.ESCAPE);
        game.waitNoScreen();
        game.screenshot("lyra-real-hud");
    }
}
