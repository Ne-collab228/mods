package studio.hvoya.lyra.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.lyra.LyraMod;

/** Щелчок по кнопкам мини-плеера раньше, чем его получит открытый экран. */
@Mixin(MouseHandler.class)
public abstract class MouseMixin {
    /** Биты кнопок, нажатие которых забрал плеер. */
    @Unique
    private int __MOD_ID__$swallowed;

    //? if >=1.21.11
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void __MOD_ID__$click(long window, net.minecraft.client.input.MouseButtonInfo info, int action, CallbackInfo ci) {
        //? if >=26.3
        int button = LyraMod.mouseButton(info.button());
        //? else
        int button = info.button();
        //? end
    //? else
    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void __MOD_ID__$click(long window, int button, int action, int modifiers, CallbackInfo ci) {
    //? end
        LyraMod mod = LyraMod.instance();
        if (mod == null || button < 0 || button > 30) return;
        int bit = 1 << button;
        if (action != 1) {
            // Нажатие забрали — отпускание тоже: инвентарь по нему выбрасывает предмет с курсора.
            if ((__MOD_ID__$swallowed & bit) != 0) ci.cancel();
            __MOD_ID__$swallowed &= ~bit;
            return;
        }
        __MOD_ID__$swallowed &= ~bit;
        Minecraft client = Minecraft.getInstance();
        MouseHandler mouse = (MouseHandler) (Object) this;
        double x = mouse.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double y = mouse.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        if (mod.mousePressed(x, y, button)) {
            __MOD_ID__$swallowed |= bit;
            ci.cancel();
        }
    }
}
