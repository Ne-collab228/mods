package studio.hvoya.hud;

import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.TorchflowerCropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import studio.hvoya.hud.logic.PendingBreaks;

/** Что считается урожаем. world — блоки мира по месту: в игре это level::getBlockState. */
public final class Crops {
    // В 1.20.3 у этих полей сменились внутренние имена Fabric: на 1.20.2 их берут из реестра по id.
    //? if >=1.20.2 && <1.20.5
    private static final net.minecraft.world.level.block.Block PUMPKIN = block("pumpkin");
    private static final net.minecraft.world.level.block.Block MELON = block("melon");

    private static net.minecraft.world.level.block.Block block(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(new net.minecraft.resources.ResourceLocation(id));
    }
    //? else
    private static final net.minecraft.world.level.block.Block PUMPKIN = Blocks.PUMPKIN;
    private static final net.minecraft.world.level.block.Block MELON = Blocks.MELON;
    //? end

    private Crops() {
    }

    /** Клетки урожая, которые пропадут, если сломать этот блок. Незрелое и постороннее не считается. */
    public static java.util.List<BlockPos> harvested(Function<BlockPos, BlockState> world, BlockPos pos, BlockState state) {
        if (state.is(Blocks.SUGAR_CANE)) return cane(world, pos);
        if (!isRipe(world, pos, state)) return java.util.List.of();
        // Кувшинка занимает два блока: считаем один раз, по нижнему.
        if (state.is(Blocks.PITCHER_CROP) && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) {
            return java.util.List.of(pos.below());
        }
        return java.util.List.of(pos.immutable());
    }

    private static boolean isRipe(Function<BlockPos, BlockState> world, BlockPos pos, BlockState state) {
        if (state.is(Blocks.WHEAT) || state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES)
                || state.is(Blocks.BEETROOTS)) {
            return ((CropBlock) state.getBlock()).isMaxAge(state);
        }
        if (state.is(Blocks.NETHER_WART)) return state.getValue(NetherWartBlock.AGE) >= 3;
        if (state.is(Blocks.COCOA)) return state.getValue(CocoaBlock.AGE) >= 2;
        if (state.is(Blocks.PITCHER_CROP)) return state.getValue(PitcherCropBlock.AGE) >= 4;
        // Выросший факелоцвет — уже обычный цветок; урожай только тот, что стоит на грядке.
        if (state.is(Blocks.TORCHFLOWER)) return world.apply(pos.below()).is(Blocks.FARMLAND);
        return state.is(PUMPKIN) || state.is(MELON);
    }

    /** Что растёт на месте, где сломали растение broken. */
    public static PendingBreaks.Seen look(Function<BlockPos, BlockState> world, BlockPos pos, Block broken) {
        BlockState state = world.apply(pos);
        if (broken == Blocks.TORCHFLOWER && state.is(Blocks.TORCHFLOWER_CROP)) {
            return state.getValue(TorchflowerCropBlock.AGE) > 0
                    ? PendingBreaks.Seen.GROWING : PendingBreaks.Seen.SEEDLING;
        }
        if (!state.is(broken)) return PendingBreaks.Seen.GONE;
        if (broken == Blocks.SUGAR_CANE || isRipe(world, pos, state)) return PendingBreaks.Seen.RIPE;
        int age = 0;
        if (state.getBlock() instanceof CropBlock) {
            // Возраст свёклы и остальных хранится в разных свойствах.
            age = state.is(Blocks.BEETROOTS) ? state.getValue(BeetrootBlock.AGE) : state.getValue(CropBlock.AGE);
        } else if (state.is(Blocks.NETHER_WART)) {
            age = state.getValue(NetherWartBlock.AGE);
        } else if (state.is(Blocks.COCOA)) {
            age = state.getValue(CocoaBlock.AGE);
        } else if (state.is(Blocks.PITCHER_CROP)) {
            age = state.getValue(PitcherCropBlock.AGE);
        }
        return age > 0 ? PendingBreaks.Seen.GROWING : PendingBreaks.Seen.SEEDLING;
    }

    /** Эти блоки игрок может поставить сам, и тогда это не урожай. */
    public static boolean placeable(BlockState state) {
        return state.is(PUMPKIN) || state.is(MELON) || state.is(Blocks.TORCHFLOWER);
    }

    /** У тростника урожай — всё выше нижнего блока: сломанный и те, что осыплются следом. */
    private static java.util.List<BlockPos> cane(Function<BlockPos, BlockState> world, BlockPos pos) {
        java.util.List<BlockPos> result = new java.util.ArrayList<>();
        BlockPos up = pos.immutable();
        if (!world.apply(pos.below()).is(Blocks.SUGAR_CANE)) up = up.above();
        while (world.apply(up).is(Blocks.SUGAR_CANE)) {
            result.add(up);
            up = up.above();
        }
        return result;
    }
}
