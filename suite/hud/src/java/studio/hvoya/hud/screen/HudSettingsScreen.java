package studio.hvoya.hud.screen;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.core.SettingsScreen;
import studio.hvoya.hud.Harvest;
import studio.hvoya.hud.HudConfig;
import studio.hvoya.hud.HudMod;
import studio.hvoya.hud.HudView;
import studio.hvoya.hud.Widget;
import studio.hvoya.hud.logic.Layout;

/** Настройки: что показывать, где и как. Кнопки идут по две в ряд: блок и его место. */
public class HudSettingsScreen extends SettingsScreen {
    private final HudMod mod;

    public HudSettingsScreen(HudMod mod, Screen parent) {
        super(Component.translatable("screen.hvoya_hud.settings"), parent, mod::save);
        this.mod = mod;
        HudConfig config = mod.config();
        toggle(name("visible"), () -> config.visible, v -> config.visible = v);
        button(Component.translatable("screen.hvoya_hud.editor"),
                () -> HvoyaMod.open(new PositionScreen(mod, this)));
        for (Widget widget : Widget.values()) {
            toggle(widget.title(), () -> config.enabled(widget), v -> {
                switch (widget) {
                    case COORDS -> config.coords = v;
                    case DAWN -> config.dawn = v;
                    case HARVEST -> config.harvest = v;
                    case DURABILITY -> config.durability = v;
                }
            });
            choice(widget.title(), List.of(Layout.Anchor.values()),
                    () -> config.place(widget).anchor(), anchor -> place(widget, anchor),
                    anchor -> Component.translatable("anchor.hvoya_hud." + anchor.name().toLowerCase(Locale.ROOT)));
        }
        toggle(name("other_dimension"), () -> config.otherDimension, v -> config.otherDimension = v);
        toggle(name("dawn_always"), () -> config.dawnAlways, v -> config.dawnAlways = v);
        toggle(name("warning"), () -> config.warning, v -> config.warning = v);
        slider(name("threshold"), 1, 50, 1, () -> config.threshold, v -> config.threshold = v, HudSettingsScreen::percent);
        slider(name("scale"), 50, 200, 10, () -> config.scale, v -> config.scale = v, HudSettingsScreen::percent);
        toggle(name("background"), () -> config.background, v -> config.background = v);
        toggle(name("shadow"), () -> config.shadow, v -> config.shadow = v);
        button(Component.translatable("screen.hvoya_hud.reset_harvest"), Harvest.WINDOW::reset);
        button(Component.translatable("screen.hvoya_hud.reset_all"), () -> HvoyaMod.open(new ConfirmScreen(yes -> {
            if (yes) mod.resetSettings();
            // Новый экран: старый держит в кнопках прежние настройки.
            HvoyaMod.open(yes ? new HudSettingsScreen(mod, parent) : this);
        }, Component.translatable("screen.hvoya_hud.reset_title"),
                Component.translatable("screen.hvoya_hud.reset_text"))));
    }

    private void place(Widget widget, Layout.Anchor anchor) {
        HudConfig config = mod.config();
        Minecraft client = Minecraft.getInstance();
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        config.place(widget, Layout.switchTo(anchor, config.place(widget), config.freePlaces.get(widget),
                current(client, widget, screenW, screenH), screenW, screenH));
    }

    /** Где блок сейчас на экране: как в игре, а если его там нет — как в редакторе. */
    private Layout.Rect current(Minecraft client, Widget widget, int screenW, int screenH) {
        for (boolean sample : new boolean[] {false, true}) {
            List<HudView.Panel> panels = HudView.panels(client, mod.config(), mod.clock(), sample);
            List<Layout.Rect> rects = HudView.layout(panels, mod.config(), screenW, screenH);
            for (int i = 0; i < panels.size(); i++) {
                if (panels.get(i).widget() == widget) return rects.get(i);
            }
        }
        return null;
    }

    private static Component percent(int value) {
        return Component.literal(value + "%");
    }

    private static Component name(String key) {
        return Component.translatable("option.hvoya_hud." + key);
    }
}
