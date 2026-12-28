package studio.hvoya.hud;

import java.util.HashMap;
import java.util.Map;
import studio.hvoya.hud.logic.Layout;

/** Настройки. Лежат в config/hvoya_hud.json. */
public class HudConfig {
    /** Весь HUD: переключается клавишей F7. */
    public boolean visible = true;
    public boolean coords = true;
    public boolean otherDimension = true;
    public boolean durability = true;
    public boolean warning = true;
    public boolean dawn = true;
    public boolean dawnAlways = false;
    public boolean harvest = true;
    public boolean background = true;
    public boolean shadow = true;
    /** Размер в процентах: 50–200. */
    public int scale = 100;
    /** «Мало прочности» — не больше стольких процентов. */
    public int threshold = 10;

    public Layout.Placement coordsPlace = defaultPlace(Widget.COORDS);
    public Layout.Placement dawnPlace = defaultPlace(Widget.DAWN);
    public Layout.Placement harvestPlace = defaultPlace(Widget.HARVEST);
    public Layout.Placement durabilityPlace = defaultPlace(Widget.DURABILITY);
    /** Последние «свободные» места: выбор угла и обратно не теряет перетащенное. */
    public Map<Widget, Layout.Placement> freePlaces = new HashMap<>();

    /** Углы по умолчанию не задевают хотбар, чат и значки эффектов справа сверху. */
    public static Layout.Placement defaultPlace(Widget widget) {
        return Layout.Placement.corner(widget == Widget.DURABILITY
                ? Layout.Anchor.BOTTOM_RIGHT : Layout.Anchor.TOP_LEFT);
    }

    public Layout.Placement place(Widget widget) {
        return switch (widget) {
            case COORDS -> coordsPlace;
            case DAWN -> dawnPlace;
            case HARVEST -> harvestPlace;
            case DURABILITY -> durabilityPlace;
        };
    }

    public void place(Widget widget, Layout.Placement place) {
        if (place.anchor() == Layout.Anchor.FREE) freePlaces.put(widget, place);
        switch (widget) {
            case COORDS -> coordsPlace = place;
            case DAWN -> dawnPlace = place;
            case HARVEST -> harvestPlace = place;
            case DURABILITY -> durabilityPlace = place;
        }
    }

    public boolean enabled(Widget widget) {
        return switch (widget) {
            case COORDS -> coords;
            case DAWN -> dawn;
            case HARVEST -> harvest;
            case DURABILITY -> durability;
        };
    }

    /** Чинит то, что могли испортить руками в файле. */
    public void clean() {
        scale = Math.max(50, Math.min(200, scale));
        threshold = Math.max(1, Math.min(50, threshold));
        if (freePlaces == null) freePlaces = new HashMap<>();
        freePlaces.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null
                || entry.getValue().anchor() != Layout.Anchor.FREE);
        for (Widget widget : Widget.values()) {
            Layout.Placement place = place(widget);
            if (place == null || place.anchor() == null) place(widget, defaultPlace(widget));
        }
    }
}
