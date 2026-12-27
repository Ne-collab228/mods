package studio.hvoya.finder.screen;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.core.SettingsScreen;
import studio.hvoya.finder.FinderMod;
import studio.hvoya.finder.logic.Settings;

/** Настройки поверх общего окна из core. */
public final class OptionsScreen {
    private static final List<Integer> TIMES = List.of(10, 30, 60, 120, 300, 0);
    private static final List<Integer> RADII = List.of(32, 64, 128, 256, 1000, 0);
    private static final List<Integer> COLORS = List.of(0x4FB36A, 0xFFFFFF, 0xFFD83D, 0xFF5555, 0x55DDFF, 0xFF55FF);
    private static final List<String> COLOR_NAMES = List.of("green", "white", "yellow", "red", "aqua", "pink");

    private OptionsScreen() {
    }

    public static Screen create(Screen parent) {
        FinderMod mod = FinderMod.instance();
        Settings s = mod.settings();
        SettingsScreen screen = new SettingsScreen(Component.translatable("screen.hvoya_finder.settings"), parent,
                mod::saveSettings);
        screen.choice(text("time"), TIMES, () -> s.highlightSeconds, v -> s.highlightSeconds = v,
                v -> v == 0 ? text("until_off") : Component.translatable("option.hvoya_finder.seconds", v));
        screen.choice(text("color"), COLORS, () -> s.color, v -> s.color = v, v -> {
            int i = COLORS.indexOf(v);
            return text("color." + (i < 0 ? "own" : COLOR_NAMES.get(i)));
        });
        screen.choice(text("radius"), RADII, () -> s.radius, v -> s.radius = v,
                v -> v == 0 ? text("everywhere") : Component.translatable("option.hvoya_finder.blocks", v));
        screen.toggle(text("slots"), () -> s.highlightSlots, v -> s.highlightSlots = v);
        screen.toggle(text("remember"), () -> s.remember, v -> s.remember = v);
        screen.toggle(text("named"), () -> s.namedOnServers, v -> s.namedOnServers = v);
        screen.note(text("named.note1"));
        screen.note(text("named.note2"));
        // Из главного меню мира нет, и забывать нечего.
        if (Minecraft.getInstance().level != null) {
            screen.button(text("forget"), () -> HvoyaMod.open(new ConfirmScreen(yes -> {
                if (yes) mod.forgetWorld();
                HvoyaMod.open(screen);
            }, text("forget"), text("forget.confirm"))));
        }
        return screen;
    }

    private static Component text(String key) {
        return Component.translatable("option.hvoya_finder." + key);
    }
}
