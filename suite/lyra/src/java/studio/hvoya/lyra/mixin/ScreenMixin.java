package studio.hvoya.lyra.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.lyra.LyraMod;

/** Мини-плеер поверх чата и инвентаря: под ними он был бы затемнён и без кнопок. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    //? if >=1.21.11
    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("TAIL"))
    //? else
    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    //? end
    private void __MOD_ID__$mini(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        LyraMod mod = LyraMod.instance();
        if (mod == null) return;
        //? if >=1.21.11
        graphics.nextStratum();
        mod.drawOverScreen(graphics, (Screen) (Object) this, mouseX, mouseY);
        //? else
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 350);
        mod.drawOverScreen(graphics, (Screen) (Object) this, mouseX, mouseY);
        graphics.pose().popPose();
        //? end
    }
}
