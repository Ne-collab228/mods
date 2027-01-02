package studio.hvoya.lyra.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.lyra.LyraMod;

@Mixin(Minecraft.class)
public abstract class QuitMixin {
    // В 26.3 метода destroy нет: игра, выходя, зовёт close.
    //? if >=26.3
    @Inject(method = "close", at = @At("HEAD"))
    //? else
    @Inject(method = "destroy", at = @At("HEAD"))
    //? end
    private void __MOD_ID__$quit(CallbackInfo ci) {
        LyraMod mod = LyraMod.instance();
        if (mod != null) mod.shutdown();
    }
}
