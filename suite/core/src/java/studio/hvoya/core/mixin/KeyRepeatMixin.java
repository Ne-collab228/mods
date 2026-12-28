package studio.hvoya.core.mixin;

// Окно не узнаёт, первое это нажатие или автоповтор: это видно только здесь.
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.core.Containers;

@Mixin(KeyboardHandler.class)
public abstract class KeyRepeatMixin {
    @Inject(method = "keyPress", at = @At("HEAD"))
    //? if >=1.21.9
    private void __MOD_ID__$action(long window, int action, net.minecraft.client.input.KeyEvent event, CallbackInfo ci) {
    //? else
    private void __MOD_ID__$action(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
    //? end
        Containers.keyAction(action);
    }
}
