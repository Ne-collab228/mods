//? if <26.1
package studio.hvoya.selftest.scenario;

import java.util.Arrays;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import studio.hvoya.selftest.Game;

/** Блоки на экране, время до рассвета, прочность, счётчик урожая, клавиша скрытия. */
final class Hud {
    private Hud() {
    }

    static void run(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_hud.toggle")) return;
        game.createWorld();
        Scenarios.stage(game);
        game.part("координаты и рассвет", () -> time(game));
        game.part("прочность", () -> durability(game));
        game.part("урожай", () -> harvest(game));
        game.part("блок, возвращённый сервером", () -> putBack(game));
        game.part("творческий режим не считается", () -> creative(game));
        game.part("урожай, который собирает Farmer", () -> farmer(game));
        game.part("полоска босса и боковая таблица", () -> bossAndSidebar(game));
        game.part("клавиша скрытия", () -> hide(game));
        game.part("F1", () -> f1(game));
        game.part("хитбоксы F3+B", () -> hitboxes(game));
        game.part("чат в низком окне", () -> chat(game));
        game.part("Tab со списком игроков", () -> tab(game));
        game.part("чат поверх блока HUD", () -> chatOver(game));
        game.part("сброс всех настроек", () -> reset(game));
    }

    /** Подстановки перевода key из нарисованного или null, если такой надписи нет. */
    private static String args(List<Component> texts, String key) {
        for (Component text : texts) {
            if (text.getContents() instanceof TranslatableContents t && t.getKey().equals(key)) {
                return Arrays.toString(t.getArgs());
            }
        }
        return null;
    }

    private static boolean has(List<Component> texts, String literal) {
        return texts.stream().anyMatch(t -> t.getString().equals(literal));
    }

    private static void time(Game game) {
        List<Component> texts = game.drawn();
        game.check(has(texts, "XYZ 0 100 0"), "координаты нарисованы");
        game.check(args(texts, "hud.hvoya_hud.facing") != null && args(texts, "hud.hvoya_hud.nether") != null,
                "направление и координаты Нижнего мира нарисованы");
        game.check(args(texts, "hud.hvoya_hud.dawn") == null, "днём времени до рассвета нет");
        game.screenshot("hud-1-day");
        // Время в тестовом мире стоит: таймера не должно быть и ночью.
        game.command("time set night");
        game.waitTicks(100);
        texts = game.drawn();
        game.check(args(texts, "hud.hvoya_hud.dawn") == null,
                "при остановленном суточном цикле таймер спрятан: " + args(texts, "hud.hvoya_hud.dawn"));
        cycle(game, true);
        try {
            game.waitTicks(60);
            game.command("time set night");
            // Пока пакет о новом времени не дошёл, на экране прежнее число: ждём и берём последнюю надпись.
            game.waitTicks(20);
            texts = game.drawn();
            List<Component> newest = new java.util.ArrayList<>(texts);
            java.util.Collections.reverse(newest);
            String left = args(newest, "hud.hvoya_hud.dawn");
            // «time set night» — 13000, до рассвета 9:10; под нагрузкой сервер успевает уйти на несколько секунд
            // вперёд, поэтому сверяем с тем временем мира, что у клиента сразу после съёмки надписей.
            long time = game.client(c -> c.level.getDayTime()) % 24000;
            long wanted = (24000 - time + 19) / 20;
            int shown = seconds(left);
            game.check(Math.abs(shown - wanted) <= 1 && shown <= 550 && shown > 520,
                    "после «time set night» до рассвета " + left + ", по времени мира " + wanted + " с");
            game.check(Game.missingKeys(texts, "hvoya_hud").isEmpty(),
                    "переводы на месте " + Game.missingKeys(texts, "hvoya_hud"));
            game.screenshot("hud-2-night");
        } finally {
            cycle(game, false);
            game.command("time set noon");
        }
    }

    /** «[9:07]» в секундах; без надписи — -1. */
    private static int seconds(String args) {
        if (args == null) return -1;
        String[] parts = args.substring(1, args.length() - 1).split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    static void cycle(Game game, boolean on) {
        game.command("gamerule " + Game.rule("doDaylightCycle", "advance_time") + " " + on);
    }

    /** F1 прячет весь интерфейс, и HUD вместе с ним. */
    private static void f1(Game game) {
        game.pressCode(290);
        try {
            game.waitTicks(10);
            var texts = game.drawn();
            game.screenshot("hud-12-f1");
            game.check(texts.stream().noneMatch(Hud::ours), "F1 прячет HUD");
        } finally {
            game.pressCode(290);
        }
        game.waitTicks(10);
        game.check(game.drawn().stream().anyMatch(Hud::ours), "F1 ещё раз — HUD вернулся");
    }

    /**
     * Закрытый чат рисуется поверх блока HUD: под его полупрозрачной подложкой белого и яркого цвета
     * в цифрах прочности не остаётся. Блок прочности ставится вниз слева кнопкой настроек.
     */
    private static void chatOver(Game game) {
        game.command("clear @a");
        game.onServer(server -> {
            var inventory = Game.player(server).getInventory();
            var items = new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.IRON_HELMET,
                    net.minecraft.world.item.Items.IRON_CHESTPLATE, net.minecraft.world.item.Items.IRON_LEGGINGS,
                    net.minecraft.world.item.Items.IRON_BOOTS};
            for (int i = 0; i < items.length; i++) inventory.setItem(39 - i, new ItemStack(items[i]));
            inventory.setItem(0, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
            inventory.setItem(40, new ItemStack(net.minecraft.world.item.Items.IRON_SHOVEL));
        });
        game.press("key.hvoya_hud.settings");
        anchor(game, "widget.hvoya_hud.durability", "anchor.hvoya_hud.bottom_left");
        game.clickButton("gui.done");
        game.waitNoScreen();
        // Старые сообщения уходят с экрана за десять секунд.
        game.waitTicks(220);
        var lines = game.drawnAt().stream().filter(l -> l.text().getString().matches("[0-9]+")
                && l.y1() > 232 && l.y2() < 318 && l.x1() < 60).toList();
        game.check(!lines.isEmpty(), "цифры прочности стоят там, где бывает чат: " + lines);
        if (lines.isEmpty()) return;
        var first = lines.get(0);
        var clean = game.screenshot("hud-13-under-chat-before");
        int before = game.bright(clean, first);
        for (int i = 0; i < 12; i++) game.command("tellraw @a \".\"");
        game.waitTicks(10);
        var covered = game.screenshot("hud-14-under-chat");
        int after = game.bright(covered, first);
        game.check(before > 0 && after == 0, "чат лежит поверх блока HUD (ярких точек в цифре было " + before
                + ", под чатом " + after + ")");
    }

    /** Две кнопки с одним названием: блок и его место; нужна вторая. */
    private static void anchor(Game game, String widget, String value) {
        for (int i = 0; i < 12; i++) {
            var button = game.client(c -> Game.widgets(c).stream()
                    .filter(w -> Game.isKey(w.getMessage(), widget)
                            && Game.valueKey(w.getMessage()).startsWith("anchor."))
                    .findFirst().orElse(null));
            if (button == null) {
                game.click(game.literal(">").get(0));
                continue;
            }
            if (game.client(c -> Game.valueKey(button.getMessage())).equals(value)) return;
            game.click(button);
        }
        throw new AssertionError("место блока " + widget + " не встало в " + value);
    }

    private static void durability(Game game) {
        game.command("clear @a");
        game.onServer(server -> {
            ItemStack pickaxe = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
            pickaxe.setDamageValue(100);
            Game.player(server).getInventory().setItem(0, pickaxe);
        });
        game.waitTicks(20);
        List<Component> texts = game.drawn();
        game.check(has(texts, "150"), "прочность повреждённой кирки (150) нарисована");
        game.onServer(server -> Game.player(server).getInventory().getItem(0).setDamageValue(240));
        game.waitTicks(10);
        texts = game.drawn();
        game.check(has(texts, "10"), "после износа показано 10");
        game.check(args(texts, "message.hvoya_hud.low") != null, "предупреждение о малой прочности");
        game.screenshot("hud-3-durability");
    }

    private static void harvest(Game game) {
        game.command("clear @a");
        for (int x = -2; x <= 2; x++) {
            game.command("setblock " + x + " 99 2 farmland[moisture=7]");
            game.command("setblock " + x + " 100 2 wheat[age=" + (x < 1 ? 7 : 2) + "]");
        }
        game.waitTicks(10);
        game.check(args(game.drawn(), "hud.hvoya_hud.harvest") == null, "пока ничего не собрано, счётчика нет");
        // Сначала незрелые: они не считаются.
        for (int x = 2; x >= 1; x--) breakCrop(game, x, 100.15);
        // Счётчик ждёт ответа сервера, поэтому даём ему время.
        game.waitTicks(100);
        game.check(args(game.drawn(), "hud.hvoya_hud.harvest") == null, "незрелые не считаются");
        for (int x = -2; x <= 0; x++) breakCrop(game, x, 100.4);
        String counter = awaitCounter(game, "[3, 3]");
        game.waitTicks(60);
        List<Component> texts = game.drawn();
        game.check("[3, 3]".equals(counter) && "[3, 3]".equals(args(texts, "hud.hvoya_hud.harvest")),
                "три спелых — счётчик [3, 3]: " + args(texts, "hud.hvoya_hud.harvest"));
        game.screenshot("hud-4-harvest");
    }

    /** Ждёт нужных чисел в строке урожая не дольше десяти секунд; возвращает то, что нарисовано. */
    private static String awaitCounter(Game game, String wanted) {
        String seen = null;
        for (int i = 0; i < 15 && !wanted.equals(seen); i++) seen = args(game.drawn(), "hud.hvoya_hud.harvest");
        return seen;
    }

    /** Сервер не дал сломать и сразу вернул блок: это не урожай. */
    private static void putBack(Game game) {
        game.command("setblock 0 99 2 farmland[moisture=7]");
        game.command("setblock 0 100 2 wheat[age=7]");
        game.waitTicks(10);
        String before = args(game.drawn(), "hud.hvoya_hud.harvest");
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100.4, 2.5);
        game.attack();
        game.command("setblock 0 100 2 wheat[age=7]");
        game.waitTicks(100);
        String after = args(game.drawn(), "hud.hvoya_hud.harvest");
        game.check(java.util.Objects.equals(before, after),
                "сломанное и тут же возвращённое сервером не считается: было " + before + ", стало " + after);
    }

    private static String counter(Game game) {
        return args(game.drawn(), "hud.hvoya_hud.harvest");
    }

    private static void creative(Game game) {
        game.command("setblock 0 99 2 farmland[moisture=7]");
        game.command("setblock 0 100 2 wheat[age=7]");
        game.command("gamemode creative @a");
        try {
            game.waitTicks(10);
            String before = counter(game);
            breakCrop(game, 0, 100.4);
            game.waitTicks(100);
            String after = counter(game);
            game.check(java.util.Objects.equals(before, after),
                    "сломанное в творческом режиме не считается: было " + before + ", стало " + after);
        } finally {
            game.command("gamemode survival @a");
            game.command("kill @e[type=item]");
        }
    }

    /** Шесть спелых клеток Farmer собирает и сажает заново; счётчик должен вырасти ровно на шесть. */
    private static void farmer(Game game) {
        if (!game.hasKey("key.hvoya_farmer.toggle")) {
            game.check(false, "для этой части нужен jar Farmer: он не загружен");
            return;
        }
        game.command("clear @a");
        game.command("kill @e[type=item]");
        Items.give(game, 0, net.minecraft.world.item.Items.WHEAT_SEEDS, 64);
        game.command("fill -2 100 2 2 100 2 air");
        game.command("fill -1 99 1 1 99 2 farmland[moisture=7]");
        Scenarios.stand(game, 0.5, 0.5, 0.5, 100, 2);
        int[] before = numbers(counter(game));
        game.command("fill -1 100 1 1 100 2 wheat[age=7]");
        game.press("key.hvoya_farmer.toggle");
        game.waitTicks(200);
        game.press("key.hvoya_farmer.toggle");
        int replanted = game.server(s -> {
            int cells = 0;
            for (int x = -1; x <= 1; x++) {
                for (int z = 1; z <= 2; z++) {
                    var state = Game.overworld(s).getBlockState(new net.minecraft.core.BlockPos(x, 100, z));
                    if (state.is(net.minecraft.world.level.block.Blocks.WHEAT)
                            && state.getValue(net.minecraft.world.level.block.CropBlock.AGE) == 0) cells++;
                }
            }
            return cells;
        });
        game.check(replanted == 6, "Farmer собрал и засадил шесть клеток (засажено " + replanted + ")");
        game.waitTicks(60);
        int[] after = numbers(counter(game));
        game.check(after[1] - before[1] == 6, "урожай, собранный Farmer, посчитан: было " + before[1]
                + ", стало " + after[1]);
        game.screenshot("hud-10-farmer");
    }

    /** «[час, всего]» из строки урожая; без строки — нули. */
    private static int[] numbers(String args) {
        if (args == null) return new int[2];
        String[] parts = args.substring(1, args.length() - 1).split(", ");
        return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[1])};
    }

    /** HUD рисуется раньше полоски босса и таблицы, то есть под ними, и не пропадает рядом с ними. */
    private static void bossAndSidebar(Game game) {
        game.command("bossbar add test:bar \"Boss\"");
        game.command("bossbar set test:bar players @a");
        game.command("scoreboard objectives add side dummy \"Sidebar\"");
        game.command("scoreboard objectives setdisplay sidebar side");
        game.command("scoreboard players set Hvoya side 5");
        try {
            game.waitTicks(20);
            List<String> shown = game.drawn().stream().map(Component::getString).toList();
            int hud = shown.indexOf("XYZ 0 100 0");
            if (hud < 0) {
                for (int i = 0; i < shown.size() && hud < 0; i++) if (shown.get(i).startsWith("XYZ ")) hud = i;
            }
            int boss = shown.indexOf("Boss");
            int side = shown.indexOf("Sidebar");
            game.check(hud >= 0 && boss >= 0 && side >= 0, "на экране и HUD, и полоска босса, и таблица: "
                    + hud + ", " + boss + ", " + side);
            game.check(hud < boss && hud < side, "HUD нарисован раньше полоски босса и таблицы (порядок "
                    + hud + ", " + boss + ", " + side + ")");
            game.screenshot("hud-11-boss-sidebar");
        } finally {
            game.command("bossbar remove test:bar");
            game.command("scoreboard objectives remove side");
        }
    }

    /** В одиночной игре список игроков показывается, только если для него есть счёт. */
    private static void tab(Game game) {
        game.command("scoreboard objectives add test dummy");
        game.command("scoreboard objectives setdisplay list test");
        game.waitTicks(10);
        game.hold(258);
        try {
            game.waitTicks(10);
            var texts = game.drawn();
            game.screenshot("hud-8-tab");
            game.check(!has(texts, "XYZ 0 100 0"), "пока список игроков на экране (Tab), HUD спрятан");
        } finally {
            game.release(258);
            game.command("scoreboard objectives remove test");
        }
        game.waitTicks(10);
        game.check(game.drawn().stream().anyMatch(Hud::ours), "отпустили Tab — HUD вернулся");
    }

    private static boolean coordsSaved(Game game, boolean value) {
        return game.client(c -> {
            try {
                return java.nio.file.Files.readString(c.gameDirectory.toPath().resolve("config/hvoya_hud.json"))
                        .replaceAll("\\s", "").contains("\"coords\":" + value);
            } catch (java.io.IOException e) {
                return false;
            }
        });
    }

    /** Кнопка бывает не на первой странице. */
    private static void pageWith(Game game, String key) {
        for (int i = 0; i < 6 && game.find(key) == null && !game.literal(">").isEmpty(); i++) {
            game.click(game.literal(">").get(0));
        }
    }

    private static void reset(Game game) {
        game.press("key.hvoya_hud.settings");
        game.set("widget.hvoya_hud.coords", false);
        game.check(coordsSaved(game, false), "блок координат выключен и сохранён");
        pageWith(game, "screen.hvoya_hud.reset_all");
        game.clickButton("screen.hvoya_hud.reset_all");
        game.waitTicks(5);
        game.check(game.client(c -> c.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen),
                "«сбросить всё» сначала переспрашивает");
        game.screenshot("hud-9-reset-confirm");
        game.waitTicks(30);
        game.clickButton("gui.no");
        game.check(coordsSaved(game, false), "отказ ничего не меняет");
        pageWith(game, "screen.hvoya_hud.reset_all");
        game.clickButton("screen.hvoya_hud.reset_all");
        game.waitTicks(30);
        game.clickButton("gui.yes");
        game.check(coordsSaved(game, true), "согласие возвращает настройки по умолчанию");
        game.closeScreen();
    }

    private static void breakCrop(Game game, int x, double aimY) {
        Scenarios.stand(game, x + 0.5, 0.5, x + 0.5, aimY, 2.5);
        game.attack();
        game.waitTicks(8);
        boolean broken = game.server(s -> Game.overworld(s).getBlockState(new net.minecraft.core.BlockPos(x, 100, 2)).isAir());
        game.check(broken, "растение " + x + " сломано мышью");
    }

    /** Хитбоксы (F3+B) — не отладочный экран: HUD должен остаться. */
    private static void hitboxes(Game game) {
        game.toggleHitboxes();
        game.check(has(game.drawn(), "XYZ 0 100 0"), "F3+B не прячет HUD");
        game.screenshot("hud-6-hitboxes");
        game.toggleHitboxes();
    }

    private static void chat(Game game) {
        game.onClient(c -> {
            c.options.guiScale().set(3);
            c.resizeDisplay();
        });
        try {
            for (int i = 0; i < 25; i++) game.command("say строка " + i + " длинного разговора в чате, чтобы занять ширину");
            game.waitTicks(10);
            game.pressCode(84); // T
            game.waitFor("чат", c -> c.screen instanceof net.minecraft.client.gui.screens.ChatScreen, 10);
            // Место чата: над строкой ввода, шириной и высотой с его настройки.
            double[] area = game.client(c -> {
                // Размеры открытого чата из настроек: у самого окна чата с 1.21.11 они закрыты.
                int width = net.minecraft.client.gui.components.ChatComponent.getWidth(c.options.chatWidth().get());
                int height = net.minecraft.client.gui.components.ChatComponent.getHeight(
                        c.options.chatHeightFocused().get());
                double bottom = c.getWindow().getGuiScaledHeight() - 40;
                return new double[] {0, bottom - Math.min(height, 25 * 9), width + 8, bottom};
            });
            var covering = game.drawnAt().stream().filter(l -> ours(l.text())
                    && l.overlaps(area[0], area[1], area[2], area[3])).toList();
            game.check(covering.isEmpty(), "открытый чат в низком окне HUD не закрывает: " + covering);
            game.screenshot("hud-7-chat");
            game.closeScreen();
        } finally {
            game.onClient(c -> {
                c.options.guiScale().set(2);
                c.resizeDisplay();
            });
        }
    }

    /** Строка блока HUD. */
    static boolean ours(Component text) {
        if (text.getString().startsWith("XYZ ")) return true;
        return text.getContents() instanceof TranslatableContents t && t.getKey().startsWith("hud.hvoya_hud.");
    }

    /**
     * Выключенный блок остаётся выключенным после перезапуска игры. Запускают дважды в одной папке:
     * первый раз выключает, второй проверяет.
     */
    static void restart(Game game) {
        if (!Scenarios.loaded(game, "key.hvoya_hud.toggle")) return;
        boolean second = game.client(c -> {
            try {
                return java.nio.file.Files.readString(c.gameDirectory.toPath().resolve("config/hvoya_hud.json"))
                        .replaceAll("\\s", "").contains("\"coords\":false");
            } catch (java.io.IOException e) {
                return false;
            }
        });
        game.createWorld();
        Scenarios.stage(game);
        if (second) {
            game.check(!has(game.drawn(), "XYZ 0 100 0"), "второй запуск: выключенный блок координат не вернулся");
            game.screenshot("hud-restart-2");
            return;
        }
        game.press("key.hvoya_hud.settings");
        game.set("widget.hvoya_hud.coords", false);
        game.clickButton("gui.done");
        game.waitNoScreen();
        game.check(!has(game.drawn(), "XYZ 0 100 0"), "первый запуск: блок координат выключен");
        game.note("запустите hud-restart ещё раз в той же папке");
    }

    private static void hide(Game game) {
        Scenarios.stand(game, 0.5, 0.5, 0.5, 101.6, 5);
        game.press("key.hvoya_hud.toggle");
        game.waitTicks(10);
        List<Component> texts = game.drawn();
        game.check(!has(texts, "XYZ 0 100 0") && args(texts, "hud.hvoya_hud.facing") == null, "клавиша скрытия прячет HUD");
        game.screenshot("hud-5-hidden");
        game.press("key.hvoya_hud.toggle");
        game.waitTicks(10);
        game.check(has(game.drawn(), "XYZ 0 100 0"), "клавиша скрытия возвращает HUD");
    }
}
//? end
