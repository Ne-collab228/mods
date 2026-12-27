package studio.hvoya.sorter.mixin;

import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.sorter.Origin;

/** Открыли чат: следующее окно может быть меню по команде. */
@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @Inject(method = "init", at = @At("HEAD"))
    private void hvoyaSorter$chat(CallbackInfo info) {
        Origin.GATE.other();
    }
}
