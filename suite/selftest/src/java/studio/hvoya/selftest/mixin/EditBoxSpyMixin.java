package studio.hvoya.selftest.mixin;

import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.selftest.TextSpy;

/** Что напечатали в поле: поле поиска в книге рецептов снаружи не достать. */
@Mixin(EditBox.class)
public class EditBoxSpyMixin {
    @Inject(method = "insertText", at = @At("TAIL"))
    private void hvoyaSelftest$typed(String text, CallbackInfo info) {
        TextSpy.typed = ((EditBox) (Object) this).getValue();
    }
}
