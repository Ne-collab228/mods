package studio.hvoya.farmer;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
//? if >=1.20.2 && <1.20.5
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
//? else
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
//? end

/** То, что в разных версиях игры называется по-разному. */
final class Compat {
    // В 1.20.3 у полей тыквы, арбуза, их стеблей и семян сменились внутренние имена Fabric: jar, собранный
    // под 1.20.4, на 1.20.2 их не находит. Поэтому там всё берётся из реестра по id.
    //? if >=1.20.2 && <1.20.5
    static final Block PUMPKIN = block("pumpkin");
    static final Block MELON = block("melon");
    static final Block PUMPKIN_STEM = block("pumpkin_stem");
    static final Block MELON_STEM = block("melon_stem");
    static final Block ATTACHED_PUMPKIN_STEM = block("attached_pumpkin_stem");
    static final Block ATTACHED_MELON_STEM = block("attached_melon_stem");
    static final Item PUMPKIN_SEEDS = item("pumpkin_seeds");
    static final Item MELON_SEEDS = item("melon_seeds");

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(new ResourceLocation(id));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(new ResourceLocation(id));
    }
    //? else
    static final Block PUMPKIN = Blocks.PUMPKIN;
    static final Block MELON = Blocks.MELON;
    static final Block PUMPKIN_STEM = Blocks.PUMPKIN_STEM;
    static final Block MELON_STEM = Blocks.MELON_STEM;
    static final Block ATTACHED_PUMPKIN_STEM = Blocks.ATTACHED_PUMPKIN_STEM;
    static final Block ATTACHED_MELON_STEM = Blocks.ATTACHED_MELON_STEM;
    static final Item PUMPKIN_SEEDS = Items.PUMPKIN_SEEDS;
    static final Item MELON_SEEDS = Items.MELON_SEEDS;
    //? end

    private Compat() {
    }

    static double reach(MultiPlayerGameMode gameMode, LocalPlayer player) {
        //? if >=1.20.5
        return player.blockInteractionRange();
        //? else
        return gameMode.getPickRange();
        //? end
    }

    static boolean canReach(MultiPlayerGameMode gameMode, LocalPlayer player, BlockPos pos) {
        //? if >=1.21.11
        return player.isWithinBlockInteractionRange(pos, 0);
        //? elif >=1.20.5
        return player.canInteractWithBlock(pos, 0);
        //? else
        var eye = player.getEyePosition();
        double x = Math.max(0, Math.max(pos.getX() - eye.x, eye.x - pos.getX() - 1));
        double y = Math.max(0, Math.max(pos.getY() - eye.y, eye.y - pos.getY() - 1));
        double z = Math.max(0, Math.max(pos.getZ() - eye.z, eye.z - pos.getZ() - 1));
        double reach = gameMode.getPickRange();
        return x * x + y * y + z * z < reach * reach;
        //? end
    }

    static int selected(Inventory inventory) {
        //? if >=1.21.5
        return inventory.getSelectedSlot();
        //? else
        return inventory.selected;
        //? end
    }

    static void select(Inventory inventory, int slot) {
        //? if >=1.21.5
        inventory.setSelectedSlot(slot);
        //? else
        inventory.selected = slot;
        //? end
    }
}
