package studio.hvoya.lyra.screen;

import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.core.SettingsScreen;
import studio.hvoya.lyra.LyraConfig;
import studio.hvoya.lyra.LyraMod;
import studio.hvoya.lyra.logic.Place;

/** Настройки из плеера, Mod Menu и списка модов. */
public final class LyraSettingsScreen extends SettingsScreen {
    public LyraSettingsScreen(LyraMod mod, Screen parent) {
        super(Component.translatable("screen.hvoya_lyra.settings"), parent, mod::save);
        button(Component.translatable("lyra.option.open"), () -> HvoyaMod.open(new PlayerScreen(mod, this)));
        button(Component.translatable("lyra.option.place"), () -> HvoyaMod.open(new MiniPositionScreen(mod, this)));
        toggle(name("mini"), () -> mod.config().mini, v -> mod.config().mini = v);
        toggle(name("playing"), () -> mod.config().onlyPlaying, v -> mod.config().onlyPlaying = v);
        slider(name("scale"), 50, 200, 25, () -> mod.config().scale, v -> mod.config().scale = v,
                v -> Component.literal(v + "%"));
        slider(name("opacity"), 30, 100, 10, () -> mod.config().opacity, v -> mod.config().opacity = v,
                v -> Component.literal(v + "%"));
        toggle(name("cover"), () -> mod.config().cover, v -> mod.config().cover = v);
        toggle(name("artist"), () -> mod.config().artist, v -> mod.config().artist = v);
        toggle(name("progress"), () -> mod.config().progress, v -> mod.config().progress = v);
        toggle(name("buttons"), () -> mod.config().buttons, v -> mod.config().buttons = v);
        choice(name("corner"), Arrays.asList(Place.Anchor.values()), () -> mod.config().spot.anchor(), anchor -> {
            LyraConfig config = mod.config();
            if (anchor != Place.Anchor.FREE) config.spot = Place.Spot.corner(anchor);
            else config.spot = config.freeSpot != null ? config.freeSpot : new Place.Spot(anchor, 0.5, 0);
        }, anchor -> Component.translatable("lyra.corner." + anchor.name().toLowerCase(Locale.ROOT)));
        button(Component.translatable("lyra.option.reset"), () -> {
            mod.resetSettings();
            HvoyaMod.open(new LyraSettingsScreen(mod, parent));
        });
        note(Component.translatable("lyra.option.note"));
    }

    private static Component name(String key) {
        return Component.translatable("lyra.option." + key);
    }
}
