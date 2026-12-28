package studio.hvoya.lyra.screen;

import java.util.List;
import net.minecraft.network.chat.Component;
import studio.hvoya.lyra.Gfx;
import studio.hvoya.lyra.LyraMod;
import studio.hvoya.lyra.logic.Icon;
import studio.hvoya.lyra.logic.Item;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.Protocol;
import studio.hvoya.lyra.logic.Result;

/** Поиск и «Коллекция»: стопка списков от Lyra. */
final class ListTab extends Tab {
    private static final int ROW = 26;
    private static final String[] FILTERS = {"ALL", "SONGS", "VIDEOS", "ALBUMS", "ARTISTS", "PLAYLISTS"};
    /** Столько тишины после набора — и ищем сами. */
    private static final long TYPED_MS = 700;

    private final boolean library;
    private long searchAt;

    ListTab(boolean library) {
        this.library = library;
    }

    private List<Session.Page> stack(PlayerScreen s) {
        return library ? s.session.library : s.session.search;
    }

    void typed() {
        searchAt = System.currentTimeMillis() + TYPED_MS;
    }

    void submit(PlayerScreen s) {
        searchAt = 0;
        String query = s.session.query.text().trim();
        if (query.isEmpty()) return;
        s.session.searched = query + "\n" + s.session.filter;
        s.session.search.clear();
        fetch(s, s.session.search, "search", Model.params("query", query, "filter", s.session.filter), "");
    }

    private static void fetch(PlayerScreen s, List<Session.Page> stack, String command,
                              com.google.gson.JsonObject params, String title) {
        Session.Page page = new Session.Page();
        page.title = title;
        stack.add(page);
        s.model().request(command, params, result -> fill(page, result));
    }

    private static void fill(Session.Page page, Result result) {
        page.loading = false;
        if (!result.ok()) {
            page.error = LyraMod.problem(result);
            page.code = result.error();
            return;
        }
        page.list = (int) Protocol.number(result.body(), "list", -1);
        page.items = Protocol.items(result.body());
        String title = Protocol.text(result.body(), "title");
        if (!title.isEmpty()) page.title = title;
    }

    @Override
    void draw(PlayerScreen s, int x, int y, int w, int h) {
        if (library) {
            if (s.session.library.isEmpty()) fetch(s, s.session.library, "library", null, "");
        } else {
            searchBar(s, x, y, w);
            y += 37;
            h -= 37;
            String query = s.session.query.text().trim();
            if (searchAt != 0 && System.currentTimeMillis() >= searchAt && query.length() >= 2
                    && !(query + "\n" + s.session.filter).equals(s.session.searched)) {
                submit(s);
            }
        }
        List<Session.Page> stack = stack(s);
        if (stack.isEmpty()) {
            s.message(x, y, w, h, Icon.SEARCH, Component.translatable("lyra.search.start"),
                    Component.translatable("lyra.search.note"), null, null);
            return;
        }
        Session.Page page = stack.get(stack.size() - 1);
        boolean back = stack.size() > 1;
        if (back || library) {
            if (back) {
                s.iconButton(Icon.BACK, x + 2, y + 1, 11, PlayerScreen.WHITE, Component.translatable("gui.back"),
                        () -> stack.remove(stack.size() - 1));
            }
            String title = back ? page.title : Component.translatable("lyra.library.title").getString();
            int tx = x + (back ? 18 : 3);
            s.gfx.text(s.gfx.fit(title, x + w - tx - 20, Gfx.Type.TITLE), tx, y + 7, Gfx.Type.TITLE,
                    PlayerScreen.WHITE);
            y += 18;
            h -= 18;
        }
        if (page.loading) {
            s.spinner(x + w / 2, y + h / 2);
        } else if (page.error != null) {
            boolean login = page.code.equals("login");
            s.message(x, y, w, h, Icon.DISC,
                    login ? Component.translatable("lyra.login.title") : page.error,
                    login ? Component.translatable("lyra.login.note") : null,
                    Component.translatable(login ? "lyra.show" : "lyra.retry"), () -> {
                        if (login) s.showLyra();
                        stack.remove(page);
                        if (!library && stack.isEmpty()) submit(s);
                    });
        } else if (page.items.isEmpty()) {
            s.message(x, y, w, h, Icon.DISC, Component.translatable("lyra.search.nothing"), null, null, null);
        } else {
            rows(s, stack, page, x, y, w, h);
        }
    }

    private void searchBar(PlayerScreen s, int x, int y, int w) {
        Gfx gfx = s.gfx;
        gfx.round(x, y, w - 5, 17, 8, s.typing ? 0x2EFFFFFF : PlayerScreen.GLASS);
        gfx.icon(Icon.SEARCH, x + 6, y + 4, 9, PlayerScreen.GREY);
        String text = s.session.query.text();
        int tx = x + 20, room = w - 5 - 34;
        if (text.isEmpty()) {
            gfx.text(Component.translatable("lyra.search.hint").getString(), tx + 2, y + 9, Gfx.Type.BODY,
                    PlayerScreen.DIM);
        }
        int cursor = gfx.width(text.substring(0, s.session.query.cursor()), Gfx.Type.BODY);
        int shift = Math.max(0, cursor - room);
        s.clip(tx - 1, y, room + 3, 17);
        gfx.text(text, tx - shift, y + 9, Gfx.Type.BODY, PlayerScreen.WHITE);
        if (s.typing && System.currentTimeMillis() / 500 % 2 == 0) {
            gfx.fill(tx - shift + cursor, y + 4, 1, 10, PlayerScreen.ACCENT);
        }
        s.unclip();
        s.hit(x, y, w - 5, 17, (button, mx, my) -> s.typing = true);
        if (!text.isEmpty()) {
            s.iconButton(Icon.CLOSE, x + w - 18, y + 4, 9, PlayerScreen.GREY, Component.translatable("lyra.clear"),
                    () -> {
                        s.session.query.clear();
                        s.session.search.clear();
                        s.session.searched = "";
                        s.typing = true;
                    });
        }
        int cx = x;
        int names = 0;
        for (String filter : FILTERS) names += gfx.width(filterName(filter), Gfx.Type.SMALL);
        int pad = Math.max(2, Math.min(7, (w - 5 - names - 2 * FILTERS.length) / (2 * FILTERS.length)));
        for (String filter : FILTERS) {
            String name = filterName(filter);
            int cw = gfx.width(name, Gfx.Type.SMALL) + 2 * pad;
            s.chip(cx, y + 21, cw, 13, name, Gfx.Type.SMALL, s.session.filter.equals(filter), () -> {
                s.session.filter = filter;
                submit(s);
            });
            cx += cw + 2;
        }
    }

    private static String filterName(String filter) {
        return Component.translatable("lyra.filter." + filter.toLowerCase(java.util.Locale.ROOT)).getString();
    }

    private void rows(PlayerScreen s, List<Session.Page> stack, Session.Page page, int x, int y, int w, int h) {
        Gfx gfx = s.gfx;
        Session.Scroll scroll = page.scroll;
        scroll.max = Math.max(0, page.items.size() * ROW - h);
        int offset = scroll.step();
        s.wheel(x, y, w, h, scroll);
        s.clip(x, y, w, h);
        String current = s.model().track() == null ? "" : s.model().track().id();
        for (int i = Math.max(0, offset / ROW); i < page.items.size() && i * ROW - offset < h; i++) {
            Item item = page.items.get(i);
            if (item.title().isEmpty() && item.track() == null) continue;
            boolean track = item.kind().equals("TRACK") && item.track() != null;
            int ry = y + i * ROW - offset;
            int rw = w - 5;
            boolean over = s.over(x, ry, rw, ROW - 1);
            int radius = item.kind().equals("ARTIST") ? 9 : 4;
            String subtitle = item.subtitle();
            if (!track) {
                String kind = Component.translatable("lyra.kind." + switch (item.kind()) {
                    case "ALBUM", "ARTIST", "PLAYLIST", "LIKED" -> item.kind().toLowerCase(java.util.Locale.ROOT);
                    default -> "other";
                }).getString();
                // Lyra часто сама начинает подпись с вида: второй раз не пишем.
                if (subtitle.isEmpty()) subtitle = kind;
                else if (!subtitle.startsWith(kind)) subtitle = kind + " · " + subtitle;
            }
            s.row(x, ry, rw, item.cover(), radius, item.title(), subtitle,
                    track && item.track().id().equals(current), over, 20);
            if (item.kind().equals("LIKED") && item.cover().isEmpty()) {
                gfx.icon(Icon.LIKE_FILLED, x + 7, ry + 7, 11, PlayerScreen.ACCENT);
            }
            if (over) gfx.icon(track ? Icon.PLAY : Icon.OPEN, x + rw - 15, ry + 8, 9, PlayerScreen.GREY);
            int index = i;
            s.hit(x, ry, rw, ROW - 1, (button, mx, my) -> {
                if (button == 0) {
                    if (track) play(s, page, index);
                    else fetch(s, stack, "open", Model.params("kind", item.kind(), "ref", item.ref()), item.title());
                } else if (button == 1 && track) {
                    List<PlayerScreen.Entry> entries = s.trackMenu(item.track());
                    entries.add(0, new PlayerScreen.Entry(Component.translatable("lyra.menu.play"),
                            () -> play(s, page, index)));
                    s.menu(mx, my, entries);
                }
            });
        }
        s.unclip();
        s.scrollbar(x + w - 3, y, h, scroll);
    }

    private static void play(PlayerScreen s, Session.Page page, int index) {
        s.model().request("playFrom", Model.params("list", page.list, "index", index), s.mod::report);
    }
}
