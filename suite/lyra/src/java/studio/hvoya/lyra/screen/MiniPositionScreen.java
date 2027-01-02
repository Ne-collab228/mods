package studio.hvoya.lyra.screen;

import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//? if >=1.21.11
import net.minecraft.client.input.MouseButtonEvent;
//? end
import studio.hvoya.core.Draw;
import studio.hvoya.core.HvoyaScreen;
import studio.hvoya.lyra.LyraMod;
import studio.hvoya.lyra.MiniPlayer;
import studio.hvoya.lyra.logic.Place;

/** Редактор положения мини-плеера: тащить мышью, прилипает к краям; правая кнопка — на место. */
public final class MiniPositionScreen extends HvoyaScreen {
    private final LyraMod mod;
    private Place.Rect held;
    private double grabX, grabY;
    private boolean moved;

    public MiniPositionScreen(LyraMod mod, Screen parent) {
        super(Component.translatable("screen.hvoya_lyra.editor"), parent);
        this.mod = mod;
    }

    /** Без размытия: видно, рядом с чем ставишь. */
    @Override
    //? if >=26.1
    public void extractBackground(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
    }
    //? else
    public void renderBackground(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
    }
    //? end

    private MiniPlayer.Shape shape() {
        MiniPlayer.Shape shape = mod.mini().shape(minecraft, mod.config().spot, false);
        if (held == null) return shape;
        return new MiniPlayer.Shape(shape.unit(), shape.k(), shape.width(), shape.height(), false, held);
    }

    @Override
    //? if >=26.1
    public void extractRenderState(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    //? else
    public void render(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
    //? end
        MiniPlayer.Shape shape = shape();
        mod.mini().draw(graphics, shape, -1, -1);
    }

    @Override
    protected void draw(Draw draw, int mouseX, int mouseY) {
        Place.Rect r = shape().rect();
        draw.outline(r.x() - 1, r.y() - 1, r.width() + 2, r.height() + 2, held != null ? LyraMod.ACCENT : 0x80FFFFFF);
        Component first = Component.translatable("screen.hvoya_lyra.editor_help1");
        Component second = Component.translatable("screen.hvoya_lyra.editor_help2");
        draw.centered(first, width / 2, height / 2 - 10, 0xFFFFFFFF);
        draw.centered(second, width / 2, height / 2 + 2, 0xFFFFFFFF);
    }

    private boolean pressed(double x, double y, int button) {
        Place.Rect rect = shape().rect();
        if (!rect.contains(x, y)) return false;
        if (button == 1) {
            mod.config().spot = Place.Spot.corner(Place.Anchor.TOP_RIGHT);
            mod.save();
        } else if (button == 0) {
            held = rect;
            moved = false;
            grabX = x - rect.x();
            grabY = y - rect.y();
        }
        return true;
    }

    private boolean moving(double x, double y) {
        if (held == null) return false;
        Place.Rect next = Place.snap(new Place.Rect((int) (x - grabX), (int) (y - grabY), held.width(), held.height()),
                width, height);
        if (next.x() != held.x() || next.y() != held.y()) moved = true;
        held = next;
        return true;
    }

    private boolean released() {
        if (held == null) return false;
        // Простой щелчок без перетаскивания не должен менять способ привязки.
        if (moved) {
            mod.config().spot = Place.spotOf(held, width, height);
            if (mod.config().spot.anchor() == Place.Anchor.FREE) mod.config().freeSpot = mod.config().spot;
            mod.save();
        }
        held = null;
        return true;
    }

    //? if >=1.21.11
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        //? if >=26.3
        return pressed(event.x(), event.y(), LyraMod.mouseButton(event.button())) || super.mouseClicked(event, doubled);
        //? else
        return pressed(event.x(), event.y(), event.button()) || super.mouseClicked(event, doubled);
        //? end
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return moving(event.x(), event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return released() || super.mouseReleased(event);
    }
    //? else
    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return pressed(x, y, button) || super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return moving(x, y) || super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return released() || super.mouseReleased(x, y, button);
    }
    //? end
}
