package studio.hvoya.finder;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;
import studio.hvoya.core.Draw;
import studio.hvoya.finder.logic.Chest;
import studio.hvoya.finder.logic.Compass;
import studio.hvoya.finder.logic.Pos;
import studio.hvoya.finder.logic.Search;
import studio.hvoya.finder.logic.StatusLine;
import studio.hvoya.finder.logic.Stored;
import studio.hvoya.finder.mixin.BlockDisplayAccessor;
import studio.hvoya.finder.mixin.DisplayAccessor;
import studio.hvoya.finder.mixin.EntityAccessor;
import studio.hvoya.finder.mixin.TextDisplayAccessor;

/**
 * Подсветка найденного. Рисует сама игра: в клиентский мир добавляются сущности-дисплеи со свечением,
 * оно видно сквозь стены. Сервер о них не знает.
 */
public class Highlight {
    /** Не больше стольких сундуков сразу, ближние первыми. */
    private static final int MAX_MARKS = 64;
    private static final int GLOWING = 6;

    private record Mark(Chest chest, Pos first, Pos second, int count, Display.BlockDisplay box,
                        Display.TextDisplay label) {
    }

    private final List<Mark> marks = new ArrayList<>();
    private ClientLevel level;
    /** Что ищем; null — подсветка выключена. */
    private Stored wanted;
    private String shown;
    private int age;
    private int limit;
    /** Отрицательные номера не пересекаются с номерами сервера. */
    private int nextId = -1_700_000;

    public boolean active() {
        return wanted != null;
    }

    /** Возвращает false, если в этом измерении подсвечивать нечего. */
    public boolean start(Search.Result result) {
        clear();
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return false;
        level = client.level;
        for (Search.Place place : result.places()) {
            if (!place.here() || marks.size() >= MAX_MARKS) continue;
            marks.add(mark(place.chest(), place.count()));
        }
        if (marks.isEmpty()) return false;
        wanted = result.item();
        shown = result.name();
        age = 0;
        limit = FinderMod.instance().settings().highlightSeconds * 20;
        relabel(client);
        return true;
    }

    private Mark mark(Chest chest, int count) {
        Pos first = chest.pos();
        Pos second = chest.second() == null ? first : chest.second();
        int color = FinderMod.instance().settings().color;

        //? if >=26.2
        Display.BlockDisplay box = new Display.BlockDisplay(net.minecraft.world.entity.EntityTypes.BLOCK_DISPLAY, level);
        //? else
        Display.BlockDisplay box = new Display.BlockDisplay(net.minecraft.world.entity.EntityType.BLOCK_DISPLAY, level);
        //? end
        ((BlockDisplayAccessor) box).hvoya$setBlockState(Blocks.STONE.defaultBlockState());
        // Короб чуть меньше сундука: сам он спрятан внутри, а контур свечения виден всегда.
        float width = 0.84f, height = 0.84f;
        ((DisplayAccessor) box).hvoya$setTransformation(new com.mojang.math.Transformation(
                new Vector3f(0.08f, 0.02f, 0.08f), null,
                new Vector3f(second.x() - first.x() + width, height, second.z() - first.z() + width), null));
        ((DisplayAccessor) box).hvoya$setGlowColor(0xFF000000 | color);
        ((EntityAccessor) box).hvoya$setSharedFlag(GLOWING, true);
        add(box, first.x(), first.y(), first.z());

        //? if >=26.2
        Display.TextDisplay label = new Display.TextDisplay(net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY, level);
        //? else
        Display.TextDisplay label = new Display.TextDisplay(net.minecraft.world.entity.EntityType.TEXT_DISPLAY, level);
        //? end
        ((TextDisplayAccessor) label).hvoya$setFlags(Display.TextDisplay.FLAG_SEE_THROUGH);
        ((DisplayAccessor) label).hvoya$setBillboard(Display.BillboardConstraints.CENTER);
        add(label, (first.x() + second.x()) / 2.0 + 0.5, first.y() + 1.25, (first.z() + second.z()) / 2.0 + 0.5);
        return new Mark(chest, chest.pos(), chest.second(), count, box, label);
    }

    private void add(Display entity, double x, double y, double z) {
        ((DisplayAccessor) entity).hvoya$setViewRange(32);
        entity.setId(nextId--);
        entity.setPos(x, y, z);
        //? if <1.20.2
        level.putNonPlayerEntity(entity.getId(), entity);
        //? else
        level.addEntity(entity);
        //? end
    }

    /** Подписи: название, сколько и как далеко. Дальние увеличиваются, чтобы читались. */
    private void relabel(Minecraft client) {
        for (Mark mark : marks) {
            double distance = mark.chest.distance(client.player.getX(), client.player.getEyeY(), client.player.getZ());
            ((TextDisplayAccessor) mark.label).hvoya$setText(
                    Component.translatable("label.hvoya_finder.mark", shown, mark.count, Math.round(distance)));
            float scale = (float) Math.max(1, distance / 8);
            ((DisplayAccessor) mark.label).hvoya$setTransformation(new com.mojang.math.Transformation(
                    null, null, new Vector3f(scale, scale, scale), null));
        }
    }

    /**
     * Строка на экране: что ищем, куда и сколько идти до ближайшего. Видна всегда: дальний или замурованный
     * сундук игра может не нарисовать.
     */
    public Component status(Draw draw) {
        Minecraft client = Minecraft.getInstance();
        if (!active() || marks.isEmpty() || client.player == null) return null;
        double px = client.player.getX(), py = client.player.getEyeY(), pz = client.player.getZ();
        Chest best = null;
        double nearest = Double.MAX_VALUE;
        for (Mark mark : marks) {
            double distance = mark.chest.distance(px, py, pz);
            if (distance < nearest) {
                nearest = distance;
                best = mark.chest;
            }
        }
        Pos at = best.pos();
        long rise = Math.round(at.y() + 0.5 - py);
        String arrow = Compass.arrow(client.player.getYRot(), at.x() + 0.5 - px, at.z() + 0.5 - pz);
        Component height = Math.abs(rise) < 3 ? Component.empty()
                : Component.translatable(rise > 0 ? "hud.hvoya_finder.above" : "hud.hvoya_finder.below", Math.abs(rise));
        long meters = Math.round(nearest);
        String key = FinderMod.instance().clearKeyName();
        String format = key == null ? "hud.hvoya_finder.status_nokey" : "hud.hvoya_finder.status";
        // Всё, кроме названия, не сокращается: сначала меряем это, остаток ширины — названию.
        int rest = draw.textWidth(Component.translatable(format, "", arrow, meters, height, key));
        String name = StatusLine.fit(shown, StatusLine.maxWidth(draw.width()) - rest,
                text -> draw.textWidth(Component.literal(text)));
        return Component.translatable(format, name, arrow, meters, height, key);
    }

    void tick(Minecraft client) {
        if (!active()) return;
        if (client.level != level || client.player == null) {
            clear();
            return;
        }
        age++;
        // Все сундуки открыты и окно закрыто — подсвечивать больше нечего.
        if (limit > 0 && age >= limit || marks.isEmpty() && !Watcher.busy()) clear();
        else if (age % 5 == 0) relabel(client);
    }

    /** Сундук открыли — его метка больше не нужна. */
    void opened(Watcher.Target target) {
        for (Iterator<Mark> it = marks.iterator(); it.hasNext(); ) {
            Mark mark = it.next();
            if (target.covers(mark.chest.pos())) {
                remove(mark);
                it.remove();
            }
        }
    }

    /** Убирает метки записей, которых больше не показываем: пропавших и забытых. */
    void keep(java.util.Collection<Chest> known) {
        for (Iterator<Mark> it = marks.iterator(); it.hasNext(); ) {
            Mark mark = it.next();
            boolean moved = !mark.first.equals(mark.chest.pos())
                    || !java.util.Objects.equals(mark.second, mark.chest.second());
            if (mark.chest.missing || moved || !known.contains(mark.chest)) {
                remove(mark);
                it.remove();
            }
        }
    }

    /** Подходит ли стопка под то, что искали: такие слоты обводятся в открытом сундуке. */
    public boolean wants(ItemStack stack) {
        if (!active() || stack.isEmpty()) return false;
        return wanted.matches(Items.stored(stack), stack.getHoverName().getString());
    }

    private void remove(Mark mark) {
        for (Entity entity : new Entity[] {mark.box, mark.label}) {
            level.removeEntity(entity.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    public void clear() {
        if (level != null) marks.forEach(this::remove);
        marks.clear();
        level = null;
        wanted = null;
    }
}
