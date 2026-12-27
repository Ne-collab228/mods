import com.google.gson.Gson;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import studio.hvoya.hud.*;
import studio.hvoya.hud.logic.Layout;
import studio.hvoya.hud.logic.PendingBreaks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.TorchflowerCropBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

public class GameTest {
    static int n;
    static void check(boolean ok, String what) { n++; if (!ok) throw new AssertionError(what); }
    static final java.util.Map<BlockPos, BlockState> WORLD = new java.util.HashMap<>();
    static BlockState at(BlockPos p) { return WORLD.getOrDefault(p, Blocks.AIR.defaultBlockState()); }
    static int count(BlockState s) { WORLD.put(BlockPos.ZERO, s); return Crops.harvested(GameTest::at, BlockPos.ZERO, s).size(); }
    static PendingBreaks.Seen look(BlockState s, net.minecraft.world.level.block.Block broken) {
        WORLD.put(BlockPos.ZERO, s); return Crops.look(GameTest::at, BlockPos.ZERO, broken); }
    static void more() {
        BlockPos zero = BlockPos.ZERO;
        WORLD.clear();
        check(count(Blocks.TORCHFLOWER.defaultBlockState()) == 0, "decorative torchflower");
        WORLD.put(zero.below(), Blocks.FARMLAND.defaultBlockState());
        check(count(Blocks.TORCHFLOWER.defaultBlockState()) == 1, "torchflower");
        var crop = Blocks.TORCHFLOWER_CROP.defaultBlockState();
        check(count(crop) == 0 && count(crop.setValue(TorchflowerCropBlock.AGE, 1)) == 0, "unripe torchflower");
        check(look(crop, Blocks.TORCHFLOWER) == PendingBreaks.Seen.SEEDLING, "torch seedling");
        check(look(crop.setValue(TorchflowerCropBlock.AGE, 1), Blocks.TORCHFLOWER) == PendingBreaks.Seen.GROWING, "torch growing");
        var pitcher = Blocks.PITCHER_CROP.defaultBlockState();
        for (int i = 0; i <= 3; i++) check(count(pitcher.setValue(PitcherCropBlock.AGE, i)) == 0, "unripe pitcher");
        var ripe = pitcher.setValue(PitcherCropBlock.AGE, 4);
        check(count(ripe) == 1, "pitcher");
        var upper = ripe.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER);
        WORLD.put(zero, upper);
        check(Crops.harvested(GameTest::at, zero, upper).get(0).equals(zero.below()), "pitcher upper half");
        check(look(ripe, Blocks.PITCHER_CROP) == PendingBreaks.Seen.RIPE, "pitcher back");
        var cane = Blocks.SUGAR_CANE.defaultBlockState();
        WORLD.clear();
        for (int i = 0; i < 3; i++) WORLD.put(zero.above(i), cane);
        check(Crops.harvested(GameTest::at, zero, cane).size() == 2, "cane base");
        check(Crops.harvested(GameTest::at, zero.above(), cane).size() == 2, "cane middle");
        check(Crops.harvested(GameTest::at, zero.above(2), cane).size() == 1, "cane top");
        for (var b : new net.minecraft.world.level.block.Block[] {Blocks.WHEAT, Blocks.BEETROOTS, Blocks.NETHER_WART, Blocks.COCOA}) {
            BlockState young = b.defaultBlockState();
            check(look(young, b) == PendingBreaks.Seen.SEEDLING, "seedling " + b);
            check(look(Blocks.AIR.defaultBlockState(), b) == PendingBreaks.Seen.GONE, "gone " + b);
        }
        check(look(Blocks.BEETROOTS.defaultBlockState().setValue(net.minecraft.world.level.block.BeetrootBlock.AGE, 1), Blocks.BEETROOTS) == PendingBreaks.Seen.GROWING, "beet growing");
    }
    public static void main(String[] a) {
        net.minecraft.SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (var b : new net.minecraft.world.level.block.Block[] {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS}) {
            CropBlock crop = (CropBlock) b;
            check(count(crop.getStateForAge(crop.getMaxAge())) == 1, "ripe " + b);
            for (int i = 0; i < crop.getMaxAge(); i++) check(count(crop.getStateForAge(i)) == 0, "unripe " + b + i);
        }
        for (int i = 0; i <= 3; i++) check(count(Blocks.NETHER_WART.defaultBlockState().setValue(NetherWartBlock.AGE, i)) == (i == 3 ? 1 : 0), "wart " + i);
        for (int i = 0; i <= 2; i++) check(count(Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.AGE, i)) == (i == 2 ? 1 : 0), "cocoa " + i);
        check(count(Blocks.PUMPKIN.defaultBlockState()) == 1, "pumpkin");
        check(count(Blocks.MELON.defaultBlockState()) == 1, "melon");
        check(count(Blocks.CARVED_PUMPKIN.defaultBlockState()) == 0, "carved");
        check(count(Blocks.MELON_STEM.defaultBlockState()) == 0, "stem");
        check(count(Blocks.STONE.defaultBlockState()) == 0, "stone");

        more();
        Gson gson = new Gson();
        HudConfig c = new HudConfig();
        c.coordsPlace = new Layout.Placement(Layout.Anchor.FREE, 0.25, 0.5);
        c.scale = 150;
        HudConfig back = gson.fromJson(gson.toJson(c), HudConfig.class);
        check(back.coordsPlace.equals(c.coordsPlace) && back.scale == 150, "round trip");
        HudConfig broken = gson.fromJson("{\"scale\":9999,\"dawnPlace\":{\"anchor\":\"NOPE\"},\"harvestPlace\":null}", HudConfig.class);
        broken.clean();
        HudConfig free = new HudConfig();
        free.place(Widget.DAWN, new Layout.Placement(Layout.Anchor.FREE, 0.2, 0.4));
        free.place(Widget.DAWN, Layout.Placement.corner(Layout.Anchor.TOP_RIGHT));
        HudConfig again = gson.fromJson(gson.toJson(free), HudConfig.class);
        again.clean();
        check(again.freePlaces.get(Widget.DAWN).equals(new Layout.Placement(Layout.Anchor.FREE, 0.2, 0.4)), "remembered free place saved");
        check(broken.scale == 200 && broken.coords && broken.threshold == 10, "defaults kept");
        check(broken.dawnPlace.equals(HudConfig.defaultPlace(Widget.DAWN)) && broken.harvestPlace != null, "repaired");
        System.out.println("OK " + n);
    }
}
