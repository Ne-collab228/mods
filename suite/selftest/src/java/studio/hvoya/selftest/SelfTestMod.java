package studio.hvoya.selftest;

import net.minecraft.client.Minecraft;
import studio.hvoya.core.ContainerView;
import studio.hvoya.core.HvoyaMod;

/**
 * Проверка модов Hvoya в настоящей игре. Игрокам не поставляется. Сценарий называет -Dhvoya.test;
 * без него мод не делает ничего. Итог — в selftest.txt в папке игры.
 */
public class SelfTestMod extends HvoyaMod {
    private final String scenario = System.getProperty("hvoya.test", "");
    private Game game;
    private static ContainerView view;

    @Override
    protected void tick(Minecraft client) {
        if (scenario.isEmpty()) return;
        if (game == null) {
            // Ждём конца загрузки: первым может быть не только главное меню.
            if (Compat.loading(client) || Compat.screen(client) == null) return;
            game = new Game(client, scenario);
            game.launch();
        }
        game.onTick();
    }

    @Override
    protected void containerOpened(ContainerView opened) {
        view = opened;
    }

    /** Последнее открытое окно с ячейками: по нему тест узнаёт, где ячейки на экране. */
    static ContainerView view() {
        return view;
    }
}
