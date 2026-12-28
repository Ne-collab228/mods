//? if fabric && <1.21.6
package studio.hvoya.core.mixin;

// До 1.21.6 Fabric API даёт только HudRenderCallback, а тот рисует после чата и списка игроков.
// Начало полоски босса есть на всех этих версиях и зовётся каждый кадр, даже когда боссов нет.
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.core.HudHook;

@Mixin(BossHealthOverlay.class)
public abstract class BossBarMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void __MOD_ID__$hud(GuiGraphics graphics, CallbackInfo ci) {
        HudHook.draw(graphics);
    }
}
//? end
