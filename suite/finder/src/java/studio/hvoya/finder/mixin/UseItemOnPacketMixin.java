package studio.hvoya.finder.mixin;

import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.finder.Watcher;

/** Номер щелчка: по нему узнаём подтверждение сервера. Этот конструктор зовёт только клиент при отправке. */
@Mixin(ServerboundUseItemOnPacket.class)
public class UseItemOnPacketMixin {
    @Inject(method = "<init>(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;I)V",
            at = @At("RETURN"))
    private void hvoya$sent(InteractionHand hand, BlockHitResult hit, int sequence, CallbackInfo info) {
        Watcher.sent(sequence);
    }
}
