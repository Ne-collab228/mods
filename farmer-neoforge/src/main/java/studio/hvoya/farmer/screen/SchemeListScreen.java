package studio.hvoya.farmer.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import studio.hvoya.farmer.FarmerConfig;
import studio.hvoya.farmer.Plant;
import studio.hvoya.farmer.Scheme;

/** Список готовых и своих схем. Если передан onPick, здесь выбирают схему для зоны. */
public class SchemeListScreen extends Screen {
    private static final int ROWS = 6;
    private static final int[] COLORS = {
            0xFF3F76E4, 0xFFDCBB65, 0xFFFF8E09, 0xFFC8A45C, 0xFFA4272C, 0xFFE38A1D, 0xFF5E9C27, 0xFF9BE27A, 0xFF8B1A2E};

    private final Screen parent;
    private final FarmerConfig config;
    private final Consumer<Scheme> onPick;
    private final List<Scheme> shown = new ArrayList<>();
    private int page;

    public SchemeListScreen(Screen parent, FarmerConfig config, Consumer<Scheme> onPick) {
        super(Component.translatable(onPick == null
                ? "screen.hvoya_farmer.schemes" : "screen.hvoya_farmer.pick_scheme"));
        this.parent = parent;
        this.config = config;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        int left = width / 2 - 154;
        List<Scheme> all = config.allSchemes();
        int pages = Math.max(1, (all.size() + ROWS - 1) / ROWS);
        page = Math.min(page, pages - 1);
        shown.clear();
        shown.addAll(all.subList(page * ROWS, Math.min(all.size(), (page + 1) * ROWS)));
        for (int i = 0; i < shown.size(); i++) {
            Scheme scheme = shown.get(i);
            int y = 24 + i * 28;
            if (onPick != null) {
                addRenderableWidget(Button.builder(Component.translatable("screen.hvoya_farmer.pick"), b -> {
                    onPick.accept(scheme);
                    onClose();
                }).bounds(left + 184, y + 3, 54, 20).build());
            }
            addRenderableWidget(Button.builder(
                    Component.translatable(scheme.isPreset() ? "screen.hvoya_farmer.copy" : "screen.hvoya_farmer.edit"),
                    b -> minecraft.setScreen(new SchemeEditorScreen(this, config, scheme)))
                    .bounds(left + 240, y + 3, 50, 20).build());
            if (!scheme.isPreset()) {
                Button delete = Button.builder(Component.literal("✕"), b -> {
                    config.schemes.remove(scheme);
                    config.save();
                    rebuildWidgets();
                }).bounds(left + 292, y + 3, 16, 20).build();
                // Схему, по которой засажена зона, удалить нельзя.
                delete.active = !config.isUsed(scheme);
                addRenderableWidget(delete);
            }
        }
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                page = Math.floorMod(page - 1, pages);
                rebuildWidgets();
            }).bounds(left, height - 26, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                page = (page + 1) % pages;
                rebuildWidgets();
            }).bounds(left + 22, height - 26, 20, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("screen.hvoya_farmer.new_scheme"),
                b -> minecraft.setScreen(new SchemeEditorScreen(this, config, null)))
                .bounds(width / 2 - 102, height - 26, 120, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
                .bounds(width / 2 + 22, height - 26, 80, 20).build());
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int left = width / 2 - 154;
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        for (int i = 0; i < shown.size(); i++) {
            Scheme scheme = shown.get(i);
            int y = 24 + i * 28;
            preview(graphics, scheme, left, y);
            graphics.drawString(font, font.plainSubstrByWidth(scheme.title().getString(), 150),
                    left + 31, y + 9, 0xFFFFFFFF);
        }
    }

    /** Картинка 9×9: так видно, как узор повторяется на поле. */
    private static void preview(GuiGraphics graphics, Scheme scheme, int x, int y) {
        for (int column = 0; column < 9; column++) {
            for (int row = 0; row < 9; row++) {
                Plant plant = scheme.at(column, row);
                graphics.fill(x + column * 3, y + row * 3, x + column * 3 + 3, y + row * 3 + 3,
                        COLORS[plant.ordinal()]);
            }
        }
    }
}
