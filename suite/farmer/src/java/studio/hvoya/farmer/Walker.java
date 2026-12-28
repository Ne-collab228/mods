package studio.hvoya.farmer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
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
    private static final int STUCK_TICKS = 30;
    private static final int CHECK_EVERY = 10;
    /** Градусов за тик: полный разворот занимает около половины секунды. */
    private static final float TURN_SPEED = 18;
    static final Set<Item> CROPS = Set.of(
            Items.WHEAT, Items.WHEAT_SEEDS, Items.CARROT, Items.POTATO, Items.POISONOUS_POTATO, Items.BEETROOT,
            Items.BEETROOT_SEEDS, Items.NETHER_WART, Items.SUGAR_CANE, Items.MELON_SLICE, Items.PUMPKIN);

    private final Legs legs;
    private final FloorCache floors = new FloorCache();
    /** Сколько раз приходили за тем же самым впустую. Ключ — клетка растения или номер предмета. */
    private final Attempts<Object> misses = new Attempts<>();
    /** Кучи, до которых так и не дотянулись: номер предмета и до какого тика не трогаем. */
    private final Map<Integer, Long> leftDrops = new HashMap<>();
    /** Зоны, которые сейчас обходим вместе. */
    private List<Targets.Rect> area = List.of();
    private BlockPos goal;
    /** Клетка, куда пришли: при следующем выборе смотрим, что из обещанного так и осталось. */
    private BlockPos reached;
    private Vec3 lastPosition = Vec3.ZERO;
    private int stuck;
    private int age;
    private long now;

    Walker(Legs legs) {
        this.legs = legs;
    }

    List<Targets.Rect> area() {
        return area;
    }

    /** Смерть или другой мир. */
    void clear() {
        stop();
        floors.clear();
        misses.clear();
        leftDrops.clear();
        area = List.of();
        reached = null;
    }

    void blockChanged(BlockPos pos) {
        floors.changed(pos.getX(), pos.getY(), pos.getZ());
    }

    static Targets.Rect rect(Zone zone) {
        return new Targets.Rect(zone.x1(), zone.y1(), zone.z1(), zone.x2(), zone.y2(), zone.z2());
    }

    static Route.Cell cell(BlockPos pos) {
        return new Route.Cell(pos.getX(), pos.getY(), pos.getZ());
    }

    static List<Route.Cell> cells(List<BlockPos> positions) {
        return positions.stream().map(Walker::cell).toList();
    }

    static List<Targets.Spot> spots(List<ItemEntity> drops) {
        return drops.stream().map(d -> new Targets.Spot(d.getX(), d.getY(), d.getZ())).toList();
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

    /**
     * hasWork говорит, есть ли что собрать или посадить в клетке растения; giveUp — оставить клетку,
     * до которой с места не дотянуться.
     */
    Homing.Zone tick(Minecraft client, List<Zone> zones, Predicate<BlockPos> hasWork, Consumer<BlockPos> giveUp,
                     long ticks) {
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        now = ticks;
        area = areaUnder(player, zones, HvoyaMod.worldId(client));
        if (area.isEmpty()) {
            stop();
            return Homing.Zone.NOTHING;
        }
        double reach = Compat.reach(client.gameMode, player);
        BlockPos feet = feet(player);
        BlockPos start = feet.atY(new LevelGrid(level, Set.of()).walkLevel(feet.getX(), feet.getY(), feet.getZ()));
        Map<BlockPos, BlockPos> paths = paths(level, start, feet);
        if (goal == null || ++age % CHECK_EVERY == 0 || !paths.containsKey(goal)) {
            List<BlockPos> work = work(area, hasWork);
            List<ItemEntity> drops = drops(level, player, area);
            if (reached != null) {
                missed(level, reach, work, drops, giveUp);
                reached = null;
            }
            List<Route.Cell> plants = cells(work);
            List<Targets.Spot> spots = spots(drops);
            // Цель меняем, только если по прежней больше нечего делать: иначе будем метаться.
            if (goal == null || !paths.containsKey(goal) || Targets.value(cell(goal), plants, spots, reach) == 0) {
                goal = choose(player, paths, start, plants, spots, reach);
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
            reached = goal;
            stop();
            return Homing.Zone.MOVING;
        }
        BlockPos aim = aim(level, position, paths, start);
        // Путь строился по памяти: шагаем только по тому, что годится прямо сейчас.
        if (!walkable(level, aim)) {
            floors.changed(aim.getX(), aim.getY(), aim.getZ());
            stop();
            return Homing.Zone.MOVING;
        }
        // Пока развернулись не туда, не шагаем, чтобы не описывать дуги по чужим клеткам.
        boolean facing = turn(player, aim.getX() + 0.5, aim.getZ() + 0.5);
        legs.press(facing, false);

        stuck = facing && position.distanceToSqr(lastPosition) < 0.0004 ? stuck + 1 : 0;
        lastPosition = position;
        // Упёрлись во что-то, чего не увидел поиск пути: выбираем цель заново.
        if (stuck > STUCK_TICKS) {
            reached = goal;
            stop();
        }
        return Homing.Zone.MOVING;
    }

    /** За чем шли, но оно так и лежит: после нескольких раз оставляем на время. */
    private void missed(ClientLevel level, double reach, List<BlockPos> work, List<ItemEntity> drops,
                        Consumer<BlockPos> giveUp) {
        Route.Cell stand = cell(reached);
        work.removeIf(pos -> {
            boolean hopeless = Targets.canWork(stand, cell(pos), reach)
                    && misses.hopeless(pos, level.getBlockState(pos), now);
            if (hopeless) giveUp.accept(pos);
            return hopeless;
        });
        drops.removeIf(drop -> {
            boolean hopeless = Targets.canPick(stand, new Targets.Spot(drop.getX(), drop.getY(), drop.getZ()))
                    && misses.hopeless(drop.getId(), "drop", now);
            if (hopeless) leftDrops.put(drop.getId(), now + Attempts.LEAVE);
            return hopeless;
        });
    }

    private static List<Targets.Rect> areaUnder(LocalPlayer player, List<Zone> zones, String world) {
        BlockPos feet = feet(player);
        List<Targets.Rect> all = zones.stream().filter(z -> z.world().equals(world)).map(Walker::rect).toList();
        for (int i = all.size() - 1; i >= 0; i--) {
            Targets.Rect zone = all.get(i);
            if (zone.covers(feet.getX(), feet.getZ(), Targets.MARGIN) && zone.level(feet.getY())) {
                return Targets.area(zone, all);
            }
        }
        return List.of();
    }

    /** На грядке игрок чуть ниже целого блока, поэтому округляем высоту вверх. */
    private static BlockPos feet(LocalPlayer player) {
        return BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ());
    }

    /** Поиск в ширину: для каждой доступной клетки — откуда в неё пришли. Порядок — от ближних к дальним. */
    private Map<BlockPos, BlockPos> paths(ClientLevel level, BlockPos start, BlockPos player) {
        Map<BlockPos, BlockPos> cameFrom = new LinkedHashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        LevelGrid grid = new LevelGrid(level, Set.of());
        cameFrom.put(start, start);
        queue.add(start);
        while (!queue.isEmpty()) {
            BlockPos here = queue.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos there = here.relative(side);
                if (cameFrom.containsKey(there)
                        || area.stream().noneMatch(z -> z.covers(there.getX(), there.getZ(), Targets.MARGIN))
                        || !floors.flat(grid::flat, there.getX(), there.getY(), there.getZ(), now,
                                player.getX(), player.getZ())) {
                    continue;
                }
                cameFrom.put(there, here);
                queue.add(there);
            }
        }
        return cameFrom;
    }

    static List<BlockPos> work(List<Targets.Rect> zones, Predicate<BlockPos> hasWork) {
        Set<BlockPos> work = new LinkedHashSet<>();
        for (Targets.Rect zone : zones) {
            for (int x = zone.x1(); x <= zone.x2(); x++) {
                for (int z = zone.z1(); z <= zone.z2(); z++) {
                    for (int y = zone.y1() + 1; y <= zone.y2() + 1; y++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        if (hasWork.test(pos)) work.add(pos);
                    }
                }
            }
        }
        return new ArrayList<>(work);
    }

    List<ItemEntity> drops(ClientLevel level, LocalPlayer player, List<Targets.Rect> zones) {
        Set<ItemEntity> drops = new LinkedHashSet<>();
        int margin = Targets.MARGIN;
        for (Targets.Rect zone : zones) {
            drops.addAll(level.getEntitiesOfClass(ItemEntity.class,
                    new AABB(zone.x1() - margin, zone.y1(), zone.z1() - margin,
                            zone.x2() + 1 + margin, zone.y2() + 2.5, zone.z2() + 1 + margin),
                    drop -> (drop.onGround() || drop.isInWater())
                            && CROPS.contains(drop.getItem().getItem()) && fits(player, drop.getItem())
                            && leftDrops.getOrDefault(drop.getId(), 0L) <= now));
        }
        return new ArrayList<>(drops);
    }

    /** Много работы, недалеко и по возможности прямо по курсу. */
    private static BlockPos choose(LocalPlayer player, Map<BlockPos, BlockPos> paths, BlockPos start,
                                   List<Route.Cell> work, List<Targets.Spot> drops, double reach) {
        if (work.isEmpty() && drops.isEmpty()) return null;
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        BlockPos best = null;
        double bestScore = 0;
        for (BlockPos cell : paths.keySet()) {
            if (cell.equals(start)) continue;
            int value = Targets.value(cell(cell), work, drops, reach);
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
