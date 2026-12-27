package studio.hvoya.farmer.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import studio.hvoya.farmer.FarmerConfig;
import studio.hvoya.farmer.Scheme;
import studio.hvoya.farmer.Zone;

/** Главное окно настроек: переключатели и список зон этого мира. */
public class SettingsScreen extends Screen {
    private static final int ROWS = 3;
    private final FarmerConfig config;
    /** Откуда открыли: список модов или null, если клавишей прямо из игры. */
    private final Screen parent;
    private final List<Zone> shown = new ArrayList<>();
    private int page;

    public SettingsScreen(FarmerConfig config, Screen parent) {
        super(Component.translatable("screen.hvoya_farmer.settings"));
        this.config = config;
        this.parent = parent;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    protected void init() {
        int left = width / 2 - 154;
        toggle(left, 22, "harvest", () -> config.harvest, () -> config.harvest = !config.harvest);
        toggle(left + 156, 22, "plant", () -> config.plant, () -> config.plant = !config.plant);
        toggle(left, 44, "bone_meal", () -> config.boneMeal, () -> config.boneMeal = !config.boneMeal);
        toggle(left + 156, 44, "only_zones", () -> config.onlyZones, () -> config.onlyZones = !config.onlyZones);
        toggle(left, 66, "show_zones", () -> config.showZones, () -> config.showZones = !config.showZones);
        toggle(left + 156, 66, "walk", () -> config.walk, () -> config.walk = !config.walk);
        addRenderableWidget(Button.builder(Component.translatable("screen.hvoya_farmer.schemes"),
                b -> minecraft.setScreen(new SchemeListScreen(this, config, null)))
                .bounds(left, 88, 308, 20).build());

        // Из главного меню мира нет, и зон показывать не из чего.
        String world = FarmerConfig.worldId(minecraft);
        List<Zone> zones = config.zones.stream().filter(z -> z.world().equals(world)).toList();
        int pages = Math.max(1, (zones.size() + ROWS - 1) / ROWS);
        page = Math.min(page, pages - 1);
        shown.clear();
        shown.addAll(zones.subList(page * ROWS, Math.min(zones.size(), (page + 1) * ROWS)));
        for (int i = 0; i < shown.size(); i++) {
            Zone zone = shown.get(i);
            int y = 126 + i * 22;
            addRenderableWidget(Button.builder(Component.translatable("screen.hvoya_farmer.change"),
                    b -> minecraft.setScreen(new SchemeListScreen(this, config,
                            scheme -> replace(zone, zone.withScheme(scheme.id())))))
                    .bounds(left + 180, y, 54, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("screen.hvoya_farmer.turn"), b -> {
                replace(zone, zone.turned());
                rebuildWidgets();
            }).bounds(left + 236, y, 54, 20).build());
            addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
                config.zones.remove(zone);
                config.save();
                rebuildWidgets();
            }).bounds(left + 292, y, 16, 20).build());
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
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 75, height - 26, 150, 20).build());
    }

    private void replace(Zone old, Zone updated) {
        int index = config.zones.indexOf(old);
        if (index >= 0) config.zones.set(index, updated);
        config.save();
    }

    private void toggle(int x, int y, String name, BooleanSupplier value, Runnable flip) {
        addRenderableWidget(Button.builder(label(name, value.getAsBoolean()), b -> {
            flip.run();
            config.save();
            b.setMessage(label(name, value.getAsBoolean()));
        }).bounds(x, y, 152, 20).build());
    }

    private static Component label(String name, boolean on) {
        return CommonComponents.optionNameValue(Component.translatable("option.hvoya_farmer." + name),
                on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int left = width / 2 - 154;
        graphics.drawCenteredString(font, title, width / 2, 8, 0xFFFFFFFF);
        graphics.drawString(font, Component.translatable("screen.hvoya_farmer.zones"), left, 114, 0xFFFFFFFF);
        if (shown.isEmpty()) {
            graphics.drawString(font, Component.translatable("screen.hvoya_farmer.zones_help1"), left, 132, 0xFFAAAAAA);
            graphics.drawString(font, Component.translatable("screen.hvoya_farmer.zones_help2"), left, 144, 0xFFAAAAAA);
        }
        for (int i = 0; i < shown.size(); i++) {
            Zone zone = shown.get(i);
            Scheme scheme = config.scheme(zone.scheme());
            int y = 126 + i * 22;
            Component name = scheme == null ? Component.literal("?") : scheme.title();
            graphics.drawString(font, font.plainSubstrByWidth(name.getString(), 176), left, y + 1, 0xFFFFFFFF);
            graphics.drawString(font, (zone.x2() - zone.x1() + 1) + "×" + (zone.z2() - zone.z1() + 1)
                    + "  X " + zone.x1() + "  Z " + zone.z1(), left, y + 11, 0xFFAAAAAA);
        }
    }
}
