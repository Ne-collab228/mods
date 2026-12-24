package studio.hvoya.farmer.screen;

import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import studio.hvoya.farmer.FarmerConfig;
import studio.hvoya.farmer.Plant;
import studio.hvoya.farmer.Scheme;

/** Рисуем свою схему по клеткам: выбрать растение справа, щёлкнуть по клетке слева. */
public class SchemeEditorScreen extends Screen {
    private static final int CELL = 18;

    private final Screen parent;
    private final FarmerConfig config;
    /** Имя своей схемы, которую меняем; null — создаём новую (или копию готовой). */
    private final String previous;
    private final char[][] cells = new char[Scheme.MAX_SIZE][Scheme.MAX_SIZE];
    private int columns;
    private int rows;
    private Plant brush = Plant.WHEAT;
    private String name;
    private EditBox nameBox;
    private Button save;

    public SchemeEditorScreen(Screen parent, FarmerConfig config, Scheme source) {
        super(Component.translatable("screen.hvoya_farmer.editor"));
        this.parent = parent;
        this.config = config;
        this.previous = source == null || source.isPreset() ? null : source.id();
        this.columns = source == null ? 5 : Math.min(source.width(), Scheme.MAX_SIZE);
        this.rows = source == null ? 5 : Math.min(source.height(), Scheme.MAX_SIZE);
        for (int z = 0; z < Scheme.MAX_SIZE; z++) {
            for (int x = 0; x < Scheme.MAX_SIZE; x++) {
                cells[z][x] = source == null ? Plant.WHEAT.code : source.at(x, z).code;
            }
        }
        this.name = previous != null ? previous : "";
    }

    @Override
    protected void init() {
        int left = width / 2 - 154;
        for (int z = 0; z < rows; z++) {
            for (int x = 0; x < columns; x++) {
                int column = x;
                int row = z;
                addRenderableWidget(Button.builder(Component.empty(), b -> cells[row][column] = brush.code)
                        .bounds(left + x * CELL, 24 + z * CELL, CELL, CELL).build());
            }
        }
        int right = left + 176;
        Plant[] plants = Plant.values();
        for (int i = 0; i < plants.length; i++) {
            Plant plant = plants[i];
            addRenderableWidget(Button.builder(Component.empty(), b -> brush = plant)
                    .tooltip(Tooltip.create(plant.title()))
                    .bounds(right + (i % 5) * 24, 24 + (i / 5) * 24, 22, 22).build());
        }
        size(right, 92, "−", -1, 0);
        size(right + 108, 92, "+", 1, 0);
        size(right, 114, "−", 0, -1);
        size(right + 108, 114, "+", 0, 1);

        nameBox = new EditBox(font, right, 150, 132, 18, Component.translatable("screen.hvoya_farmer.name"));
        nameBox.setMaxLength(32);
        nameBox.setValue(name);
        nameBox.setHint(Component.translatable("screen.hvoya_farmer.name"));
        nameBox.setResponder(value -> {
            name = value;
            refresh();
        });
        addRenderableWidget(nameBox);

        save = addRenderableWidget(Button.builder(Component.translatable("screen.hvoya_farmer.save"), b -> store())
                .bounds(width / 2 - 102, height - 26, 100, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(width / 2 + 2, height - 26, 100, 20).build());
        refresh();
    }

    private void size(int x, int y, String text, int dx, int dz) {
        Button button = Button.builder(Component.literal(text), b -> {
            columns = Math.max(1, Math.min(Scheme.MAX_SIZE, columns + dx));
            rows = Math.max(1, Math.min(Scheme.MAX_SIZE, rows + dz));
            rebuildWidgets();
        }).bounds(x, y, 24, 20).build();
        addRenderableWidget(button);
    }

    /** Без названия не сохраняем, и чужую схему с тем же названием не затираем. */
    private void refresh() {
        if (save == null) return;
        String trimmed = name.trim();
        boolean taken = !trimmed.equals(previous)
                && config.schemes.stream().anyMatch(s -> s.id().equalsIgnoreCase(trimmed));
        save.active = !trimmed.isEmpty() && !trimmed.startsWith("preset:") && !taken;
    }

    private void store() {
        List<String> result = Arrays.stream(cells).limit(rows).map(row -> new String(row, 0, columns)).toList();
        config.putScheme(new Scheme(name.trim(), result), previous);
        onClose();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int left = width / 2 - 154;
        int right = left + 176;
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        for (int z = 0; z < rows; z++) {
            for (int x = 0; x < columns; x++) {
                icon(graphics, Plant.of(cells[z][x]), left + x * CELL + 1, 24 + z * CELL + 1);
            }
        }
        Plant[] plants = Plant.values();
        for (int i = 0; i < plants.length; i++) {
            int x = right + (i % 5) * 24;
            int y = 24 + (i / 5) * 24;
            if (plants[i] == brush) graphics.renderOutline(x - 1, y - 1, 24, 24, 0xFFFFFF55);
            icon(graphics, plants[i], x + 3, y + 3);
        }
        graphics.drawString(font, brush.title(), right, 76, 0xFFFFFF55);
        graphics.drawCenteredString(font, Component.translatable("screen.hvoya_farmer.width", columns),
                right + 66, 98, 0xFFFFFFFF);
        graphics.drawCenteredString(font, Component.translatable("screen.hvoya_farmer.depth", rows),
                right + 66, 120, 0xFFFFFFFF);
    }

    private static void icon(GuiGraphics graphics, Plant plant, int x, int y) {
        graphics.renderItem(new ItemStack(plant.item), x, y);
    }
}
