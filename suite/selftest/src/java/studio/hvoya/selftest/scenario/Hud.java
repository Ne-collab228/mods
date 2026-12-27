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
        game.part("клавиша скрытия", () -> hide(game));
        game.part("хитбоксы F3+B", () -> hitboxes(game));
        game.part("чат в низком окне", () -> chat(game));
        game.part("Tab со списком игроков", () -> tab(game));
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
        game.command("time set night");
        game.waitTicks(30);
        texts = game.drawn();
        game.check("[9:10]".equals(args(texts, "hud.hvoya_hud.dawn")),
                "после «time set night» до рассвета 9:10: " + args(texts, "hud.hvoya_hud.dawn"));
        game.check(Game.missingKeys(texts, "hvoya_hud").isEmpty(), "переводы на месте " + Game.missingKeys(texts, "hvoya_hud"));
        game.screenshot("hud-2-night");
        game.command("time set noon");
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
                var chat = c.gui.getChat();
                double bottom = c.getWindow().getGuiScaledHeight() - 40;
                return new double[] {0, bottom - Math.min(chat.getHeight(), 25 * 9), chat.getWidth() + 8, bottom};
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
        game.check(!has(texts, "XYZ 0 100 0") && args(texts, "hud.hvoya_hud.facing") == null, "J прячет HUD");
        game.screenshot("hud-5-hidden");
        game.press("key.hvoya_hud.toggle");
        game.waitTicks(10);
        game.check(has(game.drawn(), "XYZ 0 100 0"), "J возвращает HUD");
    }
}
