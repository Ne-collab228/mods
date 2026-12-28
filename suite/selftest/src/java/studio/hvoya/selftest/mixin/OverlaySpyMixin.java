//? if forge
package studio.hvoya.selftest.mixin;

// Forge 1.20.1 рисует строку над хотбаром не тем drawString, что ловит TextSpyMixin: берём её при постановке.
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.selftest.TextSpy;

@Mixin(Gui.class)
public class OverlaySpyMixin {
    @Inject(method = "setOverlayMessage", at = @At("HEAD"))
    private void hvoyaSelftest$said(Component text, boolean animate, CallbackInfo info) {
        TextSpy.said(text);
    }
}
//? end
