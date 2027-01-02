package studio.hvoya.lyra.mixin;

// Начало полоски босса зовётся каждый кадр, даже без боссов: чат и список игроков рисуются позже.
import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.lyra.LyraMod;

@Mixin(BossHealthOverlay.class)
public abstract class HudMixin {
    //? if >=26.1
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    //? else
    @Inject(method = "render", at = @At("HEAD"))
    //? end
    private void __MOD_ID__$mini(__GRAPHICS__ graphics, CallbackInfo ci) {
        LyraMod mod = LyraMod.instance();
        if (mod != null) mod.drawHud(graphics);
    }
}
