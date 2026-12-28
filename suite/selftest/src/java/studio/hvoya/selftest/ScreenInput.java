package studio.hvoya.selftest;

import net.minecraft.client.Minecraft;

/** Отдельные нажатия мыши для сценариев: Game.click жмёт только левую кнопку. */
public final class ScreenInput {
    private ScreenInput() {
    }

    public static void mouse(Minecraft client, double x, double y) {
        Compat.mouse(client, x, y);
    }

    public static void button(Minecraft client, int button, int action) {
        Compat.button(client, button, action);
    }
}
