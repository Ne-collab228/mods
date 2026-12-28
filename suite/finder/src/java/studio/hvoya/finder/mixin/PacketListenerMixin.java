package studio.hvoya.finder.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.finder.Watcher;

/**
 * Что сервер уже отработал. Только TAIL: из сетевого потока метод выходит раньше, перекладывая пакет
 * в поток игры.
 */
@Mixin(ClientPacketListener.class)
public class PacketListenerMixin {
    @Inject(method = "handleBlockChangedAck", at = @At("TAIL"))
    private void hvoya$acked(ClientboundBlockChangedAckPacket packet, CallbackInfo info) {
        Watcher.acked(packet.sequence());
    }

    @Inject(method = "handleBlockUpdate", at = @At("TAIL"))
    private void hvoya$updated(ClientboundBlockUpdatePacket packet, CallbackInfo info) {
        Watcher.blockUpdated(packet.getPos());
    }
}
