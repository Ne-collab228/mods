package studio.hvoya.selftest.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import studio.hvoya.selftest.TextSpy;
//? if >=1.21.6
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? else
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? end

/** Запоминает, какие надписи рисовались: так тест читает HUD и сообщения над хотбаром. */
@Mixin(GuiGraphics.class)
public class TextSpyMixin {
    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)"
            //? if >=1.21.6
            + "V",
            //? else
            + "I",
            //? end
            at = @At("HEAD"))
    private void hvoyaSelftest$text(Font font, Component text, int x, int y, int color, boolean shadow,
            //? if >=1.21.6
            CallbackInfo info) {
            //? else
            CallbackInfoReturnable<Integer> info) {
            //? end
        //? if >=1.21.6
        var m = ((GuiGraphics) (Object) this).pose();
        TextSpy.saw(text, m.m00 * x + m.m10 * y + m.m20, m.m01 * x + m.m11 * y + m.m21, m.m00);
        //? else
        var m = ((GuiGraphics) (Object) this).pose().last().pose();
        TextSpy.saw(text, m.m00() * x + m.m30(), m.m11() * y + m.m31(), m.m00());
        //? end
    }
}
