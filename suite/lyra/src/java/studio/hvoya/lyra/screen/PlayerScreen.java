package studio.hvoya.lyra.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//? if >=1.21.11
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//? end
//? if >=26.3
import com.mojang.blaze3d.platform.InputConstants;
//? end
import org.lwjgl.glfw.GLFW;
import studio.hvoya.core.HvoyaScreen;
import studio.hvoya.core.Draw;
import studio.hvoya.lyra.Gfx;
import studio.hvoya.lyra.LyraMod;
import studio.hvoya.lyra.Textures;
import studio.hvoya.lyra.logic.Icon;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.Raster;
import studio.hvoya.lyra.logic.State;
import studio.hvoya.lyra.logic.Times;
import studio.hvoya.lyra.logic.Track;

/**
 * Плеер. Всё рисуется заново каждый кадр; при этом запоминаются области под мышью и что они делают.
 * Координаты — в единицах Gfx.
 */
public final class PlayerScreen extends HvoyaScreen {
    static final int WHITE = 0xFFF4F5F8;
    static final int GREY = 0xFFA6A8B4;
    static final int DIM = 0xFF6E707C;
    static final int ACCENT = LyraMod.ACCENT;
    static final int BLUE = 0xFF4FB2F5;
    static final int VIOLET = 0xFF8B7CFF;
    static final int GLASS = 0x14FFFFFF;
    static final int HOVER = 0x1FFFFFFF;
    private static final int BASE = 0xFF0A0A0C;
    /** Меньше этого интерфейс не помещается: тогда уменьшаем масштаб. */
    private static final int MIN_WIDTH = 420;
    private static final int MIN_HEIGHT = 236;

    interface Press {
        void press(int button, double x, double y);
    }

    interface Drag {
        void move(double x, double y);

        void release(double x, double y);
    }

    record Entry(Component label, Runnable action) {
    }

    private record Area(int x, int y, int w, int h) {
        boolean has(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private record Hit(Area area, Press press) {
    }

    private record Wheel(Area area, Session.Scroll scroll) {
    }

    final LyraMod mod;
    final Session session;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Wheel> wheels = new ArrayList<>();
    private final Tab[] tabs = {new QueueTab(), new LyricsTab(), new ListTab(false), new ListTab(true), new WaveTab()};
    Gfx gfx;
    double mouseX, mouseY;
    int w, h;
    Drag drag;
    boolean typing;
    private float k = 1;
    private Area clip;
    private Component tooltip;
    private Component toast;
    private long toastUntil;
    private List<Entry> menu;
    private int menuX, menuY;

    public PlayerScreen(LyraMod mod, Screen parent) {
        super(Component.literal("Lyra"), parent);
        this.mod = mod;
        this.session = mod.session();
        // Плеер открылся на поиске: буквы идут в строку, а не в горячие клавиши.
        this.typing = session.tab == Session.Tab.SEARCH;
        // Плейлисты и «Мне нравится» могли измениться: корень коллекции при новом открытии берём заново.
        if (session.library.size() == 1) session.library.clear();
    }

    Model model() {
        return mod.model();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Фон свой: без размытия игры. */
    @Override
    //? if >=26.1
    public void extractBackground(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
    }
    //? else
    public void renderBackground(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
    }
    //? end

    @Override
    protected void draw(Draw draw, int mouseX, int mouseY) {
    }

    public void toast(Component text) {
        toast = text;
        toastUntil = System.currentTimeMillis() + 4000;
    }

    @Override
    //? if >=26.1
    public void extractRenderState(__GRAPHICS__ graphics, int guiX, int guiY, float delta) {
        //? if >=26.3
        textInput();
        //? end
    //? else
    public void render(__GRAPHICS__ graphics, int guiX, int guiY, float delta) {
    //? end
        model().pump();
        session.follow(model().session());
        var window = Minecraft.getInstance().getWindow();
        // На большом экране с мелким масштабом интерфейса плеер крупнее: как окно самой Lyra.
        double pixelsW = window.getGuiScaledWidth() * window.getGuiScale();
        double pixelsH = window.getGuiScaledHeight() * window.getGuiScale();
        int unit = Math.max((int) window.getGuiScale(), (int) Math.min(pixelsW / 640, pixelsH / 360));
        while (unit > 1 && (window.getGuiScaledWidth() * window.getGuiScale() / unit < MIN_WIDTH
                || window.getGuiScaledHeight() * window.getGuiScale() / unit < MIN_HEIGHT)) {
            unit--;
        }
        gfx = new Gfx(graphics, mod.textures(), unit);
        k = gfx.k;
        w = (int) Math.ceil(width / k);
        h = (int) Math.ceil(height / k);
        mouseX = guiX / k;
        mouseY = guiY / k;
        hits.clear();
        wheels.clear();
        volumeArea = null;
        tooltip = null;
        clip = null;

        background();
        if (model().connected() && !model().loading()) {
            player();
        } else {
            waiting();
        }
        overlays();
        gfx.end();
        gfx = null;
    }

    private void background() {
        int tint = model().state().background();
        int top = tint == 0 ? 0xFF11161C : Raster.mix(BASE, tint, 0.35);
        int bottom = tint == 0 ? BASE : Raster.mix(BASE, tint, 0.08);
        gfx.gradient(0, 0, w, h, top, bottom);
    }

    // Нет связи или ещё не пришло состояние.

    private void waiting() {
        boolean loading = model().connected();
        iconButton(Icon.CLOSE, w - 20, 6, 14, GREY, Component.translatable("gui.done"), this::onClose);
        iconButton(Icon.SETTINGS, w - 38, 6, 14, GREY, Component.translatable("lyra.settings"), this::settings);
        int cw = Math.min(330, w - 16);
        int x = w / 2 - cw / 2;
        List<String> lines = new ArrayList<>();
        if (!loading) {
            lines.addAll(wrap(Component.translatable("lyra.offline.start", LyraMod.LYRA_VERSION).getString(), cw - 40,
                    Gfx.Type.BODY));
            lines.add("");
            lines.addAll(wrap(Component.translatable("lyra.offline.option").getString(), cw - 40, Gfx.Type.BODY));
        }
        int ch = 74 + lines.size() * 10;
        int y = h / 2 - ch / 2;
        gfx.round(x, y, cw, ch, 10, GLASS);
        gfx.icon(Icon.NOTE, w / 2 - 13, y + 10, 26, ACCENT);
        gfx.centered(Component.translatable(loading ? "lyra.loading" : "lyra.offline.title").getString(), w / 2, y + 48,
                Gfx.Type.TITLE, WHITE);
        int line = y + 63;
        for (String text : lines) {
            gfx.centered(text, w / 2, line, Gfx.Type.BODY, GREY);
            line += 10;
        }
        spinner(w / 2, y + ch + 12);
    }

    void spinner(int cx, int cy) {
        int phase = (int) (System.currentTimeMillis() / 180 % 3);
        for (int i = 0; i < 3; i++) gfx.round(cx - 11 + i * 9, cy - 2, 4, 4, 2, i == phase ? ACCENT : 0x40FFFFFF);
    }

    // Плеер.

    private void player() {
        int left = Math.max(150, Math.min(360, Math.round(w * 0.36f)));
        header(left);
        nowPlaying(8, 26, left - 14, h - 32);
        int x = left + 4;
        int cw = w - x - 8;
        tabs[session.tab.ordinal()].draw(this, x, 28, cw, h - 34);
    }

    private void header(int left) {
        gfx.icon(Icon.NOTE, 8, 7, 12, ACCENT);
        gfx.text("Lyra", 23, 14, Gfx.Type.LARGE, WHITE);
        iconButton(Icon.OPEN, left - 34, 7, 13, GREY, Component.translatable("lyra.show"), this::showLyra);
        iconButton(Icon.SETTINGS, left - 17, 7, 13, GREY, Component.translatable("lyra.settings"), this::settings);
        iconButton(Icon.CLOSE, w - 19, 7, 12, GREY, Component.translatable("gui.done"), this::onClose);
        int x = left + 4;
        List<Session.Tab> shown = new ArrayList<>();
        for (Session.Tab tab : Session.Tab.values()) {
            if (has(tab)) shown.add(tab);
        }
        if (!shown.contains(session.tab)) session.tab = Session.Tab.QUEUE;
        int room = w - 24 - x;
        int text = 0;
        for (Session.Tab tab : shown) text += gfx.width(label(tab).getString(), Gfx.Type.BOLD);
        int pad = Math.max(3, Math.min(9, (room - text - 3 * shown.size()) / (2 * shown.size())));
        for (Session.Tab tab : shown) {
            String name = label(tab).getString();
            int tw = gfx.width(name, Gfx.Type.BOLD) + 2 * pad;
            chip(x, 6, tw, 16, name, Gfx.Type.BOLD, session.tab == tab, () -> select(tab));
            x += tw + 3;
        }
    }

    private boolean has(Session.Tab tab) {
        return switch (tab) {
            case QUEUE -> true;
            case LYRICS -> model().has("lyrics");
            case SEARCH -> model().has("search");
            case LIBRARY -> model().has("library");
            case WAVE -> model().has("wave");
        };
    }

    private static Component label(Session.Tab tab) {
        return Component.translatable("lyra.tab." + tab.name().toLowerCase(java.util.Locale.ROOT));
    }

    private void select(Session.Tab tab) {
        session.tab = tab;
        typing = tab == Session.Tab.SEARCH;
        if (tab == Session.Tab.QUEUE) session.queueShown = "";
    }

    private void nowPlaying(int x, int y, int cw, int ch) {
        Model model = model();
        State state = model.state();
        Track track = model.track();
        boolean problem = state.error() != null;
        int fixed = 13 + 10 + 5 + 12 + 30 + 12 + 10 + (problem ? 10 : 0);
        int size = Math.max(32, Math.min(cw, ch - fixed));
        int top = y + Math.max(0, (ch - size - fixed) / 2);
        int cx = x + cw / 2;
        cover(track == null ? "" : track.cover(), cx - size / 2, top, size, Math.max(6, size / 16));
        int textWidth = Math.max(size, Math.min(cw, 170));
        int tx = cx - textWidth / 2;
        int line = top + size + 11;
        if (track == null) {
            gfx.centered(Component.translatable("lyra.nothing").getString(), cx, line, Gfx.Type.LARGE, WHITE);
            gfx.centered(gfx.fit(Component.translatable("lyra.nothing.hint").getString(), cw, Gfx.Type.SMALL), cx,
                    line + 12, Gfx.Type.SMALL, GREY);
        } else {
            boolean rating = model.has("like");
            int room = textWidth - (rating ? 34 : 0);
            gfx.marquee(track.title(), tx, line, room, Gfx.Type.LARGE, WHITE);
            gfx.marquee(track.artists(), tx, line + 12, room, Gfx.Type.BODY, GREY);
            if (rating) {
                rate(Icon.DISLIKE, Icon.DISLIKE_FILLED, track.disliked(), "DISLIKE", tx + textWidth - 30, line - 1);
                rate(Icon.LIKE, Icon.LIKE_FILLED, track.liked(), "LIKE", tx + textWidth - 13, line - 1);
            }
        }
        line += 24;
        if (problem) {
            gfx.centered(gfx.fit(state.error(), cw, Gfx.Type.SMALL), cx, line - 1, Gfx.Type.SMALL, 0xFFFF7A7E);
            line += 10;
        }
        seekBar(tx, line, textWidth, track != null);
        controls(cx, line + 20, model.playable());
        if (model.has("volume")) volume(cx - Math.min(60, cw / 2 - 16), line + 42, Math.min(120, cw - 32));
    }

    private void rate(Icon outline, Icon filled, boolean on, String value, int x, int y) {
        boolean can = model().state().canLike();
        Component tip = Component.translatable(can ? "lyra." + value.toLowerCase(java.util.Locale.ROOT) : "lyra.login.short");
        iconButton(on ? filled : outline, x, y, 13, !can ? 0xFF4A4C56 : on ? ACCENT : GREY, tip, () -> {
            if (can) model().rate(value, mod::report);
            else toast(Component.translatable("lyra.error.login"));
        });
    }

    private void seekBar(int x, int y, int bw, boolean enabled) {
        Model model = model();
        long duration = model.duration();
        long position = seeking >= 0 ? (long) (seeking * duration) : model.position();
        int side = Math.max(gfx.width(Times.clock(duration), Gfx.Type.SMALL), 16) + 5;
        gfx.text(Times.clock(position), x, y, Gfx.Type.SMALL, GREY);
        String end = Times.clock(duration);
        gfx.text(end, x + bw - gfx.width(end, Gfx.Type.SMALL), y, Gfx.Type.SMALL, GREY);
        int bx = x + side, length = bw - 2 * side;
        double part = duration <= 0 ? 0 : (double) position / duration;
        bar(bx, y, length, part, enabled && duration > 0, value -> seeking = value, value -> {
            seeking = -1;
            model.seek((long) (value * duration), mod::report);
        });
    }

    private double seeking = -1;

    private interface Value {
        void set(double value);
    }

    private void bar(int x, int y, int length, double part, boolean enabled, Value moving, Value done) {
        boolean over = enabled && (over(x - 3, y - 5, length + 6, 10) || drag != null && seeking >= 0);
        int filled = (int) Math.round(length * Math.max(0, Math.min(1, part)));
        gfx.round(x, y - 1, length, 3, 1, 0x33FFFFFF);
        if (enabled) {
            gfx.round(x, y - 1, filled, 3, 1, ACCENT);
            int knob = over ? 4 : 3;
            gfx.round(x + filled - knob, y - knob + 1, 2 * knob - 1, 2 * knob - 1, knob, ACCENT);
            hit(x - 3, y - 5, length + 6, 10, (button, mx, my) -> {
                if (button != 0) return;
                moving.set(clampShare((mx - x) / length));
                drag = new Drag() {
                    @Override
                    public void move(double px, double py) {
                        moving.set(clampShare((px - x) / length));
                    }

                    @Override
                    public void release(double px, double py) {
                        done.set(clampShare((px - x) / length));
                    }
                };
            });
        }
    }

    private static double clampShare(double value) {
        return Math.max(0, Math.min(1, value));
    }

    private void controls(int cx, int y, boolean enabled) {
        State state = model().state();
        int color = enabled ? WHITE : 0xFF4A4C56;
        Runnable nothing = () -> {
        };
        // Во время волны перемешивание в Lyra не действует.
        boolean can = state.canShuffle();
        Component shuffle = Component.translatable(can ? "lyra.shuffle"
                : state.source().equals("WAVE") ? "lyra.shuffle.wave" : "lyra.shuffle.off");
        iconButton(Icon.SHUFFLE, cx - 66, y - 6, 12, !can ? 0xFF4A4C56 : state.shuffle() ? ACCENT : GREY, shuffle,
                () -> {
                    if (can) model().shuffle(mod::report);
                    else toast(shuffle);
                });
        iconButton(Icon.PREVIOUS, cx - 40, y - 8, 16, color, Component.translatable("lyra.previous"),
                enabled ? () -> mod.command("previous") : nothing);
        boolean over = over(cx - 14, y - 14, 28, 28);
        gfx.round(cx - 14, y - 14, 28, 28, 14, !enabled ? 0xFF2A2A32 : over ? 0xFF5CF0D6 : ACCENT);
        gfx.icon(state.playing() ? Icon.PAUSE : Icon.PLAY, cx - 7, y - 7, 14, enabled ? 0xFF04201B : 0xFF6E707C);
        if (state.buffering()) spinner(cx, y + 17);
        hit(cx - 14, y - 14, 28, 28, (button, mx, my) -> {
            if (button == 0 && enabled) model().toggle(mod::report);
        });
        iconButton(Icon.NEXT, cx + 24, y - 8, 16, color, Component.translatable("lyra.next"),
                enabled ? () -> mod.command("next") : nothing);
        iconButton(state.repeat().equals("ONE") ? Icon.REPEAT_ONE : Icon.REPEAT, cx + 54, y - 6, 12,
                state.repeat().equals("OFF") ? GREY : ACCENT,
                Component.translatable("lyra.repeat." + state.repeat().toLowerCase(java.util.Locale.ROOT)),
                () -> model().repeat(mod::report));
    }

    private void volume(int x, int y, int length) {
        State state = model().state();
        double volume = model().volume();
        iconButton(state.muted() || volume <= 0 ? Icon.MUTE : Icon.VOLUME, x - 14, y - 5, 11, GREY,
                Component.translatable("lyra.mute"), () -> model().mute(mod::report));
        double part = state.muted() ? 0 : volume;
        gfx.round(x, y - 1, length, 3, 1, 0x33FFFFFF);
        int filled = (int) Math.round(length * part);
        gfx.round(x, y - 1, filled, 3, 1, over(x - 3, y - 5, length + 6, 10) ? ACCENT : GREY);
        gfx.round(x + filled - 2, y - 2, 5, 5, 2, WHITE);
        wheelValue(x - 16, y - 7, length + 20, 14);
        hit(x - 3, y - 6, length + 6, 12, (button, mx, my) -> {
            if (button != 0) return;
            model().volume(clampShare((mx - x) / length), mod::report);
            drag = new Drag() {
                @Override
                public void move(double px, double py) {
                    model().volume(clampShare((px - x) / length), mod::report);
                }

                @Override
                public void release(double px, double py) {
                }
            };
        });
    }

    private Area volumeArea;

    private void wheelValue(int x, int y, int aw, int ah) {
        volumeArea = new Area(x, y, aw, ah);
    }

    // Всплывающее: подсказка, меню, сообщение.

    private void overlays() {
        if (menu != null) {
            int mw = 0;
            for (Entry entry : menu) mw = Math.max(mw, gfx.width(entry.label().getString(), Gfx.Type.BODY));
            mw += 16;
            int mh = menu.size() * 15 + 6;
            int x = Math.max(2, Math.min(menuX, w - mw - 2));
            int y = Math.max(2, Math.min(menuY, h - mh - 2));
            // Щелчок мимо закрывает меню и больше ничего не делает.
            hits.clear();
            wheels.clear();
            volumeArea = null;
            clip = null;
            hit(0, 0, w, h, (button, mx, my) -> menu = null);
            gfx.round(x - 1, y - 1, mw + 2, mh + 2, 7, 0xFF33333C);
            gfx.round(x, y, mw, mh, 6, 0xFF18181D);
            hit(x, y, mw, mh, (button, mx, my) -> {
            });
            int row = y + 3;
            for (Entry entry : menu) {
                if (over(x, row, mw, 15)) gfx.round(x + 3, row, mw - 6, 15, 4, HOVER);
                gfx.text(entry.label().getString(), x + 8, row + 7, Gfx.Type.BODY, WHITE);
                hit(x, row, mw, 15, (button, mx, my) -> {
                    menu = null;
                    entry.action().run();
                });
                row += 15;
            }
            return;
        }
        if (toast != null && System.currentTimeMillis() < toastUntil) {
            String text = gfx.fit(toast.getString(), w - 40, Gfx.Type.BODY);
            int tw = gfx.width(text, Gfx.Type.BODY) + 20;
            // Выше нижних кнопок: «Применить» и ползунок громкости остаются видны.
            gfx.round(w / 2 - tw / 2, h - 44, tw, 17, 8, 0xF02A2A32);
            gfx.centered(text, w / 2, h - 36, Gfx.Type.BODY, WHITE);
        }
        if (tooltip != null && drag == null) {
            String text = tooltip.getString();
            int tw = gfx.width(text, Gfx.Type.SMALL) + 8;
            int x = Math.max(2, Math.min((int) mouseX - tw / 2, w - tw - 2));
            int y = mouseY > h - 30 ? (int) mouseY - 18 : (int) mouseY + 12;
            gfx.round(x, y, tw, 12, 4, 0xF02A2A32);
            gfx.text(text, x + 4, y + 6, Gfx.Type.SMALL, WHITE);
        }
    }

    // Помощники для вкладок.

    boolean over(int x, int y, int aw, int ah) {
        return menu == null && new Area(x, y, aw, ah).has(mouseX, mouseY)
                && (clip == null || clip.has(mouseX, mouseY));
    }

    /** Область под щелчок; обрезается по текущему окну прокрутки. */
    void hit(int x, int y, int aw, int ah, Press press) {
        if (clip != null) {
            int x2 = Math.min(x + aw, clip.x() + clip.w()), y2 = Math.min(y + ah, clip.y() + clip.h());
            x = Math.max(x, clip.x());
            y = Math.max(y, clip.y());
            aw = x2 - x;
            ah = y2 - y;
            if (aw <= 0 || ah <= 0) return;
        }
        hits.add(new Hit(new Area(x, y, aw, ah), press));
    }

    void clip(int x, int y, int cw, int ch) {
        gfx.clip(x, y, cw, ch);
        clip = new Area(x, y, cw, ch);
    }

    void unclip() {
        gfx.unclip();
        clip = null;
    }

    /** Колесо в этой области крутит scroll. */
    void wheel(int x, int y, int aw, int ah, Session.Scroll scroll) {
        wheels.add(new Wheel(new Area(x, y, aw, ah), scroll));
    }

    void scrollbar(int x, int y, int ch, Session.Scroll scroll) {
        if (scroll.max <= 0) return;
        int knob = Math.max(12, ch * ch / (ch + scroll.max));
        int top = y + (int) ((ch - knob) * Math.min(1, scroll.at / scroll.max));
        gfx.round(x, top, 2, knob, 1, 0x40FFFFFF);
    }

    void tooltip(Component text) {
        tooltip = text;
    }

    void iconButton(Icon icon, int x, int y, int size, int color, Component tip, Runnable action) {
        boolean over = over(x - 2, y - 2, size + 4, size + 4);
        if (over) {
            tooltip = tip;
            gfx.round(x - 3, y - 3, size + 6, size + 6, (size + 6) / 2, HOVER);
        }
        gfx.icon(icon, x, y, size, color);
        hit(x - 2, y - 2, size + 4, size + 4, (button, mx, my) -> {
            if (button == 0) action.run();
        });
    }

    /** Таблетка-переключатель; выбранная — фирменным градиентом. */
    void chip(int x, int y, int cw, int ch, String text, Gfx.Type type, boolean on, Runnable action) {
        boolean over = over(x, y, cw, ch);
        if (on) gfx.pill(x, y, cw, ch, ch / 2, ACCENT, BLUE, VIOLET);
        else gfx.round(x, y, cw, ch, ch / 2, over ? HOVER : GLASS);
        gfx.centered(text, x + cw / 2, y + ch / 2, type, on ? 0xFF06141A : WHITE);
        hit(x, y, cw, ch, (button, mx, my) -> {
            if (button == 0) action.run();
        });
    }

    void cover(String key, int x, int y, int size, int radius) {
        Textures.Tex tex = mod.covers().get(key, size * gfx.unit, radius * gfx.unit);
        if (tex != null) {
            gfx.image(tex, x, y);
        } else {
            gfx.round(x, y, size, size, radius, 0xFF1F1F26);
            gfx.icon(Icon.NOTE, x + size / 4, y + size / 4, size / 2, 0xFF5A5C68);
        }
    }

    /** Строка списка высотой 26: обложка, название, подпись; right — ширина, занятая справа. */
    void row(int x, int y, int rw, String cover, int radius, String title, String subtitle, boolean current,
             boolean over, int right) {
        if (current) gfx.round(x, y, rw, 25, 6, 0x222EE6C5);
        else if (over) gfx.round(x, y, rw, 25, 6, GLASS);
        cover(cover, x + 3, y + 3, 19, radius);
        int room = rw - 30 - right;
        gfx.text(gfx.fit(title, room, Gfx.Type.BOLD), x + 27, y + 8, Gfx.Type.BOLD, current ? ACCENT : WHITE);
        gfx.text(gfx.fit(subtitle, room, Gfx.Type.SMALL), x + 27, y + 18, Gfx.Type.SMALL, GREY);
    }

    /** Значок, заголовок, пояснение и, если нужно, кнопка посреди области. */
    void message(int x, int y, int cw, int ch, Icon icon, Component title, Component note, Component button,
                 Runnable action) {
        int cx = x + cw / 2;
        List<String> lines = note == null ? List.of() : wrap(note.getString(), cw - 30, Gfx.Type.BODY);
        int top = y + Math.max(0, (ch - 48 - lines.size() * 10 - (button == null ? 0 : 24)) / 2);
        gfx.icon(icon, cx - 11, top, 22, DIM);
        gfx.centered(gfx.fit(title.getString(), cw - 10, Gfx.Type.LARGE), cx, top + 33, Gfx.Type.LARGE, WHITE);
        int line = top + 47;
        for (String text : lines) {
            gfx.centered(text, cx, line, Gfx.Type.BODY, GREY);
            line += 10;
        }
        if (button != null) {
            String text = button.getString();
            int bw = gfx.width(text, Gfx.Type.BOLD) + 24;
            chip(cx - bw / 2, line + 3, bw, 17, text, Gfx.Type.BOLD, true, action);
        }
    }

    List<String> wrap(String text, int max, Gfx.Type type) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && gfx.width(line + " " + word, type) > max) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
            // Слово шире строки режем по буквам.
            while (line.length() > 1 && gfx.width(line.toString(), type) > max) {
                int cut = line.length() - 1;
                while (cut > 1 && gfx.width(line.substring(0, cut), type) > max) cut--;
                if (Character.isHighSurrogate(line.charAt(cut - 1)) && cut > 1) cut--;
                lines.add(line.substring(0, cut));
                line.delete(0, cut);
            }
        }
        lines.add(line.toString());
        return lines;
    }

    void menu(double x, double y, List<Entry> entries) {
        menu = entries;
        menuX = (int) x;
        menuY = (int) y;
    }

    /** Общие пункты меню трека. */
    List<Entry> trackMenu(Track track) {
        List<Entry> entries = new ArrayList<>();
        entries.add(new Entry(Component.translatable("lyra.menu.next"), () -> model().request("queue.next",
                Model.params("track", track.id()), mod::report)));
        entries.add(new Entry(Component.translatable("lyra.menu.add"), () -> model().request("queue.add",
                Model.params("track", track.id()), mod::report)));
        if (model().has("wave")) {
            entries.add(new Entry(Component.translatable("lyra.menu.wave"), () -> model().request("wave",
                    Model.params("track", track.id()), mod::report)));
        }
        return entries;
    }

    void showLyra() {
        studio.hvoya.lyra.Foreground.allow(model().lyraPid());
        model().request("show", null, mod::report);
        toast(Component.translatable("lyra.shown"));
    }

    private void settings() {
        studio.hvoya.core.HvoyaMod.open(new LyraSettingsScreen(mod, this));
    }

    // Ввод.

    private boolean pressed(double x, double y, int button) {
        double mx = x / k, my = y / k;
        typing = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.area().has(mx, my)) {
                hit.press().press(button, mx, my);
                break;
            }
        }
        return true;
    }

    private boolean dragged(double x, double y) {
        if (drag != null) drag.move(x / k, y / k);
        return true;
    }

    private boolean released(double x, double y) {
        if (drag != null) {
            Drag done = drag;
            drag = null;
            done.release(x / k, y / k);
        }
        return true;
    }

    @Override
    protected boolean scroll(double x, double y, double amount) {
        double mx = x / k, my = y / k;
        if (volumeArea != null && volumeArea.has(mx, my) && model().has("volume")) {
            model().volume(model().volume() + Math.signum(amount) * 0.05, mod::report);
            return true;
        }
        for (Wheel wheel : wheels) {
            if (!wheel.area().has(mx, my)) continue;
            wheel.scroll().target -= amount * 28;
            wheel.scroll().clamp();
            tabs[session.tab.ordinal()].scrolled();
        }
        return true;
    }

    /** code — из GLFW; true — клавиша наша. */
    private boolean pressedKey(int code, int modifiers) {
        boolean control = (modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
        if (code == GLFW.GLFW_KEY_ESCAPE) {
            if (menu != null) menu = null;
            else if (typing) typing = false;
            else onClose();
            return true;
        }
        if (typing && session.tab == Session.Tab.SEARCH) {
            ListTab search = (ListTab) tabs[Session.Tab.SEARCH.ordinal()];
            switch (code) {
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> search.submit(this);
                case GLFW.GLFW_KEY_BACKSPACE -> {
                    session.query.backspace(control);
                    search.typed();
                }
                case GLFW.GLFW_KEY_DELETE -> {
                    session.query.delete();
                    search.typed();
                }
                case GLFW.GLFW_KEY_LEFT -> session.query.move(-1);
                case GLFW.GLFW_KEY_RIGHT -> session.query.move(1);
                case GLFW.GLFW_KEY_HOME -> session.query.home();
                case GLFW.GLFW_KEY_END -> session.query.end();
                case GLFW.GLFW_KEY_V -> {
                    if (control) {
                        session.query.insert(Minecraft.getInstance().keyboardHandler.getClipboard());
                        search.typed();
                    }
                }
                default -> {
                }
            }
            return true;
        }
        if (!model().connected() || model().loading()) return false;
        switch (code) {
            case GLFW.GLFW_KEY_SPACE -> model().toggle(mod::report);
            case GLFW.GLFW_KEY_LEFT -> model().seek(model().position() - 5000, mod::report);
            case GLFW.GLFW_KEY_RIGHT -> model().seek(model().position() + 5000, mod::report);
            case GLFW.GLFW_KEY_UP -> {
                if (model().has("volume")) model().volume(model().volume() + 0.05, mod::report);
            }
            case GLFW.GLFW_KEY_DOWN -> {
                if (model().has("volume")) model().volume(model().volume() - 0.05, mod::report);
            }
            case GLFW.GLFW_KEY_N -> mod.command("next");
            case GLFW.GLFW_KEY_P -> mod.command("previous");
            case GLFW.GLFW_KEY_L -> mod.like();
            case GLFW.GLFW_KEY_M -> model().mute(mod::report);
            case GLFW.GLFW_KEY_TAB -> {
                Session.Tab[] all = Session.Tab.values();
                int step = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? all.length - 1 : 1;
                int next = session.tab.ordinal();
                do {
                    next = (next + step) % all.length;
                } while (!has(all[next]));
                select(all[next]);
                typing = false;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean character(String text) {
        if (!typing || session.tab != Session.Tab.SEARCH) return false;
        session.query.insert(text);
        ((ListTab) tabs[Session.Tab.SEARCH.ordinal()]).typed();
        return true;
    }

    /** Пока набирают поиск, клавиша плеера, назначенная на букву, — это буква; F1–F25 закрывают и тогда. */
    private boolean closes(int code) {
        return !(typing && session.tab == Session.Tab.SEARCH)
                || code >= GLFW.GLFW_KEY_F1 && code <= GLFW.GLFW_KEY_F25;
    }

    //? if >=26.3
    // Здесь игра на SDL: буквы приходят, только пока включён ввод текста, а коды клавиш другие.
    private boolean textOn;

    private void textInput() {
        boolean want = typing && session.tab == Session.Tab.SEARCH;
        if (want == textOn) return;
        textOn = want;
        Minecraft.getInstance().onTextInputFocusChange(this, want);
    }

    /** Игра выключает ввод текста при смене экрана: вернувшись из настроек, включаем заново. */
    @Override
    public void added() {
        super.added();
        textOn = false;
    }

    /** Нажатие, которое сейчас разбирается: HvoyaScreen отдаёт из него только код. */
    private KeyEvent event;

    @Override
    public boolean keyPressed(KeyEvent event) {
        this.event = event;
        boolean used = super.keyPressed(event);
        textInput();
        return used;
    }

    /** code — уже в счёте GLFW. */
    @Override
    protected boolean key(int code) {
        boolean high = event.key() >= InputConstants.KEY_F13 && event.key() <= InputConstants.KEY_F24;
        if (mod.openKey().matches(event) && (high || closes(code))) {
            onClose();
            return true;
        }
        int modifiers = (event.hasControlDownWithQuirk() ? GLFW.GLFW_MOD_CONTROL : 0)
                | (event.hasShiftDown() ? GLFW.GLFW_MOD_SHIFT : 0);
        return pressedKey(code, modifiers);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return character(event.codepointAsString());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        boolean used = pressed(event.x(), event.y(), LyraMod.mouseButton(event.button()));
        textInput();
        return used;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return dragged(event.x(), event.y());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return released(event.x(), event.y());
    }
    //? elif >=1.21.11
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (mod.openKey().matches(event) && closes(event.key())) {
            onClose();
            return true;
        }
        return pressedKey(event.key(), event.modifiers()) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return character(event.codepointAsString());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        return pressed(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return dragged(event.x(), event.y());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return released(event.x(), event.y());
    }
    //? else
    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        if (mod.openKey().matches(key, scancode) && closes(key)) {
            onClose();
            return true;
        }
        return pressedKey(key, modifiers) || super.keyPressed(key, scancode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return character(String.valueOf(c));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return pressed(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return dragged(x, y);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return released(x, y);
    }
    //? end

}
