package studio.hvoya.lyra;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.scores.DisplaySlot;
import studio.hvoya.core.mixin.ContainerScreenAccessor;
import studio.hvoya.lyra.logic.Icon;
import studio.hvoya.lyra.logic.Model;
import studio.hvoya.lyra.logic.Place;
import studio.hvoya.lyra.logic.Raster;
import studio.hvoya.lyra.logic.Times;
import studio.hvoya.lyra.logic.Track;

/** Мини-плеер поверх игры: на HUD, а при свободном курсоре — поверх чата и окон, с кнопками. */
public final class MiniPlayer {
    private static final int WIDTH = 118;
    private static final int NARROW = 86;
    /** Рядом с инвентарём можно чуть уже. */
    private static final int NARROWEST = 80;
    private static final int PAD = 4;
    private static final int COVER = 28;
    private static final int BUTTONS = 17;
    private static final int WHITE = 0xFFF4F5F8;
    private static final int GREY = 0xFFA6A8B4;

    private enum Action {
        PREVIOUS, TOGGLE, NEXT, LIKE, OPEN
    }

    private record Button(Action action, Place.Rect area) {
    }

    /** Где и какого размера плеер: unit — точек экрана в его единице; rect — в точках интерфейса. */
    public record Shape(int unit, float k, int width, int height, boolean buttons, Place.Rect rect) {
    }

    private final LyraMod mod;
    /** Кнопки и плашка последнего нарисованного кадра, в точках интерфейса. */
    private final List<Button> buttons = new ArrayList<>();
    private Screen buttonsOn;
    private Place.Rect drawn;
    private long drawnAt;

    MiniPlayer(LyraMod mod) {
        this.mod = mod;
    }

    public Shape shape(Minecraft client, Place.Spot spot, boolean withButtons) {
        LyraConfig config = mod.config();
        double gui = client.getWindow().getGuiScale();
        int unit = Math.max(1, (int) Math.round(gui * config.scale / 100.0));
        float k = (float) (unit / gui);
        int screenW = client.getWindow().getGuiScaledWidth(), screenH = client.getWindow().getGuiScaledHeight();
        int width = WIDTH;
        int height = height(config) + (withButtons ? BUTTONS : 0);
        Place.Rect rect = resolve(client, spot, width, height, k, screenW, screenH);
        //? if >=26.2
        if (client.gui.screen() instanceof ChatScreen && spot.anchor() == Place.Anchor.TOP_RIGHT) {
        //? else
        if (client.screen instanceof ChatScreen && spot.anchor() == Place.Anchor.TOP_RIGHT) {
        //? end
            // Открытый чат важнее: ужимаемся в место справа от него.
            int chatRight = ChatComponent.getWidth(client.options.chatWidth().get()) + 12;
            int chatHeight = (int) Math.ceil(ChatComponent.getHeight(client.options.chatHeightFocused().get())
                    * client.options.chatScale().get());
            Place.Rect chat = new Place.Rect(0, screenH - 40 - chatHeight, chatRight, chatHeight + 40);
            if (rect.overlaps(chat)) {
                width = Math.max(NARROW, Math.min(WIDTH, (int) ((screenW - Place.MARGIN - chatRight) / k)));
                rect = resolve(client, spot, width, height, k, screenW, screenH);
            }
        }
        // В чате строка ввода внизу остаётся видна, где бы ни стоял плеер.
        int lowest = screenH - 16 - rect.height();
        //? if >=26.2
        if (client.gui.screen() instanceof ChatScreen && rect.y() > lowest) {
        //? else
        if (client.screen instanceof ChatScreen && rect.y() > lowest) {
        //? end
            rect = new Place.Rect(rect.x(), Math.max(0, lowest), rect.width(), rect.height());
        }
        return new Shape(unit, k, width, height, withButtons, rect);
    }

    private static Place.Rect resolve(Minecraft client, Place.Spot spot, int width, int height, float k, int screenW,
                                      int screenH) {
        return Place.resolve(spot, (int) Math.ceil(width * k), (int) Math.ceil(height * k), screenW, screenH,
                effects(client));
    }

    private int height(LyraConfig config) {
        int text = 9 + (config.artist ? 9 : 0) + (config.progress ? 7 : 0);
        return 2 * PAD + (config.cover ? Math.max(COVER, text) : text);
    }

    /** Сколько рядов значков эффектов справа сверху. */
    private static int effects(Minecraft client) {
        if (client.player == null) return 0;
        boolean good = false, bad = false;
        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (!effect.showIcon()) continue;
            if (effect.getEffect().value().isBeneficial()) good = true;
            else bad = true;
        }
        return bad ? 2 : good ? 1 : 0;
    }

    private boolean visible(Minecraft client) {
        LyraConfig config = mod.config();
        Model model = mod.model();
        if (!config.mini || client.player == null || client.level == null || LyraMod.hudHidden(client)) return false;
        if (!model.connected() || model.track() == null) return false;
        if (config.onlyPlaying && !model.state().playing()) return false;
        return !debugOpen(client) && !playerListShown(client);
    }

    private static boolean debugOpen(Minecraft client) {
        //? if >=1.21.11
        return client.debugEntries.isOverlayVisible();
        //? else
        return client.getDebugOverlay().showDebugScreen();
        //? end
    }

    /** То же условие, по которому игра сама показывает список игроков по Tab. */
    private static boolean playerListShown(Minecraft client) {
        return client.options.keyPlayerList.isDown() && (!client.isLocalServer()
                || client.player.connection.getListedOnlinePlayers().size() > 1
                || client.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST) != null);
    }

    /** Список эффектов справа от инвентаря; null — его нет. */
    private static Place.Rect effectList(Minecraft client, AbstractContainerScreen<?> screen, int right, int top) {
        if (client.player == null || !(screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)) {
            return null;
        }
        int rows = 0;
        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (effect.showIcon()) rows++;
        }
        int room = client.getWindow().getGuiScaledWidth() - right - 2;
        // Как у самой игры: с названиями, если есть 120 точек, иначе одни значки.
        return rows == 0 || room < 32 ? null
                : new Place.Rect(right + 2, top, room >= 120 ? 121 : 32, Math.min(rows, 5) * 33);
    }

    /**
     * Раскладка поверх окна с ячейками; null — рядом с окном нет места, и плеер на это время не виден.
     * Окно, открытая книга рецептов и эффекты важнее: в правом верхнем углу плеер ужимается.
     */
    private Shape beside(Minecraft client, AbstractContainerScreen<?> screen) {
        LyraConfig config = mod.config();
        ContainerScreenAccessor window = (ContainerScreenAccessor) screen;
        int screenW = client.getWindow().getGuiScaledWidth(), screenH = client.getWindow().getGuiScaledHeight();
        int left = window.__MOD_ID__$left(), top = window.__MOD_ID__$top();
        int right = left + window.__MOD_ID__$width();
        // Окно сдвинуто вправо только открытой книгой рецептов: она с вкладками занимает ещё 180 точек слева.
        if (left > (screenW - window.__MOD_ID__$width()) / 2 + 1) left -= 180;
        Shape shape = shape(client, config.spot, config.buttons);
        // Окно стоит посередине, отсюда его высота; 28 сверху и снизу — вкладки.
        Place.Rect taken = new Place.Rect(left, top - 28, right - left, Math.max(166, screenH - 2 * top) + 56);
        Place.Rect effects = effectList(client, screen, right, top);
        if (!shape.rect().overlaps(taken) && (effects == null || !shape.rect().overlaps(effects))) return shape;
        if (config.spot.anchor() != Place.Anchor.TOP_RIGHT) return null;
        int edge = effects != null && effects.y() < Place.MARGIN + shape.rect().height()
                ? effects.x() + effects.width() : right;
        int width = Math.min(WIDTH, (int) ((screenW - Place.MARGIN - edge - 2) / shape.k()));
        if (width < NARROWEST) return null;
        Place.Rect rect = new Place.Rect(screenW - Place.MARGIN - (int) Math.ceil(width * shape.k()), Place.MARGIN,
                (int) Math.ceil(width * shape.k()), shape.rect().height());
        return new Shape(shape.unit(), shape.k(), width, shape.height(), shape.buttons(), rect);
    }

    void hud(__GRAPHICS__ graphics) {
        Minecraft client = Minecraft.getInstance();
        // Чат и окна с ячейками рисуют плеер сами, поверх себя.
        //? if >=26.2
        if (!visible(client) || client.gui.screen() instanceof ChatScreen
                || client.gui.screen() instanceof AbstractContainerScreen<?>
                || client.gui.screen() instanceof studio.hvoya.lyra.screen.MiniPositionScreen
                || client.gui.screen() instanceof studio.hvoya.lyra.screen.PlayerScreen) {
        //? else
        if (!visible(client) || client.screen instanceof ChatScreen
                || client.screen instanceof AbstractContainerScreen<?>
                || client.screen instanceof studio.hvoya.lyra.screen.MiniPositionScreen
                || client.screen instanceof studio.hvoya.lyra.screen.PlayerScreen) {
        //? end
            return;
        }
        draw(graphics, shape(client, mod.config().spot, false), -1, -1);
    }

    void overScreen(__GRAPHICS__ graphics, Screen screen, int mouseX, int mouseY) {
        Minecraft client = Minecraft.getInstance();
        //? if >=26.2
        if (screen != client.gui.screen() || !visible(client)) return;
        //? else
        if (screen != client.screen || !visible(client)) return;
        //? end
        Shape shape;
        if (screen instanceof ChatScreen) shape = shape(client, mod.config().spot, mod.config().buttons);
        else if (screen instanceof AbstractContainerScreen<?> container) shape = beside(client, container);
        else return;
        if (shape == null) return;
        draw(graphics, shape, mouseX, mouseY);
        buttonsOn = screen;
        drawn = shape.rect();
        drawnAt = System.nanoTime();
    }

    /** Закрытый экран не держим: вместе с инвентарём это и игрок, и весь мир. */
    void tick(Minecraft client) {
        //? if >=26.2
        if (buttonsOn != null && buttonsOn != client.gui.screen()) {
        //? else
        if (buttonsOn != null && buttonsOn != client.screen) {
        //? end
            buttonsOn = null;
            buttons.clear();
        }
    }

    /**
     * true — щелчок достался плееру, игра его не получит. Вся плашка забирает щелчки любой кнопкой:
     * щелчок мимо окна с предметом на курсоре игра считает приказом выбросить его.
     */
    boolean click(double x, double y, int pressed) {
        Minecraft client = Minecraft.getInstance();
        //? if >=26.2
        if (client.gui.screen() == null || client.gui.screen() != buttonsOn || System.nanoTime() - drawnAt > 500_000_000L
        //? else
        if (client.screen == null || client.screen != buttonsOn || System.nanoTime() - drawnAt > 500_000_000L
        //? end
                || !visible(client) || !drawn.contains(x, y)) {
            return false;
        }
        if (pressed != 0) return true;
        for (Button button : buttons) {
            if (!button.area().contains(x, y)) continue;
            switch (button.action()) {
                case PREVIOUS -> mod.command("previous");
                case TOGGLE -> mod.model().toggle(mod::report);
                case NEXT -> mod.command("next");
                case LIKE -> mod.like();
                case OPEN -> mod.openPlayer();
            }
            break;
        }
        return true;
    }

    /** Рисует по готовой раскладке; им же пользуется редактор положения. */
    public void draw(__GRAPHICS__ graphics, Shape shape, int mouseX, int mouseY) {
        LyraConfig config = mod.config();
        Model model = mod.model();
        Track track = model.track();
        if (track == null) {
            track = new Track("", net.minecraft.network.chat.Component.translatable("lyra.sample.title").getString(),
                    net.minecraft.network.chat.Component.translatable("lyra.sample.artist").getString(), "", 200_000,
                    "", "NONE", false);
        }
        Gfx gfx = new Gfx(graphics, mod.textures(), shape.unit());
        gfx.alpha(config.opacity / 100f);
        float k = shape.k();
        int x = Math.round(shape.rect().x() / k), y = Math.round(shape.rect().y() / k);
        int w = shape.width(), h = shape.height();
        int tint = model.state().background() == 0 ? 0xFF15151A : model.state().background();
        gfx.round(x, y, w, h, 6, Raster.mix(0xF00C0C10, tint & 0xF0FFFFFF, 0.28));
        buttons.clear();

        int left = x + PAD;
        int body = h - (shape.buttons() ? BUTTONS : 0);
        if (config.cover) {
            int cy = y + (body - COVER) / 2;
            drawCover(gfx, track, left, cy, COVER);
            buttons.add(new Button(Action.OPEN, area(left, cy, COVER, COVER, k)));
            left += COVER + 5;
        }
        int room = x + w - PAD - left;
        int line = y + PAD + 4;
        if (config.cover && height(config) - 2 * PAD > 9 + (config.artist ? 9 : 0) + (config.progress ? 7 : 0)) {
            line += (COVER - 9 - (config.artist ? 9 : 0) - (config.progress ? 7 : 0)) / 2;
        }
        gfx.marquee(track.title(), left, line, room, Gfx.Type.BOLD, WHITE);
        if (config.artist) {
            line += 9;
            gfx.marquee(track.artists(), left, line, room, Gfx.Type.SMALL, GREY);
        }
        if (config.progress) {
            long duration = model.duration();
            double part = duration <= 0 ? 0 : (double) model.position() / duration;
            String time = Times.clock(model.position());
            boolean withTime = room > 70;
            int bar = withTime ? room - gfx.width(time, Gfx.Type.SMALL) - 4 : room;
            int top = line + 7;
            gfx.round(left, top, bar, 2, 1, 0x40FFFFFF);
            gfx.round(left, top, Math.max(2, (int) Math.round(bar * part)), 2, 1, LyraMod.ACCENT);
            if (withTime) gfx.text(time, left + bar + 4, top + 1, Gfx.Type.SMALL, GREY);
        }
        if (shape.buttons()) {
            int middle = x + w / 2;
            int cy = y + body + 6;
            Action[] actions = {Action.PREVIOUS, Action.TOGGLE, Action.NEXT, Action.LIKE};
            for (int i = 0; i < actions.length; i++) {
                int cx = middle + (2 * i - 3) * Math.min(12, (w - 8) / 8);
                Place.Rect area = area(cx - 8, cy - 8, 16, 16, k);
                buttons.add(new Button(actions[i], area));
                boolean over = area.contains(mouseX, mouseY);
                if (over) gfx.round(cx - 8, cy - 8, 16, 16, 8, 0x26FFFFFF);
                Icon icon = switch (actions[i]) {
                    case PREVIOUS -> Icon.PREVIOUS;
                    case TOGGLE -> model.state().playing() ? Icon.PAUSE : Icon.PLAY;
                    case NEXT -> Icon.NEXT;
                    default -> track.liked() ? Icon.LIKE_FILLED : Icon.LIKE;
                };
                int color = actions[i] == Action.LIKE && track.liked() ? LyraMod.ACCENT
                        : actions[i] == Action.LIKE && !model.state().canLike() ? 0x60FFFFFF : WHITE;
                gfx.icon(icon, cx - 5, cy - 5, 10, color);
            }
        }
        gfx.end();
    }

    private void drawCover(Gfx gfx, Track track, int x, int y, int size) {
        Textures.Tex cover = mod.covers().get(track.cover(), size * gfx.unit, 4 * gfx.unit);
        if (cover != null) {
            gfx.image(cover, x, y);
        } else {
            gfx.round(x, y, size, size, 4, 0xFF26262E);
            gfx.icon(Icon.NOTE, x + size / 4, y + size / 4, size / 2, 0xFF6E707C);
        }
    }

    /** Из единиц плеера в точки интерфейса. */
    private static Place.Rect area(int x, int y, int w, int h, float k) {
        return new Place.Rect((int) (x * k), (int) (y * k), (int) Math.ceil(w * k), (int) Math.ceil(h * k));
    }
}
