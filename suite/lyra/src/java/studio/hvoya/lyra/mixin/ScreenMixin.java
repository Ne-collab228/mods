package studio.hvoya.lyra.mixin;

import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.lyra.LyraMod;

/**
 * Мини-плеер поверх чата: под ним он был бы без кнопок. Окна с ячейками рисуют его в ContainerDrawMixin —
 * раньше предмета на курсоре и подсказок.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    // С 1.21.6 подсказки откладываются и рисуются после экрана: встаём перед ними.
    //? if >=26.1
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;extractDeferredElements(IIF)V"))
    //? elif >=1.21.11
    @Inject(method = "renderWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderDeferredElements()V"))
    //? else
    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    //? end
    private void __MOD_ID__$mini(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        LyraMod mod = LyraMod.instance();
        if (mod == null || (Object) this instanceof AbstractContainerScreen<?>) return;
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
