package studio.hvoya.hud;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import studio.hvoya.core.Draw;
import studio.hvoya.hud.logic.DayClock;
import studio.hvoya.hud.logic.Layout;
import studio.hvoya.hud.logic.Navigation;
import studio.hvoya.hud.logic.SteadyWidths;
import studio.hvoya.hud.logic.TimeFormat;
import studio.hvoya.hud.logic.Wear;

/** Содержимое блоков и их отрисовка: одно и то же в игре и в редакторе положения. */
public final class HudView {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFAAAAAA;
    private static final int PAD = 3;
    public static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    /** Строка блока; icon — null, если значка нет. */
    private record Line(ItemStack icon, Component text, int color) {
        int height() {
            return icon == null ? 10 : 18;
        }
    }

    public record Panel(Widget widget, List<Line> lines, int width, int height) {
        /** Размер на экране с учётом масштаба. */
        public Layout.Box box(HudConfig config) {
            return new Layout.Box(config.place(widget), scaled(width, config), scaled(height, config));
        }

        private static int scaled(int size, HudConfig config) {
            return (size * config.scale + 99) / 100;
        }
    }

    /** Чтобы раскладка не дёргалась от каждой цифры. */
    public static final SteadyWidths WIDTHS = new SteadyWidths();

    private HudView() {
    }

    /**
     * Включённые блоки, которым есть что показать. sample — для редактора: пустые блоки
     * заменяются примерами, чтобы их тоже можно было поставить на место.
     */
    public static List<Panel> panels(Minecraft client, HudConfig config, DayClock clock, boolean sample) {
        List<Panel> panels = new ArrayList<>();
        for (Widget widget : Widget.values()) {
            if (!config.enabled(widget)) continue;
            List<Line> lines = switch (widget) {
                case COORDS -> coords(client, config);
                case DAWN -> dawn(client, config, clock);
                case HARVEST -> harvest();
                case DURABILITY -> durability(client, config);
            };
            if (sample && lines.isEmpty()) lines = sample(widget);
            if (lines.isEmpty()) continue;
            int width = 0;
            int height = 0;
            for (Line line : lines) {
                width = Math.max(width, (line.icon() == null ? 0 : 19) + client.font.width(line.text()));
                height += line.height();
            }
            panels.add(new Panel(widget, lines, WIDTHS.of(widget, width + 2 * PAD), height + 2 * PAD - 1));
        }
        return panels;
    }

    public static List<Layout.Rect> layout(List<Panel> panels, HudConfig config, int screenW, int screenH) {
        List<Layout.Box> boxes = new ArrayList<>(panels.size());
        for (Panel panel : panels) boxes.add(panel.box(config));
        return Layout.arrange(boxes, screenW, screenH);
    }

    public static void draw(Draw draw, HudConfig config, Panel panel, Layout.Rect rect) {
        if (rect.width() == 0) return;
        float scale = config.scale / 100f;
        // Ужатый блок: в тесном окне он меньше выбранного размера.
        if (rect.height() < panel.box(config).height()) scale = (float) rect.height() / panel.height();
        draw.push();
        draw.translate(rect.x(), rect.y());
        draw.scale(scale);
        if (config.background) draw.fill(0, 0, panel.width(), panel.height(), 0x80000000);
        int y = PAD;
        for (Line line : panel.lines()) {
            int x = PAD;
            if (line.icon() != null) {
                if (!line.icon().isEmpty()) draw.item(line.icon(), x, y);
                x += 19;
            }
            draw.text(line.text(), x, line.icon() == null ? y : y + 5, line.color(), config.shadow);
            y += line.height();
        }
        draw.pop();
    }

    private static List<Line> coords(Minecraft client, HudConfig config) {
        LocalPlayer player = client.player;
        List<Line> lines = new ArrayList<>();
        if (player == null || client.level == null) return lines;
        lines.add(text(Component.literal("XYZ " + floor(player.getX()) + " " + floor(player.getY())
                + " " + floor(player.getZ())), WHITE));
        float yaw = player.getYRot();
        lines.add(text(Component.translatable("hud.hvoya_hud.facing",
                Component.translatable("direction.hvoya_hud." + Navigation.side(yaw)), Navigation.axis(yaw)), GREY));
        if (config.otherDimension && client.level.dimension() == Level.OVERWORLD) {
            lines.add(text(Component.translatable("hud.hvoya_hud.nether",
                    Navigation.toNether(player.getX()), Navigation.toNether(player.getZ())), GREY));
        } else if (config.otherDimension && client.level.dimension() == Level.NETHER) {
            lines.add(text(Component.translatable("hud.hvoya_hud.overworld",
                    Navigation.toOverworld(player.getX()), Navigation.toOverworld(player.getZ())), GREY));
        }
        return lines;
    }

    private static long floor(double value) {
        return (long) Math.floor(value);
    }

    private static List<Line> dawn(Minecraft client, HudConfig config, DayClock clock) {
        // В Аду, Краю и других мирах с вечным временем рассвета не бывает.
        if (client.level == null || client.level.dimensionType().hasFixedTime() || !clock.running()) {
            return new ArrayList<>();
        }
        long time = client.level.getDayTime();
        if (!config.dawnAlways && !TimeFormat.isNight(time)) return new ArrayList<>();
        return new ArrayList<>(List.of(text(Component.translatable("hud.hvoya_hud.dawn",
                TimeFormat.clock(TimeFormat.secondsUntilDawn(time))), WHITE)));
    }

    private static List<Line> harvest() {
        // Пока за сеанс ничего не собрано, блок не занимает место.
        if (Harvest.WINDOW.total() == 0) return new ArrayList<>();
        return new ArrayList<>(List.of(harvestLine(Harvest.WINDOW.lastHour(Harvest.now()), Harvest.WINDOW.total())));
    }

    private static Line harvestLine(long hour, long total) {
        return text(Component.translatable("hud.hvoya_hud.harvest", hour, total), WHITE);
    }

    private static List<Line> durability(Minecraft client, HudConfig config) {
        List<Line> lines = new ArrayList<>();
        if (client.player == null) return lines;
        boolean blink = Harvest.now() / 400 % 2 == 0;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = client.player.getItemBySlot(slot);
            if (!stack.isDamageableItem()) continue;
            int max = stack.getMaxDamage();
            int damage = stack.getDamageValue();
            int color = Wear.color(max, damage);
            if (config.warning && blink && Wear.isLow(max, damage, config.threshold)) color = WHITE;
            lines.add(new Line(stack, Component.literal(Integer.toString(Wear.left(max, damage))), color));
        }
        return lines;
    }

    private static List<Line> sample(Widget widget) {
        return switch (widget) {
            case COORDS -> List.of(text(Component.literal("XYZ 128 64 -256"), WHITE));
            case DAWN -> List.of(text(Component.translatable("hud.hvoya_hud.dawn", "7:30"), WHITE));
            case HARVEST -> List.of(harvestLine(64, 128));
            // Вне мира предметы создавать не из чего: вместо значка пустое место.
            case DURABILITY -> List.of(new Line(ItemStack.EMPTY, Component.literal("1561"), 0xFF00FF40),
                    new Line(ItemStack.EMPTY, Component.literal("120"), 0xFFFFFF40));
        };
    }

    private static Line text(Component text, int color) {
        return new Line(null, text, color);
    }
}
