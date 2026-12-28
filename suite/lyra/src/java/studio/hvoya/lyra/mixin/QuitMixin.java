package studio.hvoya.lyra.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.lyra.LyraMod;

@Mixin(Minecraft.class)
public abstract class QuitMixin {
    @Inject(method = "destroy", at = @At("HEAD"))
    private void __MOD_ID__$quit(CallbackInfo ci) {
        LyraMod mod = LyraMod.instance();
        if (mod != null) mod.shutdown();
    }
}
