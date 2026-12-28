package studio.hvoya.farmer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import studio.hvoya.core.HvoyaMod;

/**
 * Ходьба по зонам. Выбирает место, откуда достаётся больше всего работы, и идёт туда до конца:
 * напрямую, где можно, плавно поворачивая. За пределы зон не выходит, в ямы и воду не лезет.
 */
final class Walker {
    /** Всё, что ближе этого по горизонтали, с места точно достаётся. */
    private static final double WORK_RADIUS = 3.5;
    /** Урожай отлетает за край поля: настолько за зону ещё ходим за ним. */
    private static final int MARGIN = 2;
    /** С такого расстояния до середины клетки предмет подбирается сам, даже из воды по соседству. */
    private static final double PICKUP = 1.05;
    private static final int STUCK_TICKS = 30;
    private static final int CHECK_EVERY = 10;
    /** Градусов за тик: полный разворот занимает около половины секунды. */
    private static final float TURN_SPEED = 18;
    private static final Set<Item> CROPS = Set.of(
            Items.WHEAT, Items.WHEAT_SEEDS, Items.CARROT, Items.POTATO, Items.POISONOUS_POTATO, Items.BEETROOT,
            Items.BEETROOT_SEEDS, Items.NETHER_WART, Items.SUGAR_CANE, Items.MELON_SLICE, Items.PUMPKIN);

    private final Legs legs;
    private BlockPos goal;
    private Vec3 lastPosition = Vec3.ZERO;
    private int stuck;
    private int age;

    Walker(Legs legs) {
        this.legs = legs;
    }

    /** Уже идём к цели: тогда по пути не останавливаемся. */
    boolean moving() {
        return goal != null;
    }

    /** Поворачивает к точке. Возвращает true, когда уже можно шагать и не описывать дугу. */
    static boolean turn(LocalPlayer player, double x, double z) {
        float wanted = (float) Math.toDegrees(Math.atan2(-(x - player.getX()), z - player.getZ()));
        float turn = Mth.wrapDegrees(wanted - player.getYRot());
        player.setYRot(player.getYRot() + Mth.clamp(turn, -TURN_SPEED, TURN_SPEED));
        return Math.abs(turn) < 45;
    }

    void stop() {
        legs.release();
        goal = null;
        stuck = 0;
    }

    /** hasWork говорит, есть ли что собрать или посадить в клетке растения. */
    Homing.Zone tick(Minecraft client, List<Zone> zones, Predicate<BlockPos> hasWork) {
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        Zone zone = zoneUnder(player, zones, HvoyaMod.worldId(client));
        if (zone == null) {
            stop();
            return Homing.Zone.NOTHING;
        }
        BlockPos feet = feet(player);
        BlockPos start = feet.atY(new LevelGrid(level, Set.of()).walkLevel(feet.getX(), feet.getY(), feet.getZ()));
        Map<BlockPos, BlockPos> paths = paths(level, zone, start);
        if (goal == null || ++age % CHECK_EVERY == 0 || !paths.containsKey(goal)) {
            List<BlockPos> work = work(zone, hasWork);
            List<ItemEntity> drops = drops(level, player, zone);
            // Цель меняем, только если по прежней больше нечего делать: иначе будем метаться.
            if (goal == null || !paths.containsKey(goal) || value(goal, work, drops) == 0) {
                goal = choose(player, paths, start, work, drops);
                age = 0;
            }
        }
        if (goal == null) {
            stop();
            return Homing.Zone.NOTHING;
        }

        Vec3 position = player.position();
        if (position.distanceTo(new Vec3(goal.getX() + 0.5, position.y, goal.getZ() + 0.5)) < 0.3) {
            // Дошли; следующую цель выберем в следующий тик, пока считаемся занятыми.
            stop();
            return Homing.Zone.MOVING;
        }
        BlockPos aim = aim(level, position, paths, start);
        // Пока развернулись не туда, не шагаем, чтобы не описывать дуги по чужим клеткам.
        boolean facing = turn(player, aim.getX() + 0.5, aim.getZ() + 0.5);
        legs.press(facing, false);

        stuck = facing && position.distanceToSqr(lastPosition) < 0.0004 ? stuck + 1 : 0;
        lastPosition = position;
        // Упёрлись во что-то, чего не увидел поиск пути: выбираем цель заново.
        if (stuck > STUCK_TICKS) stop();
        return Homing.Zone.MOVING;
    }

    private static Zone zoneUnder(LocalPlayer player, List<Zone> zones, String world) {
        BlockPos feet = feet(player);
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone zone = zones.get(i);
            if (zone.world().equals(world)
                    && feet.getX() >= zone.x1() - MARGIN && feet.getX() <= zone.x2() + MARGIN
                    && feet.getZ() >= zone.z1() - MARGIN && feet.getZ() <= zone.z2() + MARGIN
                    && feet.getY() > zone.y1() - 1 && feet.getY() <= zone.y2() + 2) {
                return zone;
            }
        }
        return null;
    }

    /** На грядке игрок чуть ниже целого блока, поэтому округляем высоту вверх. */
    private static BlockPos feet(LocalPlayer player) {
        return BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ());
    }

    /** Поиск в ширину: для каждой доступной клетки — откуда в неё пришли. Порядок — от ближних к дальним. */
    private static Map<BlockPos, BlockPos> paths(ClientLevel level, Zone zone, BlockPos start) {
        Map<BlockPos, BlockPos> cameFrom = new LinkedHashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        cameFrom.put(start, start);
        queue.add(start);
        while (!queue.isEmpty()) {
            BlockPos here = queue.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos there = here.relative(side);
                if (cameFrom.containsKey(there)
                        || there.getX() < zone.x1() - MARGIN || there.getX() > zone.x2() + MARGIN
                        || there.getZ() < zone.z1() - MARGIN || there.getZ() > zone.z2() + MARGIN
                        || !walkable(level, there)) {
                    continue;
                }
                cameFrom.put(there, here);
                queue.add(there);
            }
        }
        return cameFrom;
    }

    static List<BlockPos> work(Zone zone, Predicate<BlockPos> hasWork) {
        List<BlockPos> work = new ArrayList<>();
        for (int x = zone.x1(); x <= zone.x2(); x++) {
            for (int z = zone.z1(); z <= zone.z2(); z++) {
                for (int y = zone.y1() + 1; y <= zone.y2() + 1; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (hasWork.test(pos)) work.add(pos);
                }
            }
        }
        return work;
    }

    static List<ItemEntity> drops(ClientLevel level, LocalPlayer player, Zone zone) {
        return level.getEntitiesOfClass(ItemEntity.class,
                new AABB(zone.x1() - MARGIN, zone.y1(), zone.z1() - MARGIN,
                        zone.x2() + 1 + MARGIN, zone.y2() + 2.5, zone.z2() + 1 + MARGIN),
                drop -> (drop.onGround() || drop.isInWater())
                        && CROPS.contains(drop.getItem().getItem()) && fits(player, drop.getItem()));
    }

    /** Сколько дел решится, если встать в эту клетку. */
    private static int value(BlockPos stand, List<BlockPos> work, List<ItemEntity> drops) {
        int value = 0;
        for (BlockPos pos : work) {
            double dx = pos.getX() - stand.getX();
            double dz = pos.getZ() - stand.getZ();
            if (dx * dx + dz * dz <= WORK_RADIUS * WORK_RADIUS) value++;
        }
        for (ItemEntity drop : drops) {
            double dx = drop.getX() - stand.getX() - 0.5;
            double dz = drop.getZ() - stand.getZ() - 0.5;
            if (dx * dx + dz * dz <= PICKUP * PICKUP) value++;
        }
        return value;
    }

    /** Годится ли клетка, чтобы вернуться из неё к работе: внутри зоны у дела или прямо на урожае. */
    static boolean worksFrom(Zone zone, BlockPos stand, List<BlockPos> work, List<ItemEntity> drops) {
        if (stand.getY() <= zone.y1() || stand.getY() > zone.y2() + 1) return false;
        boolean inside = stand.getX() >= zone.x1() && stand.getX() <= zone.x2()
                && stand.getZ() >= zone.z1() && stand.getZ() <= zone.z2();
        return inside && value(stand, work, drops) > 0 || value(stand, List.of(), drops) > 0;
    }

    /** Много работы, недалеко и по возможности прямо по курсу. */
    private static BlockPos choose(LocalPlayer player, Map<BlockPos, BlockPos> paths, BlockPos start,
                                   List<BlockPos> work, List<ItemEntity> drops) {
        if (work.isEmpty() && drops.isEmpty()) return null;
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        BlockPos best = null;
        double bestScore = 0;
        for (BlockPos cell : paths.keySet()) {
            if (cell.equals(start)) continue;
            int value = value(cell, work, drops);
            if (value == 0) continue;
            Vec3 way = new Vec3(cell.getX() - start.getX(), 0, cell.getZ() - start.getZ()).normalize();
            int steps = 0;
            for (BlockPos at = cell; !at.equals(start); at = paths.get(at)) steps++;
            double score = value / (steps + 4.0) * (1 + 0.3 * way.dot(look));
            if (score > bestScore) {
                best = cell;
                bestScore = score;
            }
        }
        return best;
    }

    /** Самая дальняя клетка пути, до которой можно дойти по прямой: без лесенки из поворотов. */
    private BlockPos aim(ClientLevel level, Vec3 from, Map<BlockPos, BlockPos> paths, BlockPos start) {
        List<BlockPos> path = new ArrayList<>();
        for (BlockPos at = goal; !at.equals(start); at = paths.get(at)) path.add(at);
        Collections.reverse(path);
        BlockPos aim = path.isEmpty() ? goal : path.get(0);
        for (BlockPos cell : path) {
            if (!straight(level, from, cell)) break;
            aim = cell;
        }
        return aim;
    }

    /** Проверяем всю ширину игрока, а не только линию посередине. */
    private static boolean straight(ClientLevel level, Vec3 from, BlockPos to) {
        double dx = to.getX() + 0.5 - from.x;
        double dz = to.getZ() + 0.5 - from.z;
        int samples = (int) Math.ceil(Math.sqrt(dx * dx + dz * dz) * 4);
        for (int i = 1; i <= samples; i++) {
            double x = from.x + dx * i / samples;
            double z = from.z + dz * i / samples;
            for (double side = -0.35; side <= 0.4; side += 0.7) {
                for (double depth = -0.35; depth <= 0.4; depth += 0.7) {
                    if (!walkable(level, BlockPos.containing(x + side, to.getY(), z + depth))) return false;
                }
            }
        }
        return true;
    }

    /** Тот же разбор пола и опасностей, что и у дальних переходов, но без подъёмов. */
    private static boolean walkable(ClientLevel level, BlockPos feet) {
        return new LevelGrid(level, Set.of()).flat(feet.getX(), feet.getY(), feet.getZ());
    }

    private static boolean fits(LocalPlayer player, ItemStack item) {
        var inventory = player.getInventory();
        return inventory.getFreeSlot() >= 0 || inventory.getSlotWithRemainingSpace(item) >= 0;
    }
}
