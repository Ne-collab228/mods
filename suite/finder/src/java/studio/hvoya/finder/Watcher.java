package studio.hvoya.finder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import studio.hvoya.finder.logic.Chest;
import studio.hvoya.finder.logic.Gate;
import studio.hvoya.finder.logic.Pos;
import studio.hvoya.finder.logic.Stored;

/** Учится на открытых игроком контейнерах. Неоткрытые не трогает и сервер ни о чём не спрашивает. */
public final class Watcher {
    /** Блок, по которому щёлкнули, и вторая половина двойного сундука. */
    public record Target(Level level, BlockPos pos, BlockPos second) {
        boolean covers(Pos p) {
            return p.equals(Watcher.pos(pos)) || second != null && p.equals(Watcher.pos(second));
        }
    }

    private static final Gate<Target> GATE = new Gate<>();
    private static long tick;
    private static Level gateLevel;
    private static AbstractContainerScreen<?> screen;
    private static Target open;
    /** Только что закрытое окно: другой мод может показать своё поверх и вернуть это же. */
    private static AbstractContainerScreen<?> lastScreen;
    private static Target lastTarget;
    private static final Set<Pos> BROKEN = new HashSet<>();
    private static Level brokenIn;

    private Watcher() {
    }

    static Pos pos(BlockPos pos) {
        return pos == null ? null : new Pos(pos.getX(), pos.getY(), pos.getZ());
    }

    static BlockPos blockPos(Pos pos) {
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }

    /** Вторая половина двойного сундука или null. */
    static BlockPos other(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        Direction side = ChestBlock.getConnectedDirection(state);
        BlockPos other = pos.relative(side);
        return level.getBlockState(other).getBlock() == state.getBlock() ? other : null;
    }

    static boolean isStorage(BlockState state) {
        return state.getBlock() instanceof ChestBlock || state.getBlock() instanceof BarrelBlock
                || state.getBlock() instanceof ShulkerBoxBlock;
    }

    private static boolean blocked(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock) return ChestBlock.isChestBlockedAt(level, pos);
        if (!(state.getBlock() instanceof ShulkerBoxBlock)) return false;
        // Уже открытый кем-то шалкер места не требует.
        if (level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity box && !box.isClosed()) return false;
        // Крышке нужна свободной ближняя половина соседнего блока.
        Direction side = state.getValue(ShulkerBoxBlock.FACING);
        AABB block = new AABB(pos);
        AABB lid = block.move(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5)
                .intersect(block.move(side.getStepX(), side.getStepY(), side.getStepZ()));
        return !level.noCollision(lid.deflate(1e-6));
    }

    public static void clickBlock(LocalPlayer player, BlockHitResult hit) {
        // Присев с предметом в руке, игрок не открывает блок, а ставит или применяет.
        boolean skips = player.isSecondaryUseActive()
                && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty());
        Level level = level();
        if (level == null) return;
        if (skips || !isStorage(level.getBlockState(hit.getBlockPos()))) {
            GATE.other(tick);
            return;
        }
        BlockPos pos = hit.getBlockPos().immutable();
        BlockPos second = other(level, pos);
        // Придавленный сундук и шалкер без места для крышки сервер не откроет: их окна ждать незачем.
        if (blocked(level, pos) || second != null && blocked(level, second)) {
            GATE.skip();
            return;
        }
        GATE.click(new Target(level, pos, second), tick);
    }

    /** Текущий мир; в новом мире (и за прокси) номера щелчков начинаются заново. */
    private static Level level() {
        Level level = Minecraft.getInstance().level;
        if (level != gateLevel) {
            gateLevel = level;
            GATE.reset();
        }
        return level;
    }

    /** Пакет щелчка по блоку получил номер. */
    public static void sent(int sequence) {
        GATE.sent(sequence);
    }

    public static void acked(int sequence) {
        GATE.acked(sequence, tick);
    }

    public static void blockUpdated(BlockPos pos) {
        GATE.updated(target -> pos.equals(target.pos()), tick);
    }

    /** Вид контейнера; пустая строка, если это не он; null, если блок неизвестен. */
    static String kind(BlockState state) {
        // Так читается незагруженное место: что там на самом деле, неизвестно.
        if (state.is(Blocks.VOID_AIR)) return null;
        if (state.getBlock() instanceof TrappedChestBlock) return "trapped";
        if (state.getBlock() instanceof ChestBlock) return "chest";
        if (state.getBlock() instanceof BarrelBlock) return "barrel";
        return state.getBlock() instanceof ShulkerBoxBlock ? "shulker" : "";
    }

    /** Игрок ломает блок: для контейнера это довод, что его правда больше нет. */
    public static void breakBlock(BlockPos pos) {
        Level level = Minecraft.getInstance().level;
        if (level == null || !isStorage(level.getBlockState(pos))) return;
        broken().add(pos(pos));
    }

    /** Сломанное в этом мире; при смене мира (и за прокси тоже) список начинается заново. */
    static Set<Pos> broken() {
        Level level = Minecraft.getInstance().level;
        if (level != brokenIn) {
            BROKEN.clear();
            brokenIn = level;
        }
        return BROKEN;
    }

    public static void clickOther() {
        level();
        GATE.other(tick);
    }

    public static void clickEntity() {
        level();
        GATE.foreign(tick);
    }

    /** Открыт ли сейчас контейнер. */
    static boolean busy() {
        return screen != null;
    }

    static void tick() {
        tick++;
    }

    static void reset() {
        GATE.reset();
        gateLevel = null;
        screen = null;
        open = null;
        lastScreen = null;
        lastTarget = null;
        BROKEN.clear();
        brokenIn = null;
    }

    static void opened(AbstractContainerScreen<?> opened) {
        if (opened == screen || opened instanceof InventoryScreen || opened instanceof CreativeModeInventoryScreen) return;
        screen = opened;
        // Название по умолчанию бывает только у блока; с любым другим окно мог открыть и предмет, и плагин.
        boolean others = !(opened.getTitle().getContents() instanceof TranslatableContents);
        Target target = opened == lastScreen ? lastTarget : GATE.take(t -> matches(opened, t), others, tick);
        open = target != null && matches(opened, target) ? target : null;
        if (open != null) FinderMod.instance().highlight().opened(open);
    }

    /** Окно должно быть именно тем, что открывает этот блок: иначе это меню плагина или что-то ещё. */
    private static boolean matches(AbstractContainerScreen<?> opened, Target target) {
        Minecraft client = Minecraft.getInstance();
        if (client.level != target.level()) return false;
        BlockState state = target.level().getBlockState(target.pos());
        AbstractContainerMenu menu = opened.getMenu();
        String title;
        if (state.getBlock() instanceof ShulkerBoxBlock) {
            if (!(menu instanceof ShulkerBoxMenu)) return false;
            title = "container.shulkerBox";
        } else {
            int rows = target.second() == null ? 3 : 6;
            if (!isStorage(state) || !(menu instanceof ChestMenu chest) || chest.getRowCount() != rows) return false;
            title = state.getBlock() instanceof BarrelBlock ? "container.barrel"
                    : target.second() == null ? "container.chest" : "container.chestDouble";
        }
        // Чужое название по умолчанию (эндер-сундук, вагонетка) — точно не этот блок.
        if (opened.getTitle().getContents() instanceof TranslatableContents text) return text.getKey().equals(title);
        // В своём мире плагинов нет, и своё название не помеха.
        return client.getSingleplayerServer() != null || FinderMod.instance().settings().namedOnServers;
    }

    static void closed(AbstractContainerScreen<?> closed) {
        if (closed != screen) return;
        Target target = open;
        screen = null;
        open = null;
        lastScreen = closed;
        lastTarget = target;
        FinderMod mod = FinderMod.instance();
        if (target == null || !mod.settings().remember) return;
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.level != target.level() || !isStorage(target.level().getBlockState(target.pos()))) return;

        List<Stored> items = new ArrayList<>();
        for (Slot slot : closed.getMenu().slots) {
            if (slot.container != player.getInventory() && !slot.getItem().isEmpty()) items.add(Items.stored(slot.getItem()));
        }
        // Номер состояния 0 — содержимое от сервера ещё не пришло, и пустота ничего не значит.
        if (items.isEmpty() && closed.getMenu().getStateId() == 0) return;
        mod.remember(new Chest(FinderMod.dimension(client), kind(target.level().getBlockState(target.pos())),
                pos(target.pos()), pos(target.second()),
                items, System.currentTimeMillis()));
    }
}
