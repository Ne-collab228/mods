package studio.hvoya.selftest.scenario;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import studio.hvoya.selftest.Game;

/** Мод загружается, окно настроек открывается клавишей, все страницы рисуются, «Готово» закрывает. */
final class Menu {
    private static final String[] MODS = {"sorter", "hud", "finder", "farmer"};

    private Menu() {
    }

    static void run(Game game) {
        List<String> found = new ArrayList<>();
        for (String mod : MODS) {
            if (game.client(c -> {
                for (KeyMapping key : c.options.keyMappings) {
                    if (key.getName().startsWith("key.hvoya_" + mod + ".")) return true;
                }
                return false;
            })) found.add(mod);
        }
        game.check(!found.isEmpty(), "загружен проверяемый мод: " + found);
        if (found.isEmpty()) return;
        game.createWorld();
        keyConflicts(game);
        for (String mod : found) game.part("настройки " + mod, () -> settings(game, mod));
    }

    static void keyConflicts(Game game) {
        List<String> conflicts = game.client(c -> {
            List<String> result = new ArrayList<>();
            for (KeyMapping mine : c.options.keyMappings) {
                if (!mine.getName().startsWith("key.hvoya_") || mine.isUnbound()) continue;
                for (KeyMapping other : c.options.keyMappings) {
                    // Отладочные клавиши работают только вместе с F3 и не мешают.
                    if (other != mine && !other.getName().startsWith("key.debug.")
                            && other.saveString().equals(mine.saveString())) {
                        result.add(mine.getName() + " и " + other.getName() + " (" + mine.saveString() + ")");
                    }
                }
            }
            return result;
        });
        game.check(conflicts.isEmpty(), "клавиши мода ничего не занимают у игры: " + conflicts);
    }

    static void settings(Game game, String mod) {
        String screen = "screen.hvoya_" + mod + ".settings";
        switch (mod) {
            case "sorter" -> game.press("key.hvoya_sorter.settings");
            case "hud" -> game.press("key.hvoya_hud.settings");
            case "farmer" -> game.press("key.hvoya_farmer.settings");
            default -> {
                // У Finder настройки открываются шестерёнкой из окна поиска.
                game.press("key.hvoya_finder.search");
                game.waitFor("окно поиска", c -> Game.screen(c) != null, 15);
                game.screenshot("menu-finder-search");
                game.click(game.literal("⚙").get(0));
            }
        }
        boolean opened = game.await(c -> Game.screen(c) != null && Game.isKey(Game.screen(c).getTitle(), screen), 15);
        game.check(opened, mod + ": окно настроек открылось");
        if (!opened) return;

        String first = page(game);
        for (int number = 1; number <= 10; number++) {
            List<Component> texts = game.drawn();
            List<String> missing = Game.missingKeys(texts, "hvoya_");
            game.check(!texts.isEmpty() && missing.isEmpty(),
                    mod + ": страница " + number + " нарисована, переводы на месте " + missing);
            List<String> clipped = game.client(c -> Game.widgets(c).stream()
                    .filter(w -> c.font.width(w.getMessage()) > w.getWidth() - 4)
                    .map(w -> w.getMessage().getString() + " (" + c.font.width(w.getMessage()) + " из " + w.getWidth() + ")")
                    .toList());
            game.check(clipped.isEmpty(), mod + ": страница " + number + ", подписи помещаются в кнопки " + clipped);
            game.screenshot("menu-" + mod + "-" + number);
            var next = game.literal(">");
            if (next.isEmpty()) break;
            game.click(next.get(0));
            if (page(game).equals(first)) break;
        }
        game.clickButton("gui.done");
        game.waitTicks(5);
        if (mod.equals("finder")) {
            game.check(game.client(c -> Scenarios.screenIs(c, "SearchScreen")), "finder: «Готово» вернуло в поиск");
            game.closeScreen();
        }
        game.check(game.client(c -> Game.screen(c) == null), mod + ": «Готово» закрыло настройки");
    }

    private static String page(Game game) {
        return game.client(c -> Game.widgets(c).stream().map(w -> w.getMessage().getString()).toList().toString());
    }
}
