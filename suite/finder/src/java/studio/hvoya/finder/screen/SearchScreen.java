package studio.hvoya.finder.screen;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import studio.hvoya.core.Draw;
import studio.hvoya.core.HvoyaMod;
import studio.hvoya.core.HvoyaScreen;
import studio.hvoya.finder.FinderMod;
import studio.hvoya.finder.Items;
import studio.hvoya.finder.logic.Chest;
import studio.hvoya.finder.logic.Memory;
import studio.hvoya.finder.logic.Search;
import studio.hvoya.finder.logic.StatusLine;

/** Окно поиска: строка, найденные предметы, по щелчку — подсветка сундуков. */
public class SearchScreen extends HvoyaScreen {
    private static final int WIDTH = 308;
    private static final int ROW = 24;
    private static final int TOP = 48;
    private static final int TIP_PLACES = 8;
    private static final int KEY_ENTER = 257;
    private static final int KEY_NUMPAD_ENTER = 335;

    private EditBox field;
    private String query = "";
    private List<Search.Result> results = List.of();
    /** Строится при открытии окна, а не на каждую букву. */
    private Search index;
    private boolean building;
    private static final long BUILD_NANOS = 4_000_000;
    private int scroll;
    private Component note;

    public SearchScreen(Screen parent) {
        super(Component.translatable("screen.hvoya_finder.search"), parent);
    }

    @Override
    protected void init() {
        int left = width / 2 - WIDTH / 2;
        field = new EditBox(font, left, 22, WIDTH - 24, 18, Component.translatable("screen.hvoya_finder.field"));
        field.setMaxLength(100);
        field.setValue(query);
        field.setResponder(value -> {
            query = value;
            scroll = 0;
            note = null;
            search();
        });
        addRenderableWidget(field);
        setInitialFocus(field);
        addRenderableWidget(Button.builder(Component.literal("⚙"),
                b -> HvoyaMod.open(OptionsScreen.create(this))).bounds(left + WIDTH - 20, 21, 20, 20).build());
        Button stop = addRenderableWidget(Button.builder(Component.translatable("screen.hvoya_finder.stop"), b -> {
            FinderMod.instance().highlight().clear();
            b.active = false;
        }).bounds(left, height - 26, 150, 20).build());
        stop.active = FinderMod.instance().highlight().active();
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(left + 158, height - 26, 150, 20).build());
        build();
        search();
    }

    private void build() {
        FinderMod mod = FinderMod.instance();
        Memory memory = mod.memory();
        Minecraft client = Minecraft.getInstance();
        index = memory == null || client.player == null ? null
                : new Search(memory, FinderMod.dimension(client), client.player.getX(), client.player.getEyeY(),
                client.player.getZ(), mod.settings().radius, Items::name, Items::translate);
        building = index != null && !index.step(BUILD_NANOS);
    }

    private void search() {
        results = index == null ? List.of() : index.find(query);
        scroll = Math.max(0, Math.min(scroll, results.size() - rows()));
    }

    private int rows() {
        return Math.max(1, (height - TOP - 32) / ROW);
    }

    private void pick(Search.Result result) {
        if (FinderMod.instance().highlight().start(result)) HvoyaMod.open(null);
        else note = Component.translatable("screen.hvoya_finder.elsewhere_only");
    }

    /** Номер строки под мышью или -1. */
    private int at(double x, double y) {
        int left = width / 2 - WIDTH / 2;
        if (x < left || x >= left + WIDTH || y < TOP || y >= TOP + rows() * ROW) return -1;
        int index = scroll + (int) (y - TOP) / ROW;
        return index < results.size() ? index : -1;
    }

    @Override
    protected boolean click(double x, double y, int button) {
        int index = button == 0 ? at(x, y) : -1;
        if (index < 0) return false;
        pick(results.get(index));
        return true;
    }

    @Override
    protected boolean scroll(double x, double y, double amount) {
        scroll = Math.max(0, Math.min(results.size() - rows(), scroll - (int) Math.signum(amount)));
        return true;
    }

    @Override
    protected boolean key(int key) {
        if ((key == KEY_ENTER || key == KEY_NUMPAD_ENTER) && !results.isEmpty()) {
            pick(results.get(0));
            return true;
        }
        return false;
    }

    @Override
    protected void draw(Draw draw, int mouseX, int mouseY) {
        int left = width / 2 - WIDTH / 2;
        // Память могла дочитаться уже после открытия окна.
        if (index == null && FinderMod.instance().memory() != null) {
            build();
            search();
        }
        // Большая память достраивается по чуть-чуть за кадр.
        if (building && index.step(BUILD_NANOS)) {
            building = false;
            search();
        }
        draw.centered(title, width / 2, 8, 0xFFFFFFFF);
        if (results.isEmpty()) {
            Memory memory = FinderMod.instance().memory();
            String why = building || FinderMod.instance().loading() ? "loading"
                    : memory == null || memory.chests.isEmpty() ? "empty" : "nothing";
            draw.centered(Component.translatable("screen.hvoya_finder." + why), width / 2, TOP + 12, 0xFFAAAAAA);
        }
        int hovered = at(mouseX, mouseY);
        for (int i = scroll; i < Math.min(results.size(), scroll + rows()); i++) {
            Search.Result result = results.get(i);
            int y = TOP + (i - scroll) * ROW;
            if (i == hovered) draw.fill(left, y, left + WIDTH, y + ROW - 2, 0x40FFFFFF);
            draw.item(Items.icon(result.id()), left + 3, y + 3);
            String total = "×" + result.total();
            // Книга с несколькими зачарованиями длиннее строки и наезжала бы на количество.
            String name = StatusLine.fit(result.name(), WIDTH - 32 - font.width(total), font::width);
            draw.text(Component.literal(name), left + 24, y + 2, 0xFFFFFFFF);
            draw.text(details(result), left + 24, y + 12, 0xFFAAAAAA);
            draw.text(Component.literal(total), left + WIDTH - 4 - font.width(total), y + 7, 0xFFFFFFFF);
        }
        if (note != null) draw.centered(note, width / 2, height - 40, 0xFFFFAA55);
        if (hovered >= 0) tooltip(draw, results.get(hovered), mouseX, mouseY);
    }

    private static Component details(Search.Result result) {
        Component count = Component.translatable("screen.hvoya_finder.chests", result.places().size());
        Search.Place first = result.places().get(0);
        return first.here()
                ? Component.translatable("screen.hvoya_finder.nearest", count, Math.round(first.distance()))
                : Component.translatable("screen.hvoya_finder.other_dimension", count, dimensionName(first.chest()));
    }

    private static Component dimensionName(Chest chest) {
        return switch (chest.dimension) {
            case "minecraft:overworld" -> Component.translatable("dimension.hvoya_finder.overworld");
            case "minecraft:the_nether" -> Component.translatable("dimension.hvoya_finder.nether");
            case "minecraft:the_end" -> Component.translatable("dimension.hvoya_finder.end");
            default -> Component.literal(chest.dimension);
        };
    }

    /** Где лежит: координаты, сколько и как далеко; чужие измерения только здесь и видны. */
    private void tooltip(Draw draw, Search.Result result, int mouseX, int mouseY) {
        List<Search.Place> places = result.places();
        int shown = Math.min(TIP_PLACES, places.size());
        Component[] lines = new Component[shown + (places.size() > shown ? 1 : 0)];
        for (int i = 0; i < shown; i++) {
            Search.Place place = places.get(i);
            Chest chest = place.chest();
            String at = chest.x + " " + chest.y + " " + chest.z + "  ×" + place.count() + "  ";
            lines[i] = Component.literal(at).append(place.here()
                    ? Component.translatable("screen.hvoya_finder.meters", Math.round(place.distance()))
                    : dimensionName(chest));
            if (chest.stale) {
                lines[i] = lines[i].copy().append(" · ").append(Component.translatable("screen.hvoya_finder.stale"));
            }
        }
        if (places.size() > shown) {
            lines[shown] = Component.translatable("screen.hvoya_finder.more", places.size() - shown);
        }
        int wide = 0;
        for (Component line : lines) wide = Math.max(wide, font.width(line));
        int x = Math.max(4, Math.min(mouseX + 10, width - wide - 8));
        int y = Math.max(4, Math.min(mouseY + 8, height - lines.length * 10 - 8));
        draw.fill(x - 4, y - 4, x + wide + 4, y + lines.length * 10 + 2, 0xF0100010);
        for (int i = 0; i < lines.length; i++) draw.text(lines[i], x, y + i * 10, 0xFFFFFFFF);
    }
}
