package studio.hvoya.core;

import net.minecraft.client.gui.__GRAPHICS__;

/**
 * Единственное место, откуда рисуется HUD. Зовётся перед полоской босса: боковая таблица, субтитры, чат
 * и список игроков игра рисует позже, поэтому они оказываются сверху. Public — ради миксина.
 */
public final class HudHook {
    private HudHook() {
    }

    public static void draw(__GRAPHICS__ graphics) {
        HvoyaMod mod = HvoyaMod.instance();
        if (mod == null || HvoyaMod.hudHidden()) return;
        Draw draw = new Draw(graphics);
        mod.hud(draw);
        draw.sink();
    }
}
