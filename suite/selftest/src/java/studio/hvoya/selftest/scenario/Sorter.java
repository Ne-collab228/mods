package studio.hvoya.selftest.scenario;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import studio.hvoya.selftest.Game;

/** Сортировка клавишей и кнопкой, перенос, двойной сундук, бочка, шалкер и чужое меню. */
final class Sorter {
    private static final BlockPos BOX = new BlockPos(0, 100, 2);
    private static final int LOCKED = 12;

    private Sorter() {
    }

    static void run(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_sorter.sort")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("замок на ячейке", () -> lock(game));
        game.part("удержание клавиши замка", () -> lockHeld(game));
        game.part("сортировка сундука", () -> chest(game));
        game.part("клавиша, переназначенная на Ctrl+X", () -> ctrlX(game));
        game.part("перенос в сундук", () -> deposit(game));
        game.part("двойной сундук", () -> storage(game, "chest[facing=north,type=left]", "chest[facing=north,type=right]", 54));
        game.part("бочка", () -> storage(game, "barrel[facing=north]", null, 27));
        game.part("шалкер", () -> storage(game, "shulker_box", null, 27));
        game.part("эндер-сундук", () -> enderChest(game));
        game.part("два щелчка по сундуку", () -> twice(game));
        game.part("два щелчка в один тик", () -> atOnce(game));
        game.part("лодка с сундуком", () -> vehicle(game));
        game.part("вагонетка с сундуком", () -> minecart(game));
        game.part("лодка с сундуком по щелчку присев", () -> boatClick(game));
        game.part("поиск в книге рецептов", () -> recipeBook(game));
        game.part("чужое меню", () -> menu(game));
        game.part("инвентарь творческого режима", () -> creative(game));
        game.part("подписи в настройках помещаются в кнопки", () -> Menu.settings(game, "sorter"));
    }

    private static void messInventory(Game game) {
        game.command("clear @a");
        Items.give(game, 0, net.minecraft.world.item.Items.STICK, 3);
        Items.give(game, 1, net.minecraft.world.item.Items.COBBLESTONE, 7);
        Items.give(game, 8, net.minecraft.world.item.Items.IRON_INGOT, 2);
        Items.give(game, 9, net.minecraft.world.item.Items.DIRT, 10);
        Items.give(game, LOCKED, net.minecraft.world.item.Items.IRON_INGOT, 20);
        Items.give(game, 17, net.minecraft.world.item.Items.GOLD_INGOT, 4);
        Items.give(game, 22, net.minecraft.world.item.Items.DIRT, 60);
        Items.give(game, 30, net.minecraft.world.item.Items.APPLE, 5);
        Items.give(game, 31, net.minecraft.world.item.Items.COBBLESTONE, 12);
        Items.give(game, 35, net.minecraft.world.item.Items.DIAMOND, 1);
        game.waitTicks(10);
    }

    /** Беспорядок: по всему хранилищу вперемешку, с неполными стопками. */
    private static void mess(Game game, BlockPos pos, int size) {
        Object[][] things = {
                {0, net.minecraft.world.item.Items.COBBLESTONE, 10}, {2, net.minecraft.world.item.Items.IRON_INGOT, 40},
                {5, net.minecraft.world.item.Items.COBBLESTONE, 60}, {7, net.minecraft.world.item.Items.OAK_PLANKS, 3},
                {11, net.minecraft.world.item.Items.IRON_INGOT, 30}, {13, net.minecraft.world.item.Items.DIAMOND, 5},
                {20, net.minecraft.world.item.Items.COBBLESTONE, 5}, {26, net.minecraft.world.item.Items.OAK_PLANKS, 64},
                {15, net.minecraft.world.item.Items.APPLE, 1}, {16, net.minecraft.world.item.Items.DIAMOND_SWORD, 1}};
        game.onServer(server -> ((net.minecraft.world.Container) Game.overworld(server).getBlockEntity(pos)).clearContent());
        for (Object[] thing : things) {
            Items.put(game, pos, (Integer) thing[0] % size, (Item) thing[1], (Integer) thing[2]);
        }
    }

    private static void place(Game game, String block) {
        game.closeScreen();
        game.command("setblock 1 100 2 air");
        game.command("setblock 0 100 2 air");
        game.command("kill @e[type=item]");
        game.command("setblock 0 100 2 " + block);
        game.waitTicks(5);
    }

    private static void open(Game game) {
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100.5, 2.5);
        game.use();
        game.waitContainer();
    }

    private static void sorted(Game game) {
        game.settle(() -> Items.opened(game).toString() + Items.inventory(game), 25, 600);
    }

    private static void lock(Game game) {
        messInventory(game);
        game.press("key.inventory");
        game.waitContainer();
        game.container().hover(true, LOCKED);
        game.press("key.hvoya_sorter.lock");
        game.waitTicks(10);
        String config = game.client(c -> {
            try {
                return Files.readString(c.gameDirectory.toPath().resolve("config/hvoya_sorter.json"), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return "нет файла: " + e.getMessage();
            }
        });
        game.check(config.replaceAll("\\s", "").contains("\"locked\":[" + LOCKED + "]"),
                "замок на ячейке " + LOCKED + " записан в настройки: " + config.replaceAll("\\s+", " "));
        game.screenshot("sorter-1-locked");
        game.closeScreen();
    }

    /** Удержанная клавиша шлёт повторы: замок переключается один раз, а не на каждый повтор. */
    private static void lockHeld(Game game) {
        messInventory(game);
        game.press("key.inventory");
        game.waitContainer();
        game.container().hover(true, 20);
        game.holdWithRepeats("key.hvoya_sorter.lock", 5);
        game.waitTicks(10);
        String held = config(game).replaceAll("\\s", "");
        game.check(held.matches(".*\"locked\":\\[[0-9,]*\\b20\\b[0-9,]*\\].*"),
                "после удержания с пятью повторами ячейка 20 закреплена: " + held);
        // Снимаем замок, чтобы не мешал остальным частям.
        game.press("key.hvoya_sorter.lock");
        game.waitTicks(10);
        game.closeScreen();
    }

    /** Forge и NeoForge: назначенное «Ctrl+X» не должно срабатывать от одной X. */
    private static void ctrlX(Game game) {
        if (!game.bindCtrlX("key.hvoya_sorter.sort")) {
            game.note("у клавиш этого загрузчика модификаторов нет, часть пропущена");
            return;
        }
        try {
            place(game, "chest[facing=north]");
            messInventory(game);
            mess(game, BOX, 27);
            open(game);
            game.container().hover(false, 0);
            var box = Items.opened(game);
            game.pressCode(88); // X без Ctrl
            game.waitTicks(40);
            game.check(Items.opened(game).equals(box), "одна X при назначенной «Ctrl+X» не сортирует: "
                    + Items.opened(game));
        } finally {
            game.closeScreen();
            game.resetKey("key.hvoya_sorter.sort");
        }
    }

    /** Кнопки мода с этой подписью, сверху вниз. */
    private static List<AbstractWidget> buttons(Game game, String text) {
        List<AbstractWidget> found = new ArrayList<>(game.literal(text));
        found.sort(Comparator.comparingInt(AbstractWidget::getY));
        return found;
    }

    private static void chest(Game game) {
        place(game, "chest[facing=north]");
        messInventory(game);
        mess(game, BOX, 27);
        open(game);
        game.screenshot("sorter-2-messy");
        var chest = Items.opened(game);
        var inventory = Items.inventory(game);
        Map<String, Integer> before = Items.totals(inventory, chest);
        game.check(buttons(game, "⇅").size() == 2 && buttons(game, "↓").size() == 1, "в окне сундука три кнопки");

        game.container().hover(false, 0);
        game.press("key.hvoya_sorter.sort");
        sorted(game);
        game.screenshot("sorter-3-chest-sorted");
        var after = Items.opened(game);
        String wrong = Items.disorder(after, Items.range(0, 27));
        game.check(wrong.isEmpty(), "клавиша: сундук разложен по порядку " + wrong + " " + after);
        game.check(Items.totals(Items.inventory(game), after).equals(before),
                "клавиша: количество вещей то же: " + before + " -> " + Items.totals(Items.inventory(game), after));
        game.check(Items.inventory(game).equals(inventory), "клавиша над сундуком: инвентарь не тронут");

        List<AbstractWidget> sort = buttons(game, "⇅");
        if (sort.size() == 2) {
            game.click(sort.get(1));
            sorted(game);
            game.screenshot("sorter-4-inventory-sorted");
            var mine = Items.inventory(game);
            game.check(mine.subList(0, 9).equals(inventory.subList(0, 9)), "кнопка инвентаря: хотбар не тронут");
            game.check(mine.get(LOCKED).equals(inventory.get(LOCKED)),
                    "кнопка инвентаря: закреплённая ячейка не тронута: " + mine.get(LOCKED));
            List<Integer> free = Items.range(9, 36);
            free.remove(Integer.valueOf(LOCKED));
            String disorder = Items.disorder(mine, free);
            game.check(disorder.isEmpty(), "кнопка инвентаря: инвентарь разложен " + disorder + " " + mine.subList(9, 36));
            game.check(Items.totals(mine, Items.opened(game)).equals(before), "кнопка инвентаря: количество вещей то же");
        }

        mess(game, BOX, 27);
        game.waitTicks(10);
        Map<String, Integer> again = Items.totals(Items.inventory(game), Items.opened(game));
        List<AbstractWidget> top = buttons(game, "⇅");
        if (!top.isEmpty()) {
            game.click(top.get(0));
            sorted(game);
            var boxed = Items.opened(game);
            String disorder = Items.disorder(boxed, Items.range(0, 27));
            game.check(disorder.isEmpty(), "кнопка сундука: сундук разложен " + disorder + " " + boxed);
            game.check(Items.totals(Items.inventory(game), boxed).equals(again), "кнопка сундука: количество вещей то же");
        }
        game.closeScreen();
    }

    private static void deposit(Game game) {
        place(game, "chest[facing=north]");
        messInventory(game);
        mess(game, BOX, 27);
        open(game);
        var inventory = Items.inventory(game);
        Map<String, Integer> before = Items.totals(inventory, Items.opened(game));
        game.press("key.hvoya_sorter.deposit");
        sorted(game);
        game.screenshot("sorter-5-deposited");
        var mine = Items.inventory(game);
        game.check(mine.get(31).empty() && mine.get(30).empty() && mine.get(35).empty(),
                "перенос клавишей: камень, яблоки и алмаз ушли в сундук: " + mine.subList(9, 36));
        game.check(mine.get(9).equals(inventory.get(9)) && mine.get(22).equals(inventory.get(22))
                && mine.get(17).equals(inventory.get(17)), "перенос: того, чего в сундуке нет, не тронул");
        game.check(mine.subList(0, 9).equals(inventory.subList(0, 9)), "перенос: хотбар не тронут");
        game.check(mine.get(LOCKED).equals(inventory.get(LOCKED)), "перенос: закреплённая ячейка не тронута");
        game.check(Items.totals(mine, Items.opened(game)).equals(before), "перенос: количество вещей то же");

        Items.give(game, 14, net.minecraft.world.item.Items.DIAMOND, 7);
        game.waitTicks(10);
        List<AbstractWidget> down = buttons(game, "↓");
        if (!down.isEmpty()) {
            game.click(down.get(0));
            sorted(game);
            game.check(Items.inventory(game).get(14).empty(), "перенос кнопкой: алмазы ушли в сундук");
        }
        game.closeScreen();
    }

    /** Двойной сундук, бочка, шалкер: сортировка клавишей, когда мышь над хранилищем. */
    private static void storage(Game game, String block, String second, int size) {
        String name = second != null ? "двойной сундук" : block.replaceAll("\\[.*", "");
        place(game, block);
        if (second != null) game.command("setblock 1 100 2 " + second);
        messInventory(game);
        mess(game, BOX, 27);
        if (second != null) {
            Items.put(game, BOX.east(), 3, net.minecraft.world.item.Items.DIAMOND, 9);
            Items.put(game, BOX.east(), 25, net.minecraft.world.item.Items.COBBLESTONE, 33);
        }
        open(game);
        var inventory = Items.inventory(game);
        var box = Items.opened(game);
        Map<String, Integer> before = Items.totals(inventory, box);
        game.check(box.size() == size, name + ": открылось окно на " + size + " ячеек (" + box.size() + ")");
        game.container().hover(false, 0);
        game.press("key.hvoya_sorter.sort");
        sorted(game);
        var after = Items.opened(game);
        String wrong = Items.disorder(after, Items.range(0, after.size()));
        game.check(wrong.isEmpty(), name + ": разложено по порядку " + wrong + " " + after);
        game.check(Items.totals(Items.inventory(game), after).equals(before), name + ": количество вещей то же");
        game.check(Items.inventory(game).equals(inventory), name + ": инвентарь не тронут");
        game.screenshot("sorter-6-" + name.replace(' ', '-'));
        game.closeScreen();
    }

    /** Содержимое эндер-сундука лежит у игрока, а не в блоке. */
    private static void enderChest(Game game) {
        place(game, "ender_chest[facing=north]");
        messInventory(game);
        Object[][] things = {{0, net.minecraft.world.item.Items.COBBLESTONE, 10}, {5, net.minecraft.world.item.Items.DIAMOND, 5},
                {13, net.minecraft.world.item.Items.APPLE, 1}, {20, net.minecraft.world.item.Items.COBBLESTONE, 60}};
        game.onServer(server -> {
            var ender = Game.player(server).getEnderChestInventory();
            ender.clearContent();
            for (Object[] thing : things) {
                ender.setItem((Integer) thing[0],
                        new net.minecraft.world.item.ItemStack((Item) thing[1], (Integer) thing[2]));
            }
        });
        open(game);
        game.check(buttons(game, "⇅").size() == 2, "эндер-сундук: кнопки мода есть");
        sortOpened(game, "эндер-сундук");
    }

    private static void twice(Game game) {
        twice(game, "два щелчка подряд");
    }

    /** Десять раз подряд: редкий сбой должен проявиться (gametests не нужны, только сам мод). */
    static void twiceAgain(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_sorter.sort")) return;
        game.createWorld();
        Scenarios.stage(game);
        for (int i = 1; i <= 12; i++) {
            int number = i;
            game.part("два щелчка, раз " + number, () -> twice(game, "два щелчка " + number));
        }
        game.part("два щелчка в один тик", () -> atOnce(game));
    }

    /** Оба щелчка разбираются в один тик, как после подлагивания: второе окно тоже настоящее. */
    private static void atOnce(Game game) {
        place(game, "chest[facing=north]");
        messInventory(game);
        mess(game, BOX, 27);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100.5, 2.5);
        game.note("до щелчков " + gate(game));
        game.useTwiceAtOnce();
        game.waitContainer();
        game.waitTicks(20);
        game.note("после щелчков " + gate(game));
        sortOpened(game, "два щелчка в один тик");
    }

    private static void twice(Game game, String name) {
        place(game, "chest[facing=north]");
        messInventory(game);
        mess(game, BOX, 27);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100.5, 2.5);
        // Что видит мод, по тикам: пригодится, если окну не поверят.
        java.util.List<String> trace = new ArrayList<>();
        trace.add("до щелчков " + gate(game));
        game.useTwice();
        for (int i = 0; i < 20; i++) {
            game.waitTick();
            String now = gate(game);
            if (!now.substring(now.indexOf(' ')).equals(trace.get(trace.size() - 1)
                    .substring(trace.get(trace.size() - 1).indexOf(" pending")))) trace.add(now);
        }
        game.waitContainer();
        game.waitTicks(20);
        if (buttons(game, "⇅").isEmpty()) trace.forEach(game::note);
        sortOpened(game, name);
    }

    /** Время в мс и состояние «ворот» сортировщика: какому окну он верит и почему. */
    private static String gate(Game game) {
        return game.client(c -> {
            try {
                Object gate = Class.forName("studio.hvoya.sorter.Origin").getField("GATE").get(null);
                StringBuilder all = new StringBuilder(Long.toString(System.nanoTime() / 1_000_000));
                for (String name : new String[] {"pending", "trusted", "source", "slots", "time", "menu"}) {
                    var field = gate.getClass().getDeclaredField(name);
                    field.setAccessible(true);
                    Object value = field.get(gate);
                    all.append(' ').append(name).append('=')
                            .append(name.equals("menu") && value != null ? Integer.toHexString(value.hashCode()) : value);
                }
                return all + " окно " + (Game.screen(c) == null ? "нет"
                        : Game.screen(c).getClass().getSimpleName() + " " + c.player.containerMenu.containerId);
            } catch (ReflectiveOperationException e) {
                return "0 pending=? не прочитать: " + e;
            }
        });
    }

    /** Окно уже открыто: кнопки есть, и клавиша над хранилищем его сортирует. */
    private static void sortOpened(Game game, String name) {
        var inventory = Items.inventory(game);
        Map<String, Integer> before = Items.totals(inventory, Items.opened(game));
        String title = game.client(c -> Game.screen(c).getTitle().getContents()
                instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "просто текст");
        game.check(!buttons(game, "⇅").isEmpty(), name + ": кнопки мода есть (заголовок окна " + title + ")");
        game.container().hover(false, 0);
        game.press("key.hvoya_sorter.sort");
        sorted(game);
        var after = Items.opened(game);
        String wrong = Items.disorder(after, Items.range(0, after.size()));
        game.check(wrong.isEmpty(), name + ": разложено по порядку " + wrong + " " + after);
        game.check(Items.totals(Items.inventory(game), after).equals(before), name + ": количество вещей то же");
        game.screenshot("sorter-8-" + name.replace(' ', '-'));
        game.closeScreen();
    }

    private static void fill(Game game, String type) {
        Object[][] things = {{0, "cobblestone", 10}, {2, "iron_ingot", 40}, {5, "cobblestone", 60}, {13, "diamond", 5},
                {20, "iron_ingot", 30}};
        for (Object[] thing : things) {
            game.command("item replace entity @e[type=" + type + ",limit=1] container." + thing[0] + " with "
                    + thing[1] + " " + thing[2]);
        }
    }

    private static void vehicle(Game game) {
        place(game, "air");
        messInventory(game);
        String boat = Game.chestBoatId();
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100.5, 2.5);
        game.command("summon " + boat + " 0.5 100 2.5");
        fill(game, boat);
        game.command("ride @p mount @e[type=" + boat + ",limit=1]");
        game.waitTicks(15);
        try {
            game.press("key.inventory");
            game.waitContainer();
            sortOpened(game, "лодка под игроком");
        } finally {
            game.closeScreen();
            game.command("ride @p dismount");
            game.command("kill @e[type=" + boat + "]");
            game.command("kill @e[type=item]");
            game.waitTicks(10);
        }
    }

    private static void boatClick(Game game) {
        place(game, "air");
        messInventory(game);
        String boat = Game.chestBoatId();
        game.command("summon " + boat + " 0.5 100 2.5");
        fill(game, boat);
        game.waitTicks(10);
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100.3, 2.5);
        game.hold(340); // левый Shift
        try {
            game.waitTicks(10);
            game.use();
            game.waitContainer();
        } finally {
            game.release(340);
        }
        try {
            game.waitTicks(5);
            sortOpened(game, "лодка по щелчку");
        } finally {
            game.closeScreen();
            game.command("kill @e[type=" + boat + "]");
            game.command("kill @e[type=item]");
        }
    }

    private static String config(Game game) {
        return game.client(c -> {
            try {
                return Files.readString(c.gameDirectory.toPath().resolve("config/hvoya_sorter.json"), StandardCharsets.UTF_8);
            } catch (IOException e) {
                return "нет файла";
            }
        });
    }

    /** Поле поиска книги рецептов не в списке виджетов старых версий: клавиши мода не должны его перехватывать. */
    static void recipeBook(Game game) {
        place(game, "air");
        messInventory(game);
        game.press("key.inventory");
        game.waitContainer();
        var view = Game.view();
        // Кнопка книги — слева под фигуркой игрока.
        double[] button = game.client(c -> new double[] {view.left() + 114, c.getWindow().getGuiScaledHeight() / 2 - 13});
        game.click(button[0], button[1]);
        game.waitTicks(10);
        double[] field = game.client(c -> new double[] {(c.getWindow().getGuiScaledWidth() - 147) / 2 - 86 + 60,
                (c.getWindow().getGuiScaledHeight() - 166) / 2 + 20});
        game.click(field[0], field[1]);
        // Мышь над инвентарём: если мод перехватит букву, он отсортирует или повесит замок.
        game.container().hover(true, 30);
        var inventory = Items.inventory(game);
        String config = config(game);
        // «;», «'» и «,» — клавиши самого мода: в поле поиска это обычные знаки.
        String bound = game.client(c -> {
            for (var key : c.options.keyMappings) {
                if (key.getName().equals("key.hvoya_sorter.sort")) return key.saveString();
            }
            return "нет";
        });
        game.check(bound.equals("key.keyboard.semicolon"), "сортировка назначена на «;»: " + bound);
        game.type("rio;',");
        game.waitTicks(30);
        game.screenshot("sorter-10-recipe-book");
        game.check(Game.typed().equals("rio;',"), "книга рецептов: в поле поиска набрано «" + Game.typed() + "»");
        game.check(Items.inventory(game).equals(inventory), "книга рецептов: буквы ничего не отсортировали");
        game.check(config(game).equals(config), "книга рецептов: замок не появился");
        // Книгу закрываем той же кнопкой, чтобы она не осталась открытой.
        var now = Game.view();
        game.click(game.client(c -> now.left() + 114), button[1]);
        game.closeScreen();
    }

    private static void minecart(Game game) {
        place(game, "air");
        messInventory(game);
        game.command("summon chest_minecart 0.5 100 2.5");
        fill(game, "chest_minecart");
        game.waitTicks(10);
        try {
            Scenarios.stand(game, 0.5, 0.5, 0.5, 100.4, 2.5);
            game.use();
            game.waitContainer();
            sortOpened(game, "вагонетка");
        } finally {
            game.closeScreen();
            game.command("kill @e[type=chest_minecart]");
            game.command("kill @e[type=item]");
        }
    }

    private static void creative(Game game) {
        place(game, "air");
        messInventory(game);
        var inventory = Items.inventory(game);
        game.command("gamemode creative @a");
        game.waitTicks(10);
        game.press("key.inventory");
        game.waitContainer();
        game.press("key.hvoya_sorter.sort");
        var said = game.drawn();
        game.check(said.stream().anyMatch(t -> Game.isKey(t, "message.hvoya_sorter.no_creative")),
                "творческий инвентарь: мод объясняет, что здесь не сортирует");
        game.screenshot("sorter-9-creative");
        game.waitTicks(20);
        game.check(Items.inventory(game).equals(inventory), "творческий инвентарь: ничего не сдвинулось");
        game.closeScreen();
        game.command("gamemode survival @a");
    }

    /** Сервер сам открывает окно, неотличимое от сундука: щёлкать в нём нельзя. */
    private static void menu(Game game) {
        // Только что открывали настоящий сундук: доверие не должно перейти на следующее окно.
        place(game, "chest[facing=north]");
        messInventory(game);
        open(game);
        game.closeScreen();
        place(game, "air");
        SimpleContainer fake = new SimpleContainer(27);
        game.onServer(server -> {
            fake.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 10));
            fake.setItem(5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            fake.setItem(9, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 20));
            Game.player(server).openMenu(new SimpleMenuProvider(
                    (id, inventory, player) -> ChestMenu.threeRows(id, inventory, fake),
                    Component.translatable("container.chest")));
        });
        game.waitContainer();
        var inventory = Items.inventory(game);
        var box = Items.opened(game);
        game.check(buttons(game, "⇅").isEmpty() && buttons(game, "↓").isEmpty(), "чужое меню: кнопок мода нет");
        game.container().hover(false, 0);
        game.press("key.hvoya_sorter.sort");
        var said = game.drawn();
        game.check(said.stream().anyMatch(t -> Game.isKey(t, "message.hvoya_sorter.not_storage")),
                "чужое меню: мод сказал, что не будет здесь щёлкать");
        game.press("key.hvoya_sorter.deposit");
        game.waitTicks(40);
        game.screenshot("sorter-7-server-menu");
        game.check(Items.opened(game).equals(box) && Items.inventory(game).equals(inventory),
                "чужое меню: после клавиш ничего не сдвинулось: " + Items.opened(game));
        game.closeScreen();
    }
}
