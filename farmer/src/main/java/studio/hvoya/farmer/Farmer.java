package studio.hvoya.farmer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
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
    private final Walker walker = new Walker();
    private long idleSince = -1;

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
            walker.stop(client);
        }
        idleSince = -1;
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
        breaking = null;
        level = null;
        remembered.clear();
        retryAt.clear();
        idleSince = -1;
    }

    public void tick(Minecraft client) {
        ticks++;
        LocalPlayer player = client.player;
        MultiPlayerGameMode gameMode = client.gameMode;
        if (!enabled || player == null || gameMode == null || client.level == null) return;
        if (client.level != level) {
            level = client.level;
            breaking = null;
            remembered.clear();
            retryAt.clear();
        }
        // Открыто меню, игрок ест или сам что-то делает мышью: не мешаем.
        if (client.screen != null || !player.isAlive() || player.isSpectator() || player.isUsingItem()
                || client.options.keyAttack.isDown() || client.options.keyUse.isDown()) {
            stopBreaking(client);
            walker.stop(client);
            return;
        }
        if (breaking != null) {
            walker.stop(client);
            idleSince = -1;
            if (isRipe(breaking) && player.isWithinBlockInteractionRange(breaking, 0)) {
                gameMode.continueDestroyBlock(breaking, Direction.UP);
                player.swing(InteractionHand.MAIN_HAND);
                return;
            }
            stopBreaking(client);
        }
        worldId = FarmerConfig.worldId(client);
        walk(client);
        if (ticks < nextAction) return;

        Task task = findTask(player);
        if (task == null) {
            if (idleSince < 0) idleSince = ticks;
            return;
        }
        idleSince = -1;
        nextAction = ticks + ACTION_DELAY;
        retryAt.put(task.pos, ticks + switch (task.kind) {
            case HARVEST -> REPLANT_DELAY;
            case PLANT -> RETRY_DELAY;
            case FERTILIZE -> ACTION_DELAY * 2;
        });

        switch (task.kind) {
            case HARVEST -> {
                gameMode.startDestroyBlock(task.pos, Direction.UP);
                player.swing(InteractionHand.MAIN_HAND);
                if (isRipe(task.pos)) breaking = task.pos;
            }
            case PLANT -> {
                BlockPos ground = task.pos.below();
                use(client, task.item, ground, new Vec3(ground.getX() + 0.5, ground.getY() + 0.9, ground.getZ() + 0.5));
            }
            case FERTILIZE -> use(client, task.item, task.pos,
                    new Vec3(task.pos.getX() + 0.5, task.pos.getY() + 0.1, task.pos.getZ() + 0.5));
        }
    }

    /** Трогаемся, когда рядом всё сделано; начатый переход доводим до конца, работая на ходу. */
    private void walk(Minecraft client) {
        var keys = client.options;
        boolean steering = keys.keyDown.isDown() || keys.keyLeft.isDown() || keys.keyRight.isDown()
                || keys.keyJump.isDown() || keys.keyShift.isDown();
        boolean done = idleSince >= 0 && ticks - idleSince >= WALK_AFTER;
        if (!config.walk || steering || !walker.moving() && !done) {
            walker.stop(client);
            return;
        }
        walker.tick(client, config.zones, pos -> {
            remember(pos);
            if (retryAt.getOrDefault(pos, 0L) > ticks) return false;
            Task task = taskAt(client.player, pos, false);
            return task != null;
        });
    }

    private void stopBreaking(Minecraft client) {
        if (breaking != null && client.gameMode != null) client.gameMode.stopDestroyBlock();
        breaking = null;
    }

    private Task findTask(LocalPlayer player) {
        BlockPos center = BlockPos.containing(player.getEyePosition());
        int radius = (int) Math.ceil(player.blockInteractionRange());
        boolean hasBoneMeal = config.boneMeal && has(player, Items.BONE_MEAL);
        Task best = null;
        double bestDistance = 0;
        for (BlockPos cursor : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius))) {
            if (!player.isWithinBlockInteractionRange(cursor, 0)) continue;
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
        int previous = inventory.getSelectedSlot();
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
            inventory.setSelectedSlot(slot);
        }
        BlockHitResult result = new BlockHitResult(hit, Direction.UP, target, false);
        if (client.gameMode.useItemOn(player, hand, result).consumesAction()) player.swing(hand);
        inventory.setSelectedSlot(previous);
    }
}
