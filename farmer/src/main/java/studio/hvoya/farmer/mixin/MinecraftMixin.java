package studio.hvoya.farmer.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.farmer.FarmerClient;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    // Без зажатой левой кнопки игра каждый тик отменяет ломание блока.
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void hvoyaFarmer$keepBreaking(boolean attacking, CallbackInfo ci) {
        if (!attacking && FarmerClient.FARMER.isBreaking()) ci.cancel();
    }
}
