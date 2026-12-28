package studio.hvoya.lyra.screen;

import java.util.List;
import net.minecraft.network.chat.Component;
import studio.hvoya.lyra.Gfx;
import studio.hvoya.lyra.logic.Icon;
import studio.hvoya.lyra.logic.Lyrics;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.Protocol;
import studio.hvoya.lyra.logic.Track;

/** Текст песни: звучащая строка ярче и по центру, щелчок по строке перематывает к ней. */
final class LyricsTab extends Tab {
    private static final int LINE = 13;
    private static final int GAP = 6;
    /** Столько после колеса не прокручиваем сами. */
    private static final long HOLD_MS = 4000;

    private long heldUntil;
    private String shown = "";

    @Override
    void scrolled() {
        heldUntil = System.currentTimeMillis() + HOLD_MS;
    }

    @Override
    void draw(PlayerScreen s, int x, int y, int w, int h) {
        Model model = s.model();
        Track track = model.track();
        if (track == null) {
            s.message(x, y, w, h, Icon.NOTE, Component.translatable("lyra.nothing"), null, null, null);
            return;
        }
        Session.Text text = s.session.lyrics.get(track.id());
        if (text == null) text = load(s, track.id());
        if (text.error != null) {
            String id = track.id();
            s.message(x, y, w, h, Icon.NOTE, text.error, null,
                    text.missing ? null : Component.translatable("lyra.retry"), () -> s.session.lyrics.remove(id));
            return;
        }
        if (text.lyrics == null) {
            s.spinner(x + w / 2, y + h / 2);
            return;
        }
        draw(s, x, y, w, h, track.id(), text.lyrics);
    }

    private static Session.Text load(PlayerScreen s, String id) {
        Session.Text text = new Session.Text();
        s.session.lyrics.put(id, text);
        s.model().request("lyrics", Model.params("track", id), result -> {
            if (result.ok()) {
                Lyrics lyrics = Protocol.lyrics(result.body());
                if (!lyrics.lines().isEmpty()) {
                    text.lyrics = lyrics;
                    return;
                }
            }
            text.missing = result.ok() || result.error().equals("not_found");
            text.error = text.missing ? Component.translatable("lyra.lyrics.none") : studio.hvoya.lyra.LyraMod.problem(result);
        });
        return text;
    }

    private void draw(PlayerScreen s, int x, int y, int w, int h, String id, Lyrics lyrics) {
        Gfx gfx = s.gfx;
        Gfx.Type type = Gfx.Type.LARGE;
        Session.Scroll scroll = s.session.lyricsScroll;
        int current = lyrics.current(s.model().position());
        int count = lyrics.lines().size();
        @SuppressWarnings("unchecked")
        List<String>[] wrapped = new List[count];
        int[] tops = new int[count];
        int height = 8;
        for (int i = 0; i < count; i++) {
            String line = lyrics.lines().get(i).text();
            wrapped[i] = s.wrap(line.isBlank() ? (lyrics.synced() ? "· · ·" : " ") : line, w - 14, type);
            tops[i] = height;
            height += wrapped[i].size() * LINE + (lyrics.synced() ? GAP : 1);
        }
        boolean fresh = !id.equals(shown);
        // Синхронный текст прокручивается так, чтобы и первая, и последняя строки могли стать по центру.
        int lead = lyrics.synced() ? h / 3 : 0;
        scroll.max = Math.max(0, height + (lyrics.synced() ? lead + h / 2 : 8) - h);
        if (fresh) {
            shown = id;
            heldUntil = 0;
            scroll.jump(0);
        }
        if (lyrics.synced() && System.currentTimeMillis() >= heldUntil) {
            double target = current < 0 ? 0 : tops[current] + lead - h * 2 / 5.0 + LINE;
            if (fresh) scroll.jump(target);
            else scroll.target = target;
        }
        int offset = scroll.step();
        s.wheel(x, y, w, h, scroll);
        s.clip(x, y, w, h);
        for (int i = 0; i < count; i++) {
            int top = y + lead + tops[i] - offset;
            int block = wrapped[i].size() * LINE;
            if (top + block < y || top > y + h) continue;
            boolean over = lyrics.synced() && s.over(x, top - GAP / 2, w - 5, block + GAP);
            if (over) gfx.round(x, top - 2, w - 6, block + 4, 5, PlayerScreen.GLASS);
            int color = !lyrics.synced() ? 0xFFD6D8E0 : i == current ? PlayerScreen.WHITE : over ? 0xFFC0C2CC
                    : 0xFF6E707C;
            for (int j = 0; j < wrapped[i].size(); j++) {
                gfx.text(wrapped[i].get(j), x + 6, top + j * LINE + LINE / 2, type, color);
            }
            if (lyrics.synced()) {
                long ms = lyrics.lines().get(i).ms();
                s.hit(x, top - GAP / 2, w - 5, block + GAP, (button, mx, my) -> {
                    if (button != 0) return;
                    heldUntil = 0;
                    s.model().seek(ms, s.mod::report);
                });
            }
        }
        s.unclip();
        s.scrollbar(x + w - 3, y, h, scroll);
    }
}
