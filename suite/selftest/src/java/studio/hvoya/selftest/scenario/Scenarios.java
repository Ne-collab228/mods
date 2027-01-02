package studio.hvoya.selftest.scenario;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import studio.hvoya.selftest.Game;

/** Список сценариев и общая площадка высоко в воздухе: стоят на y=100, пол — y=99. */
public final class Scenarios {
    private Scenarios() {
    }

    public static void run(String name, Game game) {
        // Имена и клики в тесте рассчитаны на русский язык (play.py ставит его в options.txt).
        if (!game.client(c -> c.options.languageCode).equals("ru_ru")) {
            game.onClient(c -> {
                c.options.languageCode = "ru_ru";
                c.getLanguageManager().setSelected("ru_ru");
                c.reloadResourcePacks();
            });
            game.waitFor("перезагрузка ресурсов", c -> !Game.loading(c), 120);
        }
        game.onClient(c -> c.options.pauseOnLostFocus = false);
        switch (name) {
            case "menu" -> Menu.run(game);
            case "sorter" -> Sorter.run(game);
            case "sorter-twice" -> Sorter.twiceAgain(game);
            //? if <26.1
            case "hud" -> Hud.run(game);
            case "finder" -> Finder.run(game);
            case "farmer" -> Farmer.run(game);
            case "farmer-more" -> Farmer.more(game);
            case "farmer-home" -> Farmer.homeAgain(game);
            case "farmer-fields" -> Farmer.fieldsScenario(game);
            case "farmer-long" -> Farmer.longScenario(game);
            // Один переход почти на всю дальность, для разбора.
            case "farmer-61" -> Farmer.longScenario(game, new int[][] {{0, -50}}, false);
            case "together" -> Together.run(game);
            case "hud-restart" -> Hud.restart(game);
            case "upgrade-old" -> Upgrade.old(game);
            case "upgrade-new" -> Upgrade.fresh(game);
            //? end
            case "lyra" -> Lyra.run(game);
            default -> game.check(false, "неизвестный сценарий: " + name);
        }
    }

    /** Мод, ради которого запущен сценарий, должен быть загружен: узнаём по его клавише. */
    static boolean loaded(Game game, String key) {
        boolean there = game.hasKey(key);
        game.check(there, "мод загружен и завёл клавишу " + key);
        return there;
    }

    /** Ровная каменная площадка 25×25 на высоте, игрок в середине, выживание. */
    static void stage(Game game) {
        game.step("площадка");
        game.command("gamemode creative @a");
        game.command("tp @a 0.5 101 0.5 0 0");
        game.waitTicks(40);
        game.command("fill -12 99 -12 12 99 12 stone");
        game.command("fill -12 100 -12 12 106 12 air");
        game.command("kill @e[type=item]");
        game.command("gamemode survival @a");
        game.command("clear @a");
        game.command("tp @a 0.5 100 0.5 0 0");
        game.waitTicks(30);
    }

    /**
     * Ставит игрока в x, z на площадке и поворачивает взглядом в точку. Углы считаются сами: «tp … facing»
     * из консоли целится от ног, и взгляд прошёл бы мимо.
     */
    static void stand(Game game, double x, double z, double lookX, double lookY, double lookZ) {
        double dx = lookX - x, dy = lookY - (100 + 1.62), dz = lookZ - z;
        double yaw = Math.toDegrees(Math.atan2(-dx, dz));
        double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        game.command(String.format(Locale.ROOT, "tp @a %.3f 100 %.3f %.2f %.2f", x, z, yaw, pitch));
        game.waitTicks(10);
    }

    static boolean screenIs(Minecraft c, String simpleName) {
        return Game.screen(c) != null && Game.screen(c).getClass().getName().endsWith("." + simpleName);
    }
}
