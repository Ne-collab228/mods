package studio.hvoya.lyra.screen;

import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import studio.hvoya.lyra.Gfx;
import studio.hvoya.lyra.LyraConfig;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.Wave;

/** «Моя волна» и её настройки: имена значений — из Lyra. */
final class WaveTab extends Tab {
    private static final String[] ACTIVITY = {"WAKE_UP", "ROAD", "WORK", "WORKOUT", "SLEEP"};
    private static final String[] MOOD = {"ENERGETIC", "HAPPY", "CALM", "SAD"};
    private static final String[] CHARACTER = {"FAVORITE", "DISCOVER", "POPULAR"};
    private static final String[] LANGUAGE = {"RUSSIAN", "FOREIGN", "INSTRUMENTAL"};

    @Override
    void draw(PlayerScreen s, int x, int y, int w, int h) {
        Gfx gfx = s.gfx;
        LyraConfig config = s.mod.config();
        follow(s, config);
        gfx.text(Component.translatable("lyra.wave.title").getString(), x + 3, y + 7, Gfx.Type.TITLE,
                PlayerScreen.WHITE);
        boolean set = !(config.activity + config.mood + config.character + config.language).isEmpty();
        if (set) {
            String reset = Component.translatable("lyra.wave.reset").getString();
            int rw = gfx.width(reset, Gfx.Type.BOLD);
            int rx = x + w - rw - 8;
            gfx.text(reset, rx, y + 7, Gfx.Type.BOLD, PlayerScreen.ACCENT);
            s.hit(rx - 3, y, rw + 6, 14, (button, mx, my) -> {
                config.activity = config.mood = config.character = config.language = "";
                s.mod.save();
            });
        }
        int top = y + 16, view = h - 16 - 24;
        Session.Scroll scroll = s.session.waveScroll;
        int offset = scroll.step();
        s.wheel(x, top, w, view, scroll);
        s.clip(x, top, w, view);
        int line = top - offset;
        line = group(s, "activity", ACTIVITY, config.activity, v -> config.activity = v, x, line, w);
        line = group(s, "mood", MOOD, config.mood, v -> config.mood = v, x, line, w);
        line = group(s, "character", CHARACTER, config.character, v -> config.character = v, x, line, w);
        line = group(s, "language", LANGUAGE, config.language, v -> config.language = v, x, line, w);
        int end = line + offset;
        scroll.max = Math.max(0, end - top - view);
        s.unclip();
        s.scrollbar(x + w - 3, top, view, scroll);
        String apply = Component.translatable("lyra.wave.apply").getString();
        int bw = Math.min(w - 8, Math.max(160, gfx.width(apply, Gfx.Type.BOLD) + 40));
        // Сразу под настройками, а если они не помещаются — внизу.
        s.chip(x + (w - bw) / 2, Math.min(y + h - 20, end + 4), bw, 19, apply, Gfx.Type.BOLD, true, () -> s.model().request("wave",
                Model.params("activity", config.activity, "mood", config.mood,
                        "character", config.character, "language", config.language), result -> {
                    if (result.ok()) s.toast(Component.translatable("lyra.wave.on"));
                    else s.mod.report(result);
                }));
    }

    /** Что выбрано в самой Lyra (state.wave), то и показываем; старая Lyra этого не присылает. */
    private static void follow(PlayerScreen s, LyraConfig config) {
        Wave wave = s.model().state().wave();
        if (wave == null || wave.equals(s.session.seenWave)) return;
        s.session.seenWave = wave;
        config.activity = wave.activity();
        config.mood = wave.mood();
        config.character = wave.character();
        config.language = wave.language();
        s.mod.save();
    }

    private static int group(PlayerScreen s, String name, String[] values, String chosen, Consumer<String> set, int x,
                             int y, int w) {
        Gfx gfx = s.gfx;
        gfx.text(Component.translatable("lyra.wave." + name).getString(), x + 3, y + 6, Gfx.Type.SMALL,
                PlayerScreen.GREY);
        y += 13;
        int cx = x + 1;
        for (String value : values) {
            String label = Component.translatable("lyra.wave." + value.toLowerCase(Locale.ROOT)).getString();
            int cw = gfx.width(label, Gfx.Type.BODY) + 14;
            if (cx + cw > x + w - 5) {
                cx = x + 1;
                y += 18;
            }
            boolean on = value.equals(chosen);
            s.chip(cx, y, cw, 15, label, Gfx.Type.BODY, on, () -> {
                set.accept(on ? "" : value);
                s.mod.save();
            });
            cx += cw + 3;
        }
        return y + 20;
    }
}
