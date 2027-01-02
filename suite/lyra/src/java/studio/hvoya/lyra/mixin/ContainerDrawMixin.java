package studio.hvoya.lyra.mixin;

import net.minecraft.client.gui.__GRAPHICS__;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.lyra.LyraMod;
//? if <1.21.11
import studio.hvoya.core.mixin.ContainerScreenAccessor;
//? end

/** Мини-плеер в окне с ячейками: над самим окном, но под предметом на курсоре и подсказками. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerDrawMixin {
    //? if >=1.21.11
    //? if >=26.1
    @Inject(method = "extractCarriedItem", at = @At("HEAD"))
    //? else
    @Inject(method = "renderCarriedItem", at = @At("HEAD"))
    //? end
    private void __MOD_ID__$mini(__GRAPHICS__ graphics, int mouseX, int mouseY, CallbackInfo ci) {
        LyraMod mod = LyraMod.instance();
        if (mod == null) return;
        graphics.nextStratum();
        mod.drawOverScreen(graphics, (Screen) (Object) this, mouseX, mouseY);
    }
    //? else
    // Здесь рисование сдвинуто в угол окна; предмет на курсоре выше по z (232), подсказки ещё выше (400).
    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderLabels(Lnet/minecraft/client/gui/GuiGraphics;II)V"))
    private void __MOD_ID__$mini(__GRAPHICS__ graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        LyraMod mod = LyraMod.instance();
        if (mod == null) return;
        ContainerScreenAccessor window = (ContainerScreenAccessor) this;
        graphics.pose().pushPose();
        graphics.pose().translate(-window.__MOD_ID__$left(), -window.__MOD_ID__$top(), 150);
        mod.drawOverScreen(graphics, (Screen) (Object) this, mouseX, mouseY);
        graphics.pose().popPose();
    }
    //? end
}
