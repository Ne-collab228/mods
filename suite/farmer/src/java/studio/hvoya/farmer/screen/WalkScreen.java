package studio.hvoya.farmer.screen;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.farmer.FarmerConfig;
import studio.hvoya.farmer.FarmerMod;

/** Настройки возврата и дверей поверх общего окна из core. */
public final class WalkScreen {
    private static final List<Integer> AFTER = List.of(1, 4, 8, 16, 32);

    private WalkScreen() {
    }

    public static Screen create(Screen parent, FarmerConfig config) {
        studio.hvoya.core.SettingsScreen screen = new studio.hvoya.core.SettingsScreen(
                Component.translatable("screen.hvoya_farmer.walking_title"), parent, config::save);
        screen.toggle(Component.translatable("option.hvoya_farmer.return_when_done"),
                () -> config.returnWhenDone, value -> config.returnWhenDone = value);
        screen.toggle(Component.translatable("option.hvoya_farmer.close_doors"),
                () -> config.closeDoors, value -> config.closeDoors = value);
        screen.choice(Component.translatable("option.hvoya_farmer.return_after"), AFTER,
                () -> config.returnAfter, value -> config.returnAfter = value,
                value -> Component.literal(String.valueOf(value)));

        Minecraft client = Minecraft.getInstance();
        String world = HvoyaMod.worldId(client);
        FarmerConfig.Point point = client.level == null ? null : config.returnPoints.get(world);
        if (point != null) {
            screen.button(Component.translatable("screen.hvoya_farmer.clear_point"), () -> {
                config.returnPoints.remove(world);
                config.save();
                FarmerMod.farmer().pointChanged();
                HvoyaMod.open(create(parent, config));
            });
        }
        screen.note(point == null
                ? Component.translatable("screen.hvoya_farmer.no_point",
                        Component.keybind("key.hvoya_farmer.mark_point"))
                : Component.translatable("screen.hvoya_farmer.point", point.x(), point.y(), point.z()));
        screen.note(Component.translatable("screen.hvoya_farmer.needs_walk"));
        return screen;
    }
}
