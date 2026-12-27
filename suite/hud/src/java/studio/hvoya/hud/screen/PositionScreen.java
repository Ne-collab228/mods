package studio.hvoya.hud.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import studio.hvoya.core.Draw;
import studio.hvoya.core.HvoyaScreen;
import studio.hvoya.hud.HudConfig;
import studio.hvoya.hud.HudMod;
import studio.hvoya.hud.HudView;
import studio.hvoya.hud.Widget;
import studio.hvoya.hud.logic.Layout;

/** Редактор положения: блоки таскают мышью, они прилипают к краям. Правая кнопка возвращает на место. */
public class PositionScreen extends HvoyaScreen {
    private final HudMod mod;
    /** Что и где нарисовано в последнем кадре: по этому ищем блок под мышью. */
    private final List<HudView.Panel> panels = new ArrayList<>();
    private List<Layout.Rect> rects = List.of();
    private Widget dragged;
    private Layout.Rect held;
    private double grabX;
    private double grabY;

    public PositionScreen(HudMod mod, Screen parent) {
        super(Component.translatable("screen.hvoya_hud.editor"), parent);
        this.mod = mod;
    }

    @Override
    protected void draw(Draw draw, int mouseX, int mouseY) {
        HudConfig config = mod.config();
        panels.clear();
        panels.addAll(HudView.panels(minecraft, config, mod.clock(), true));
        rects = new ArrayList<>(HudView.layout(panels, config, width, height));
        for (int i = 0; i < panels.size(); i++) {
            Layout.Rect rect = panels.get(i).widget() == dragged ? held : rects.get(i);
            rects.set(i, rect);
            if (rect.width() == 0) continue;
            HudView.draw(draw, config, panels.get(i), rect);
            draw.outline(rect.x() - 1, rect.y() - 1, rect.width() + 2, rect.height() + 2,
                    panels.get(i).widget() == dragged ? 0xFF4FB36A : 0x80FFFFFF);
        }
        hint(draw, Component.translatable("screen.hvoya_hud.editor_help1"), height / 2 - 10);
        hint(draw, Component.translatable("screen.hvoya_hud.editor_help2"), height / 2 + 2);
    }

    private void hint(Draw draw, Component text, int y) {
        draw.text(text, (width - draw.textWidth(text)) / 2, y, 0xFFFFFFFF, true);
    }

    @Override
    protected boolean click(double x, double y, int button) {
        for (int i = rects.size() - 1; i >= 0; i--) {
            Layout.Rect rect = rects.get(i);
            if (!rect.contains(x, y)) continue;
            Widget widget = panels.get(i).widget();
            if (button == 1) {
                mod.config().place(widget, HudConfig.defaultPlace(widget));
                mod.save();
            } else if (button == 0) {
                dragged = widget;
                held = rect;
                grabX = x - rect.x();
                grabY = y - rect.y();
            }
            return true;
        }
        return false;
    }

    @Override
    protected boolean drag(double x, double y, int button, double dx, double dy) {
        if (dragged == null) return false;
        List<Layout.Rect> others = new ArrayList<>();
        for (int i = 0; i < rects.size(); i++) {
            if (panels.get(i).widget() != dragged) others.add(rects.get(i));
        }
        held = Layout.snap(new Layout.Rect((int) (x - grabX), (int) (y - grabY), held.width(), held.height()),
                others, width, height);
        return true;
    }

    @Override
    protected void release(double x, double y, int button) {
        if (dragged == null || button != 0) return;
        // Простой щелчок без перетаскивания не должен менять способ привязки.
        for (int i = 0; i < panels.size(); i++) {
            if (panels.get(i).widget() != dragged) continue;
            if (moved(i)) mod.config().place(dragged, Layout.placementOf(held, width, height));
        }
        dragged = null;
        mod.save();
    }

    private boolean moved(int index) {
        Layout.Rect before = HudView.layout(panels, mod.config(), width, height).get(index);
        return before.x() != held.x() || before.y() != held.y();
    }
}
