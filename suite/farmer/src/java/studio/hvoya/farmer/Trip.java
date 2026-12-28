package studio.hvoya.farmer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Дальний переход: к точке возврата и обратно на поле. В отличие от обхода зоны умеет
 * подниматься и спускаться на блок и проходить двери и калитки.
 */
final class Trip {
    private static final int RANGE = 64;
    /** Ровный квадрат на всю дальность — 129×129 клеток; запас на этажи и склоны. */
    private static final int CELLS = 40000;
    /** Клеток за тик: прямая дорога находится сразу, безнадёжный поиск растягивается на несколько секунд. */
    private static final int PER_TICK = 256;
    private static final int STUCK_TICKS = 30;
    private static final int REPLANS = 3;
    private static final int TIMEOUT = 2400;
    private static final int DOOR_WAIT = 30;
    /** Дальше этого от следующей клетки — значит, нас снесло с дороги. */
    private static final double LOST = 16;

    private final Legs legs;
    /** null — никуда не идём. */
    private Predicate<Route.Cell> goal;
    private ToIntFunction<Route.Cell> estimate;
    private boolean suspended;
    private Route.Search search;
    private List<Route.Cell> path;
    /** Клетка, из которой начинается path. */
    private Route.Cell origin;
    private LevelGrid grid;
    private int next;
    private int stuck;
    private int replans;
    private int age;
    private Vec3 lastPosition = Vec3.ZERO;
    private final Set<BlockPos> blocked = new HashSet<>();
    private final Map<BlockPos, Integer> clicks = new HashMap<>();
    private int doorWait;
    private final Doors<BlockPos> doors = new Doors<>();

    Trip(Legs legs) {
        this.legs = legs;
    }

    boolean active() {
        return goal != null;
    }

    void start(Predicate<Route.Cell> newGoal, ToIntFunction<Route.Cell> newEstimate) {
        goal = newGoal;
        estimate = newEstimate;
        suspended = false;
        search = null;
        path = null;
        replans = 0;
        age = 0;
        doorWait = 0;
        blocked.clear();
        clicks.clear();
    }

    /** Отпускает клавиши; после паузы дорога ищется заново с того места, где стоим. */
    void pause() {
        if (goal == null) return;
        legs.release();
        search = null;
        path = null;
        doorWait = 0;
    }

    /** Долгая остановка (урон): открытые двери тем временем можно закрыть. */
    void suspend() {
        if (goal == null) return;
        pause();
        suspended = true;
        clicks.clear();
    }

    /** Бросает переход. Открытые двери помним: их ещё надо закрыть. */
    void cancel() {
        if (goal != null) legs.release();
        goal = null;
        search = null;
        path = null;
    }

    /** Мир сменился: чужие двери больше не наши. */
    void forgetDoors() {
        doors.clear();
    }

    private Homing.Step finish(Minecraft client, Homing.Step result) {
        legs.release();
        goal = null;
        search = null;
        path = null;
        return result;
    }

    Homing.Step tick(Minecraft client) {
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        suspended = false;
        if (++age > TIMEOUT) return finish(client, Homing.Step.FAILED);
        Route.Cell feet = cell(player);
        if (path == null) {
            legs.release();
            if (search == null) {
                grid = new LevelGrid(level, blocked);
                origin = feet;
                search = new Route.Search(grid, feet, goal, estimate, RANGE, CELLS);
            }
            if (!search.step(PER_TICK)) return Homing.Step.WALKING;
            path = search.path();
            search = null;
            if (path == null) return finish(client, Homing.Step.FAILED);
            next = 0;
            stuck = 0;
        }
        if (path.isEmpty()) return finish(client, Homing.Step.ARRIVED);
        // В прыжке и в падении высота между клетками: ждём земли, но продолжаем шагать.
        boolean grounded = player.onGround();

        next = Route.aim(grid, path, next, player.getX(), feet.y(), player.getZ());
        Route.Cell target = path.get(next);
        boolean last = next == path.size() - 1;
        // У двери и в конце пути встаём точнее: в проёме мало места.
        boolean precise = last || grid.door(target) != Route.Axis.NONE
                || !last && grid.door(path.get(next + 1)) != Route.Axis.NONE;
        if (grounded && feet.y() == target.y() && distance(player, target) < (precise ? 0.2 : 0.35)) {
            if (last) return finish(client, Homing.Step.ARRIVED);
            target = path.get(++next);
        }
        // Путь мог измениться, а игрока могли столкнуть: проверяем каждый тик с настоящего места.
        if (grounded || player.isInWater()) {
            int course = Route.course(grid, path, origin, next, player.getX(), feet, player.getZ());
            if (course == -1) return replan(client);
            if (course == Route.RECENTER) {
                target = feet;
            } else {
                next = course;
                target = path.get(next);
            }
        }
        double distance = distance(player, target);
        // Снесло в сторону или блоки изменились: дорога устарела.
        if (grounded && (distance > LOST || Math.abs(target.y() - feet.y()) > 1 || !grid.stand(target))) {
            return replan(client);
        }

        boolean facing = Walker.turn(player, target.x() + 0.5, target.z() + 0.5);
        if (grid.door(target) != Route.Axis.NONE && distance < 1.6) {
            BlockPos door = LevelGrid.pos(target);
            if (isClosed(level, door)) return openDoor(client, door);
            doorWait = 0;
        }

        // Падая прямо над клеткой, дальше не разгоняемся.
        boolean jump = facing && grounded && distance < 1.3 && grid.height(target) - player.getY() > 0.6
                && !grid.ramp(feet, target);
        legs.press(facing && (grounded || distance >= 0.3 || target.y() >= feet.y()), jump);
        Vec3 position = player.position();
        stuck = facing && position.distanceToSqr(lastPosition) < 0.0004 ? stuck + 1 : 0;
        lastPosition = position;
        return stuck > STUCK_TICKS ? replan(client) : Homing.Step.WALKING;
    }

    private static double distance(LocalPlayer player, Route.Cell cell) {
        return Math.hypot(cell.x() + 0.5 - player.getX(), cell.z() + 0.5 - player.getZ());
    }

    private Homing.Step replan(Minecraft client) {
        if (++replans > REPLANS) return finish(client, Homing.Step.FAILED);
        pause();
        return Homing.Step.WALKING;
    }

    /** Щёлкаем и ждём; не открылась и со второго раза — считаем стеной и ищем обход. */
    private Homing.Step openDoor(Minecraft client, BlockPos door) {
        legs.release();
        if (doorWait > 0) {
            doorWait--;
            return Homing.Step.WALKING;
        }
        if (clicks.merge(door, 1, Integer::sum) > 2) {
            blocked.add(door);
            doors.forget(door);
            pause();
            return Homing.Step.WALKING;
        }
        use(client, door);
        doors.opened(door);
        doorWait = DOOR_WAIT;
        return Homing.Step.WALKING;
    }

    /** Закрывает за собой то, что было закрыто до нас. Зовётся каждый тик, и без перехода тоже. */
    void tendDoors(Minecraft client, boolean close) {
        if (doors.isEmpty()) return;
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        doors.tick(new Doors.World<BlockPos>() {
            @Override
            public boolean isOpen(BlockPos door) {
                BlockState state = level.getBlockState(door);
                return LevelGrid.opensByHand(state) && state.getValue(BlockStateProperties.OPEN);
            }

            @Override
            public boolean inDoorway(BlockPos door) {
                return Math.hypot(door.getX() + 0.5 - player.getX(), door.getZ() + 0.5 - player.getZ()) < 0.6;
            }

            @Override
            public boolean occupied(BlockPos door) {
                return !level.getEntitiesOfClass(LivingEntity.class, new AABB(door)).isEmpty()
                        || player.getBoundingBox().intersects(new AABB(door));
            }

            @Override
            public boolean inReach(BlockPos door) {
                return player.getEyePosition().distanceTo(Vec3.atCenterOf(door)) < 4.5;
            }

            @Override
            public boolean canClick() {
                // Приседая, щелчком по двери поставили бы то, что в руке.
                return client.screen == null && player.isAlive() && !player.isSpectator() && !player.isShiftKeyDown()
                        && !player.isUsingItem() && !client.options.keyShift.isDown()
                        && !client.options.keyUse.isDown() && !client.options.keyAttack.isDown();
            }

            @Override
            public void close(BlockPos door) {
                use(client, door);
            }
        }, goal != null && !suspended, close);
    }

    private static boolean isClosed(ClientLevel level, BlockPos door) {
        BlockState state = level.getBlockState(door);
        return LevelGrid.opensByHand(state) && !state.getValue(BlockStateProperties.OPEN);
    }

    /**
     * Обычный щелчок по двери основной рукой. Дверь, открываемая рукой, забирает щелчок себе, поэтому
     * предмет в руке не применяется; приседание отменило бы это, но при нажатом приседании мы не ходим.
     */
    private static void use(Minecraft client, BlockPos door) {
        LocalPlayer player = client.player;
        double dx = player.getX() - door.getX() - 0.5;
        double dz = player.getZ() - door.getZ() - 0.5;
        Direction face = Math.abs(dx) > Math.abs(dz)
                ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(door), face, door, false);
        if (client.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
            player.swing(InteractionHand.MAIN_HAND);
        }
    }

    /** На грядке игрок чуть ниже целого блока, поэтому округляем высоту вверх. */
    static Route.Cell cell(LocalPlayer player) {
        BlockPos feet = BlockPos.containing(player.getX(), player.getY() + 0.2, player.getZ());
        return new Route.Cell(feet.getX(), feet.getY(), feet.getZ());
    }
}
