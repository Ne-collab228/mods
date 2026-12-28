package studio.hvoya.farmer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import studio.hvoya.core.HvoyaMod;

/** Вся работа фермера: раз в пару тиков выбирает ближайшее дело в пределах досягаемости. */
public class Farmer {
    private static final int ACTION_DELAY = 2;
    private static final int RETRY_DELAY = 10;
    /** После сбора сажаем почти сразу. */
    private static final int REPLANT_DELAY = 3;
    /** Сколько тиков без дела рядом, прежде чем идти дальше: дольше, чем REPLANT_DELAY, чтобы успеть посадить. */
    private static final int WALK_AFTER = 5;
    private static final List<Item> FARMLAND_SEEDS =
            List.of(Items.WHEAT_SEEDS, Items.CARROT, Items.POTATO, Items.BEETROOT_SEEDS);

    private enum Kind { HARVEST, PLANT, FERTILIZE }

    private record Task(Kind kind, BlockPos pos, Item item) {}

    private final Map<BlockPos, Item> remembered = new HashMap<>();
    private final Map<BlockPos, Long> retryAt = new HashMap<>();
    private ClientLevel level;
    private BlockPos breaking;
    private long ticks;
    private long nextAction;
    private boolean enabled;
    private final FarmerConfig config;
    private String worldId;
    private final Legs legs = new Legs(
            key(() -> Minecraft.getInstance().options.keyUp), key(() -> Minecraft.getInstance().options.keyJump),
            key(() -> Minecraft.getInstance().options.keyDown), key(() -> Minecraft.getInstance().options.keyLeft),
            key(() -> Minecraft.getInstance().options.keyRight), key(() -> Minecraft.getInstance().options.keyShift));
    private final Walker walker = new Walker(legs);
    private final Trip trip = new Trip(legs);
    private final Homing homing = new Homing();
    private final Homing.Body body = new Body();
    private final Attempts<List<Object>> attempts = new Attempts<>();
    /** Сколько тиков ломаем одно и то же, прежде чем признать, что не даётся. */
    private static final int BREAK_TIMEOUT = 200;
    private long breakingSince;
    private long idleSince = -1;
    private int noWayCount;
    private LocalPlayer lastPlayer;
    /** Что стояло на месте, когда сломали: пока сервер не сказал другое, сбор не принят. */
    private final Map<BlockPos, BlockState> broken = new HashMap<>();
    private int lastCrops;

    public Farmer(FarmerConfig config) {
        this.config = config;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(Minecraft client, boolean value) {
        enabled = value;
        if (!value) {
            stopBreaking(client);
            walker.stop();
            trip.cancel();
        } else {
            // Нажатия, накопившиеся до включения, — не вмешательство.
            legs.userSteers();
            homing.resume();
        }
        homing.reset();
        attempts.clear();
        idleSince = -1;
    }

    /** Точку поставили заново или убрали: прежний переход и прежняя неудача больше ничего не значат. */
    public void pointChanged() {
        trip.cancel();
        homing.pointChanged();
    }

    /** Сколько раз за запуск сказали, что дороги нет (для проверок). */
    public int noWayCount() {
        return noWayCount;
    }

    public FarmerConfig config() {
        return config;
    }

    /** Пока ломается тыква или арбуз, игра не должна сбрасывать прогресс (см. MinecraftMixin). */
    public boolean isBreaking() {
        return breaking != null;
    }

    public void reset() {
        enabled = false;
        level = null;
        lastPlayer = null;
        forget();
    }

    /** Всё, что относится к прежнему миру или прежней жизни. */
    private void forget() {
        breaking = null;
        remembered.clear();
        retryAt.clear();
        attempts.clear();
        broken.clear();
        lastCrops = Integer.MAX_VALUE;
        idleSince = -1;
        walker.clear();
        trip.cancel();
        trip.forgetDoors();
        homing.reset();
    }

    /** Что сервер говорит о блоке (см. ClientLevelMixin). */
    public void serverBlock(BlockPos pos, BlockState state) {
        walker.blockChanged(pos);
        BlockState before = broken.get(pos);
        if (before != null && !before.equals(state)) {
            broken.remove(pos);
            attempts.accepted(List.of(pos, Kind.HARVEST));
        }
    }

    public void tick(Minecraft client) {
        ticks++;
        LocalPlayer player = client.player;
        MultiPlayerGameMode gameMode = client.gameMode;
        if (player == null || gameMode == null || client.level == null) return;
        // Возрождение заменяет игрока в том же мире; смерть видно не всегда (мгновенное возрождение).
        // Не isAlive: после портала прежний игрок тоже «не жив», хотя не умирал.
        boolean died = player.isDeadOrDying() || lastPlayer != null && player != lastPlayer
                && (client.level == level || lastPlayer.isDeadOrDying());
        lastPlayer = player;
        if (client.level != level) {
            level = client.level;
            forget();
        }
        if (died) {
            stopBreaking(client);
            forget();
            homing.died();
            // Нажатое до смерти не считается.
            legs.userSteers();
        }
        // Дверь, открытую нами, закрываем и после прерванного перехода, и после выключения.
        trip.tendDoors(client, config.closeDoors);
        if (!enabled || !player.isAlive()) return;
        if (player.hurtTime > 0) homing.hurt(ticks, body);
        // Руки игрока важнее всего, даже посреди копания и еды: отдаём управление в тот же тик.
        boolean steering = legs.userSteers();
        if (steering) homing.userInput(ticks, body);
        // Открыто меню, игрок ест или сам что-то делает мышью: не мешаем.
        if (client.screen != null || player.isSpectator() || player.isUsingItem()
                || client.options.keyAttack.isDown() || client.options.keyUse.isDown()) {
            stopBreaking(client);
            walker.stop();
            trip.pause();
            homing.interrupted();
            return;
        }
        worldId = HvoyaMod.worldId(client);
        int crops = 0;
        for (Item item : Walker.CROPS) crops += player.getInventory().countItem(item);
        // Урожай прибавился, пока ходили сами: это тоже дело.
        if (crops > lastCrops && (walker.moving() || trip.active() || homing.outing())) homing.worked();
        lastCrops = crops;
        if (breaking != null) {
            walker.stop();
            trip.pause();
            idleSince = -1;
            homing.interrupted();
            if (ticks - breakingSince > BREAK_TIMEOUT) {
                retryAt.put(breaking, ticks + Attempts.LEAVE);
            } else if (isRipe(breaking) && Compat.canReach(gameMode, player, breaking)) {
                gameMode.continueDestroyBlock(breaking, Direction.UP);
                player.swing(InteractionHand.MAIN_HAND);
                return;
            }
            stopBreaking(client);
        }
        if (!steering) {
            homing.tick(ticks, config.walk, config.returnWhenDone && config.returnPoints.containsKey(worldId),
                    config.returnAfter, body);
        }
        if (ticks < nextAction) return;

        Task task = findTask(gameMode, player);
        if (task == null) {
            if (idleSince < 0) idleSince = ticks;
            return;
        }
        // Удачный сбор с мукой тратит муку; если её столько же и блок тот же, значит сбор откатили.
        int spent = task.kind == Kind.FERTILIZE ? 0 : player.getInventory().countItem(Items.BONE_MEAL);
        if (attempts.hopeless(List.of(task.pos, task.kind), List.of(level.getBlockState(task.pos), spent), ticks)) {
            retryAt.put(task.pos, ticks + Attempts.LEAVE);
            return;
        }
        idleSince = -1;
        homing.worked();
        nextAction = ticks + ACTION_DELAY;
        retryAt.put(task.pos, ticks + switch (task.kind) {
            case HARVEST -> REPLANT_DELAY;
            case PLANT -> RETRY_DELAY;
            case FERTILIZE -> ACTION_DELAY * 2;
        });

        switch (task.kind) {
            case HARVEST -> {
                broken.put(task.pos, level.getBlockState(task.pos));
                gameMode.startDestroyBlock(task.pos, Direction.UP);
                player.swing(InteractionHand.MAIN_HAND);
                if (isRipe(task.pos)) {
                    breaking = task.pos;
                    breakingSince = ticks;
                }
            }
            case PLANT -> {
                BlockPos ground = task.pos.below();
                use(client, task.item, ground, new Vec3(ground.getX() + 0.5, ground.getY() + 0.9, ground.getZ() + 0.5));
            }
            case FERTILIZE -> use(client, task.item, task.pos,
                    new Vec3(task.pos.getX() + 0.5, task.pos.getY() + 0.1, task.pos.getZ() + 0.5));
        }
    }

    private static Legs.Key key(Supplier<KeyMapping> mapping) {
        return new Legs.Key() {
            @Override
            public boolean isDown() {
                return mapping.get().isDown();
            }

            @Override
            public void setDown(boolean down) {
                mapping.get().setDown(down);
            }

            @Override
            public boolean consumeClick() {
                return mapping.get().consumeClick();
            }
        };
    }

    /** Ноги и глаза для Homing: что он решает, здесь делается в игре. */
    private class Body implements Homing.Body {
        /** Что видели на поле в последний раз: по этому ищем, откуда взяться за работу. */
        private final List<Zone> fields = new ArrayList<>();
        private final List<List<BlockPos>> work = new ArrayList<>();
        private final List<List<ItemEntity>> drops = new ArrayList<>();

        @Override
        public Homing.Zone zoneTick() {
            Minecraft client = Minecraft.getInstance();
            boolean done = idleSince >= 0 && ticks - idleSince >= WALK_AFTER;
            if (!walker.moving() && !done) {
                walker.stop();
                return Homing.Zone.NOT_RUN;
            }
            return walker.tick(client, config.zones, pos -> hasWork(client, pos),
                    pos -> retryAt.put(pos, ticks + Attempts.LEAVE), ticks);
        }

        @Override
        public void zoneStop() {
            walker.stop();
        }

        @Override
        public boolean zoneMoving() {
            return walker.moving();
        }

        @Override
        public boolean atPoint() {
            LocalPlayer player = Minecraft.getInstance().player;
            FarmerConfig.Point point = config.returnPoints.get(worldId);
            return Trip.cell(player).y() == point.y()
                    && Math.hypot(player.getX() - point.x() - 0.5, player.getZ() - point.z() - 0.5) < 1.2;
        }

        @Override
        public int fieldWork() {
            Minecraft client = Minecraft.getInstance();
            fields.clear();
            work.clear();
            drops.clear();
            int count = 0;
            for (Zone zone : config.zones) {
                if (!zone.world().equals(worldId)) continue;
                fields.add(zone);
                List<Targets.Rect> one = List.of(Walker.rect(zone));
                work.add(Walker.work(one, pos -> hasWork(client, pos)));
                drops.add(walker.drops(client.level, client.player, one));
                count += work.get(work.size() - 1).size() + drops.get(drops.size() - 1).size();
            }
            return count;
        }

        @Override
        public int otherWork() {
            fieldWork();
            int count = 0;
            // Только что осмотренные зоны убираем: переход за этим числом должен вести на другие.
            for (int i = fields.size() - 1; i >= 0; i--) {
                if (walker.area().contains(Walker.rect(fields.get(i)))) {
                    fields.remove(i);
                    work.remove(i);
                    drops.remove(i);
                } else {
                    count += work.get(i).size() + drops.get(i).size();
                }
            }
            return count;
        }

        @Override
        public void startTrip(boolean home) {
            if (home) {
                FarmerConfig.Point point = config.returnPoints.get(worldId);
                trip.start(cell -> cell.x() == point.x() && cell.y() == point.y() && cell.z() == point.z(),
                        cell -> Math.abs(cell.x() - point.x()) + Math.abs(cell.z() - point.z()));
                return;
            }
            Route.Cell from = Trip.cell(Minecraft.getInstance().player);
            Minecraft client = Minecraft.getInstance();
            double reach = Compat.reach(client.gameMode, client.player);
            List<Targets.Rect> rects = fields.stream().map(Walker::rect).toList();
            List<List<Route.Cell>> plants = work.stream().map(Walker::cells).toList();
            List<List<Targets.Spot>> spots = drops.stream().map(Walker::spots).toList();
            trip.start(cell -> {
                // С той клетки, где стоим, всё достижимое и так сделано.
                if (cell.equals(from)) return false;
                for (int i = 0; i < rects.size(); i++) {
                    if (Targets.worksFrom(rects.get(i), cell, plants.get(i), spots.get(i), reach)) return true;
                }
                return false;
            }, cell -> rects.stream()
                    // До края зоны с запасом на урожай, отлетевший за неё.
                    .mapToInt(z -> Math.max(0,
                            Math.max(z.x1() - Targets.MARGIN - cell.x(), cell.x() - z.x2() - Targets.MARGIN))
                            + Math.max(0, Math.max(z.z1() - Targets.MARGIN - cell.z(),
                            cell.z() - z.z2() - Targets.MARGIN)))
                    .min().orElse(0));
        }

        @Override
        public boolean tripActive() {
            return trip.active();
        }

        @Override
        public Homing.Step tripTick() {
            return trip.tick(Minecraft.getInstance());
        }

        @Override
        public void tripSuspend() {
            trip.suspend();
        }

        @Override
        public void tripCancel() {
            trip.cancel();
        }

        @Override
        public void arrived() {
            idleSince = -1;
        }

        @Override
        public void noWay(boolean home) {
            noWayCount++;
            HvoyaMod.say(Component.translatable(home
                    ? "message.hvoya_farmer.no_way_back" : "message.hvoya_farmer.no_way_field"));
        }
    }

    private boolean hasWork(Minecraft client, BlockPos pos) {
        remember(pos);
        if (retryAt.getOrDefault(pos, 0L) > ticks) return false;
        return taskAt(client.player, pos, false) != null;
    }

    private void stopBreaking(Minecraft client) {
        if (breaking != null && client.gameMode != null) client.gameMode.stopDestroyBlock();
        breaking = null;
    }

    private Task findTask(MultiPlayerGameMode gameMode, LocalPlayer player) {
        BlockPos center = BlockPos.containing(player.getEyePosition());
        int radius = (int) Math.ceil(Compat.reach(gameMode, player));
        boolean hasBoneMeal = config.boneMeal && has(player, Items.BONE_MEAL);
        Task best = null;
        double bestDistance = 0;
        for (BlockPos cursor : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius))) {
            if (!Compat.canReach(gameMode, player, cursor)) continue;
            BlockPos pos = cursor.immutable();
            remember(pos);
            if (retryAt.getOrDefault(pos, 0L) > ticks) continue;
            Task task = taskAt(player, pos, hasBoneMeal);
            if (task == null) continue;
            double distance = player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos));
            if (best == null || task.kind.ordinal() < best.kind.ordinal()
                    || task.kind == best.kind && distance < bestDistance) {
                best = task;
                bestDistance = distance;
            }
        }
        return best;
    }

    private Task taskAt(LocalPlayer player, BlockPos pos, boolean hasBoneMeal) {
        Zone zone = config.zoneAt(worldId, pos);
        if (zone == null && config.onlyZones) return null;
        if (isRipe(pos)) return config.harvest ? new Task(Kind.HARVEST, pos, null) : null;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CropBlock
                || state.getBlock() instanceof StemBlock && state.getValue(StemBlock.AGE) < StemBlock.MAX_AGE) {
            return hasBoneMeal ? new Task(Kind.FERTILIZE, pos, Items.BONE_MEAL) : null;
        }
        if (!config.plant || !state.isAir()) return null;
        if (zone != null) {
            Scheme scheme = config.scheme(zone.scheme());
            return scheme == null ? null : planByScheme(player, pos, zone.plantAt(scheme, pos));
        }

        BlockState ground = level.getBlockState(pos.below());
        boolean soulSand = ground.is(Blocks.SOUL_SAND);
        if (!soulSand && !ground.is(Blocks.FARMLAND)) return null;

        // Где культура уже росла, сажаем её же, даже рядом со стеблем.
        Item wanted = remembered.get(pos);
        if (wanted != null && (wanted == Items.NETHER_WART) == soulSand) {
            return has(player, wanted) ? new Task(Kind.PLANT, pos, wanted) : null;
        }
        if (soulSand) {
            return has(player, Items.NETHER_WART) ? new Task(Kind.PLANT, pos, Items.NETHER_WART) : null;
        }
        // Свободную грядку рядом со стеблем не занимаем: туда вырастет тыква или арбуз.
        if (nextToStem(pos)) return null;
        Item seed = firstAvailable(player, FARMLAND_SEEDS);
        return seed != null ? new Task(Kind.PLANT, pos, seed) : null;
    }

    /** В зоне сажаем только то, что нарисовано в схеме, и только туда, где оно выживет. */
    private Task planByScheme(LocalPlayer player, BlockPos pos, Plant plant) {
        if (plant == Plant.EMPTY || !has(player, plant.item)) return null;
        // На тростник тростник тоже «ставится», но это уже его рост, а не посадка.
        if (level.getBlockState(pos.below()).is(Blocks.SUGAR_CANE)) return null;
        if (!plant.block.defaultBlockState().canSurvive(level, pos)) return null;
        return new Task(Kind.PLANT, pos, plant.item);
    }

    /** Запоминает, что где растёт, чтобы после сбора посадить то же самое. */
    private void remember(BlockPos pos) {
        Block block = level.getBlockState(pos).getBlock();
        Item seed = block == Blocks.WHEAT ? Items.WHEAT_SEEDS
                : block == Blocks.CARROTS ? Items.CARROT
                : block == Blocks.POTATOES ? Items.POTATO
                : block == Blocks.BEETROOTS ? Items.BEETROOT_SEEDS
                : block == Blocks.NETHER_WART ? Items.NETHER_WART
                : null;
        if (seed != null) remembered.put(pos, seed);
    }

    private boolean isRipe(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        if (block instanceof CropBlock crop) return crop.isMaxAge(state);
        if (block instanceof NetherWartBlock) return state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
        // У тростника срезаем только второй блок: нижний остаётся расти.
        if (block == Blocks.SUGAR_CANE) {
            return level.getBlockState(pos.below()).is(Blocks.SUGAR_CANE)
                    && !level.getBlockState(pos.below(2)).is(Blocks.SUGAR_CANE);
        }
        // Тыкву и арбуз берём только те, что выросли на стебле, постройки не трогаем.
        if (block == Blocks.MELON) return hasStem(pos, Blocks.ATTACHED_MELON_STEM);
        if (block == Blocks.PUMPKIN) return hasStem(pos, Blocks.ATTACHED_PUMPKIN_STEM);
        return false;
    }

    private boolean hasStem(BlockPos fruit, Block stem) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState state = level.getBlockState(fruit.relative(side));
            if (state.is(stem) && state.getValue(AttachedStemBlock.FACING) == side.getOpposite()) return true;
        }
        return false;
    }

    private boolean nextToStem(BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            Block block = level.getBlockState(pos.relative(side)).getBlock();
            if (block instanceof StemBlock || block instanceof AttachedStemBlock) return true;
        }
        return false;
    }

    private static boolean has(LocalPlayer player, Item item) {
        return player.getOffhandItem().is(item) || findSlot(player.getInventory(), s -> s.is(item)) >= 0;
    }

    private static Item firstAvailable(LocalPlayer player, List<Item> items) {
        if (items.contains(player.getOffhandItem().getItem())) return player.getOffhandItem().getItem();
        int slot = findSlot(player.getInventory(), s -> items.contains(s.getItem()));
        return slot >= 0 ? player.getInventory().getItem(slot).getItem() : null;
    }

    /** Слоты 0–8 это хотбар, 9–35 остальной инвентарь. */
    private static int findSlot(Inventory inventory, Predicate<ItemStack> match) {
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            if (match.test(inventory.getItem(slot))) return slot;
        }
        return -1;
    }

    /** Берёт предмет в руку, применяет на блок и возвращает руку как было. */
    private void use(Minecraft client, Item item, BlockPos target, Vec3 hit) {
        LocalPlayer player = client.player;
        Inventory inventory = player.getInventory();
        int previous = Compat.selected(inventory);
        InteractionHand hand = InteractionHand.OFF_HAND;
        if (!player.getOffhandItem().is(item)) {
            hand = InteractionHand.MAIN_HAND;
            int slot = findSlot(inventory, s -> s.is(item));
            if (slot < 0) return;
            if (slot >= Inventory.getSelectionSize()) {
                int free = findSlot(inventory, ItemStack::isEmpty);
                int hotbar = free >= 0 && free < Inventory.getSelectionSize() ? free : Inventory.getSelectionSize() - 1;
                client.gameMode.handleInventoryMouseClick(
                        player.inventoryMenu.containerId, slot, hotbar, ClickType.SWAP, player);
                slot = hotbar;
            }
            Compat.select(inventory, slot);
        }
        BlockHitResult result = new BlockHitResult(hit, Direction.UP, target, false);
        if (client.gameMode.useItemOn(player, hand, result).consumesAction()) player.swing(hand);
        Compat.select(inventory, previous);
    }
}
