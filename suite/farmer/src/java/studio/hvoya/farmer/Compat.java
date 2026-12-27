package studio.hvoya.farmer;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;

/** То, что в разных версиях игры называется по-разному. */
final class Compat {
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
