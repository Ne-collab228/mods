package studio.hvoya.farmer.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.farmer.FarmerMod;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {
    // Что говорит о блоке сервер: по этому видно, принят ли сбор, и где изменился пол.
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
    private void hvoyaFarmer$serverBlock(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        FarmerMod.farmer().serverBlock(pos, state);
    }
}
