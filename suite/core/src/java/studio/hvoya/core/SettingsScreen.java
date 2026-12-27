package studio.hvoya.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Окно настроек в духе Hvoya Farmer: кнопки в два столбца, страницы, «Готово».
 * Строки добавляются после создания; виджеты строятся заново при каждом открытии.
 */
public class SettingsScreen extends HvoyaScreen {
    private static final int WIDTH = 308;
    private static final int HALF = 152;
    private static final int TOP = 22;
    private static final int ROW = 22;

    /** make == null — это пояснение на всю ширину. */
    private record Entry(Function<int[], AbstractWidget> make, Component note) {
    }

    private record Placed(Component note, int y) {
    }

    private final Runnable onSave;
    private final List<Entry> entries = new ArrayList<>();
    private final List<Placed> notes = new ArrayList<>();
    private int page;

    public SettingsScreen(Component title, Screen parent, Runnable onSave) {
        super(title, parent);
        this.onSave = onSave;
    }

    public void toggle(Component label, BooleanSupplier value, Consumer<Boolean> set) {
        widget(area -> Button.builder(state(label, value.getAsBoolean()), b -> {
            set.accept(!value.getAsBoolean());
            onSave.run();
            b.setMessage(state(label, value.getAsBoolean()));
        }).bounds(area[0], area[1], area[2], 20).build());
    }

    /** Щелчок выбирает следующее значение по кругу. */
    public <V> void choice(Component label, List<V> values, Supplier<V> value, Consumer<V> set,
                           Function<V, Component> name) {
        widget(area -> Button.builder(option(label, name.apply(value.get())), b -> {
            set.accept(values.get((values.indexOf(value.get()) + 1) % values.size()));
            onSave.run();
            b.setMessage(option(label, name.apply(value.get())));
        }).bounds(area[0], area[1], area[2], 20).build());
    }

    public void slider(Component label, int min, int max, int step, IntSupplier value, IntConsumer set,
                       IntFunction<Component> name) {
        widget(area -> new Slider(area[0], area[1], area[2], label, min, max, step, value, set, name));
    }

    public void button(Component label, Runnable action) {
        widget(area -> Button.builder(label, b -> action.run()).bounds(area[0], area[1], area[2], 20).build());
    }

    public void note(Component text) {
        entries.add(new Entry(null, text));
    }

    private void widget(Function<int[], AbstractWidget> make) {
        entries.add(new Entry(make, null));
    }

    private static Component state(Component label, boolean on) {
        return option(label, on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    private static Component option(Component label, Component value) {
        return CommonComponents.optionNameValue(label, value);
    }

    @Override
    protected void init() {
        // Раскладываем по страницам: кнопки по две в ряд, пояснение занимает весь ряд.
        int rows = Math.max(1, (height - TOP - 30) / ROW);
        int left = width / 2 - WIDTH / 2;
        int row = 0, column = 0, pages = 1;
        int[][] places = new int[entries.size()][];
        for (int i = 0; i < entries.size(); i++) {
            boolean wide = entries.get(i).make == null;
            if (wide && column > 0) {
                row++;
                column = 0;
            }
            if (row >= rows) {
                pages++;
                row = 0;
            }
            places[i] = new int[] {left + column * (HALF + 4), TOP + row * ROW, HALF, pages - 1};
            if (wide || column == 1) {
                row++;
                column = 0;
            } else {
                column = 1;
            }
        }
        page = Math.min(page, pages - 1);
        notes.clear();
        for (int i = 0; i < entries.size(); i++) {
            if (places[i][3] != page) continue;
            Entry entry = entries.get(i);
            if (entry.make == null) notes.add(new Placed(entry.note, places[i][1] + 6));
            else addRenderableWidget(entry.make.apply(places[i]));
        }
        if (pages > 1) {
            int count = pages;
            addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(count - 1, count))
                    .bounds(left, height - 26, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1, count))
                    .bounds(left + 22, height - 26, 20, 20).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 75, height - 26, 150, 20).build());
    }

    private void turn(int by, int pages) {
        page = (page + by) % pages;
        rebuildWidgets();
    }

    @Override
    protected void draw(Draw draw, int mouseX, int mouseY) {
        draw.centered(title, width / 2, 8, 0xFFFFFFFF);
        for (Placed placed : notes) {
            draw.text(placed.note, width / 2 - WIDTH / 2, placed.y, 0xFFAAAAAA);
        }
    }

    private class Slider extends AbstractSliderButton {
        private final Component label;
        private final int min, max, step;
        private final IntSupplier get;
        private final IntConsumer set;
        private final IntFunction<Component> name;

        Slider(int x, int y, int width, Component label, int min, int max, int step, IntSupplier get, IntConsumer set,
               IntFunction<Component> name) {
            super(x, y, width, 20, CommonComponents.EMPTY, (double) (get.getAsInt() - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.get = get;
            this.set = set;
            this.name = name;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(option(label, name.apply(get.getAsInt())));
        }

        @Override
        protected void applyValue() {
            int picked = Math.min(max, min + (int) Math.round(value * (max - min) / step) * step);
            if (picked == get.getAsInt()) return;
            set.accept(picked);
            onSave.run();
        }
    }
}
