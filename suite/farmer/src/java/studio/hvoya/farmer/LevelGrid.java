package studio.hvoya.farmer;

import java.util.List;
import java.util.Set;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.shapes.Shapes;

/** Настоящий мир в виде сетки для поиска дороги. blocked — двери, которые не поддались. */
final class LevelGrid extends BlockGrid {
    private static final Set<Block> HARMFUL = Set.of(
            Blocks.CACTUS, Blocks.SWEET_BERRY_BUSH, Blocks.POWDER_SNOW, Blocks.MAGMA_BLOCK, Blocks.WITHER_ROSE,
            Blocks.COBWEB, Blocks.POINTED_DRIPSTONE, Blocks.NETHER_PORTAL, Blocks.END_PORTAL, Blocks.END_GATEWAY,
            Blocks.LAVA_CAULDRON, Blocks.BIG_DRIPLEAF, Blocks.SCAFFOLDING, Blocks.TRIPWIRE);

    private static final List<Box> WHOLE = List.of(new Box(0, 0, 0, 1, 1, 1));

    private final ClientLevel level;
    private final Set<BlockPos> blocked;

    LevelGrid(ClientLevel level, Set<BlockPos> blocked) {
        this.level = level;
        this.blocked = blocked;
    }

    static BlockPos pos(Route.Cell cell) {
        return new BlockPos(cell.x(), cell.y(), cell.z());
    }

    /** Дверь, которая по своему материалу открывается рукой, или калитка. Железной нужен редстоун: это стена. */
    static boolean opensByHand(BlockState state) {
        return state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()
                || state.getBlock() instanceof FenceGateBlock;
    }

    @Override
    protected List<Box> boxes(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        var shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty()) return List.of();
        // Обход зоны спрашивает пол под каждой клеткой каждый тик: обычный блок не разбираем.
        if (shape == Shapes.block()) return WHOLE;
        return shape.toAabbs().stream()
                .map(b -> new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)).toList();
    }

    @Override
    protected boolean harmful(int x, int y, int z) {
        BlockState state = level.getBlockState(new BlockPos(x, y, z));
        return !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || state.is(BlockTags.CAMPFIRES)
                || HARMFUL.contains(state.getBlock());
    }

    @Override
    protected boolean burns(int x, int y, int z) {
        BlockState state = level.getBlockState(new BlockPos(x, y, z));
        return state.is(Blocks.CACTUS) || state.is(Blocks.LAVA) || state.is(BlockTags.FIRE);
    }

    @Override
    protected boolean farmlandBlock(int x, int y, int z) {
        return level.getBlockState(new BlockPos(x, y, z)).is(Blocks.FARMLAND);
    }

    @Override
    protected boolean waterlogged(int x, int y, int z) {
        BlockState state = level.getBlockState(new BlockPos(x, y, z));
        return state.getFluidState().is(FluidTags.WATER) && !HARMFUL.contains(state.getBlock());
    }

    @Override
    protected boolean opening(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        return opensByHand(level.getBlockState(pos));
    }

    @Override
    public Route.Axis door(Route.Cell cell) {
        BlockPos pos = pos(cell);
        BlockState state = level.getBlockState(pos);
        if (!opensByHand(state) || blocked.contains(pos)) return Route.Axis.NONE;
        if (state.getBlock() instanceof DoorBlock
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER) {
            return Route.Axis.NONE;
        }
        return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis() == Direction.Axis.X
                ? Route.Axis.X : Route.Axis.Z;
    }
}
