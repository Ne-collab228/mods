package studio.hvoya.lyra.screen;

import java.util.List;
import net.minecraft.network.chat.Component;
import studio.hvoya.lyra.Gfx;
import studio.hvoya.lyra.logic.Icon;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.QueueData;
import studio.hvoya.lyra.logic.Times;
import studio.hvoya.lyra.logic.Track;

/** Очередь: щелчок играет, перетаскивание переставляет, правая кнопка — меню. */
final class QueueTab extends Tab {
    private static final int ROW = 26;
    /** Перетаскиваемая строка; -1 — никакая. */
    private int dragged = -1;
    private boolean moving;

    @Override
    void draw(PlayerScreen s, int x, int y, int w, int h) {
        Model model = s.model();
        QueueData queue = model.queue();
        List<Track> items = queue.items();
        if (items.isEmpty()) {
            s.message(x, y, w, h, Icon.NOTE, Component.translatable("lyra.queue.empty"),
                    Component.translatable("lyra.queue.empty.note"),
                    model.has("wave") ? Component.translatable("lyra.wave.start") : null,
                    () -> s.mod.command("wave"));
            return;
        }
        Gfx gfx = s.gfx;
        int end = queue.offset() + items.size();
        // Lyra присылает не больше 200 треков вокруг текущего: без total дальше длина очереди неизвестна.
        Object total = queue.total() > 0 ? queue.total() : items.size() < 200 ? end : end + "+";
        String title = Component.translatable("lyra.queue.title", total).getString();
        gfx.text(title, x + 3, y + 6, Gfx.Type.TITLE, PlayerScreen.WHITE);
        String kind = model.state().source();
        if (!kind.equals("OTHER")) {
            String source = Component.translatable("lyra.source." + kind.toLowerCase(java.util.Locale.ROOT)).getString();
            gfx.text(source, x + w - gfx.width(source, Gfx.Type.SMALL) - 4, y + 7, Gfx.Type.SMALL, PlayerScreen.GREY);
        }
        int top = y + 17, view = h - 17;
        Session.Scroll scroll = s.session.queueScroll;
        scroll.max = Math.max(0, items.size() * ROW - view);
        int current = queue.index() - queue.offset();
        String playing = model.track() == null ? "" : model.track().id() + "@" + queue.index();
        if (!playing.equals(s.session.queueShown)) {
            // Текущий — вторым сверху; при первом показе без плавной прокрутки.
            if (s.session.queueShown.isEmpty()) scroll.jump((current - 1) * ROW);
            else scroll.target = (current - 1) * ROW;
            s.session.queueShown = playing;
        }
        int offset = scroll.step();
        s.wheel(x, top, w, view, scroll);
        s.clip(x, top, w, view);
        int target = dragged < 0 ? -1 : Math.max(0, Math.min(items.size() - 1, (int) ((s.mouseY - top + offset) / ROW)));
        for (int i = Math.max(0, offset / ROW); i < items.size() && i * ROW - offset < view; i++) {
            Track track = items.get(i);
            int ry = top + i * ROW - offset;
            int index = queue.offset() + i;
            int rw = w - 5;
            boolean over = s.over(x, ry, rw, ROW - 1) && dragged < 0;
            String duration = track.durationMs() > 0 ? Times.clock(track.durationMs()) : "";
            s.row(x, ry, rw, track.cover(), 4, track.title(), track.artists(), i == current, over || dragged == i,
                    46);
            int right = x + rw - 4;
            if (over) {
                gfx.icon(Icon.DRAG, right - 27, ry + 8, 9, PlayerScreen.DIM);
            } else {
                gfx.text(duration, right - gfx.width(duration, Gfx.Type.SMALL), ry + 13, Gfx.Type.SMALL,
                        PlayerScreen.GREY);
            }
            int at = i;
            s.hit(x, ry, rw, ROW - 1, (button, mx, my) -> {
                if (button == 1) menu(s, mx, my, index, track);
                else if (button == 0) grab(s, queue.offset(), at, track, my, top);
            });
            if (over) {
                s.iconButton(Icon.CLOSE, right - 11, ry + 8, 9, PlayerScreen.GREY,
                        Component.translatable("lyra.menu.remove"), () -> remove(s, index, track));
            }
        }
        if (dragged >= 0 && moving && target != dragged) {
            int line = top + (target + (target > dragged ? 1 : 0)) * ROW - offset;
            gfx.fill(x + 2, line - 1, w - 9, 2, PlayerScreen.ACCENT);
        }
        s.unclip();
        s.scrollbar(x + w - 3, top, view, scroll);
    }

    private void grab(PlayerScreen s, int offset, int index, Track track, double startY, int top) {
        dragged = index;
        moving = false;
        s.drag = new PlayerScreen.Drag() {
            @Override
            public void move(double x, double y) {
                if (Math.abs(y - startY) > 4) moving = true;
            }

            @Override
            public void release(double x, double y) {
                Session.Scroll scroll = s.session.queueScroll;
                int size = s.model().queue().items().size();
                int to = Math.max(0, Math.min(size - 1, (int) ((y - top + scroll.at) / ROW)));
                dragged = -1;
                if (!moving) {
                    s.model().request("queue.skip", Model.params("index", offset + index, "track", track.id()),
                            s.mod::report);
                } else if (to != index) {
                    // to — место трека после перемещения; окно очереди за время перетаскивания могло сдвинуться.
                    s.model().request("queue.move", Model.params("from", offset + index,
                            "to", s.model().queue().offset() + to, "track", track.id()), s.mod::report);
                }
            }
        };
    }

    private static void menu(PlayerScreen s, double x, double y, int index, Track track) {
        List<PlayerScreen.Entry> entries = s.trackMenu(track);
        entries.add(0, new PlayerScreen.Entry(Component.translatable("lyra.menu.play"), () -> s.model()
                .request("queue.skip", Model.params("index", index, "track", track.id()), s.mod::report)));
        entries.add(new PlayerScreen.Entry(Component.translatable("lyra.menu.remove"), () -> remove(s, index, track)));
        s.menu(x, y, entries);
    }

    private static void remove(PlayerScreen s, int index, Track track) {
        s.model().request("queue.remove", Model.params("index", index, "track", track.id()), s.mod::report);
    }
}
