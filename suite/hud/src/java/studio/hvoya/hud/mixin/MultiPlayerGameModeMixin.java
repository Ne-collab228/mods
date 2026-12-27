package studio.hvoya.hud.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.hvoya.hud.Harvest;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
    // Через destroyBlock проходит любое ломание на клиенте: и мышью, и другими модами (Hvoya Farmer).
    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void hvoyaHud$before(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Harvest.beforeBreak(pos);
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void hvoyaHud$after(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Harvest.afterBreak(cir.getReturnValueZ());
    }
}
