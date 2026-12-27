package studio.hvoya.sorter.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.hvoya.sorter.Origin;

/** Только смотрит, что клиент шлёт серверу. Пакеты самого сервера (в одиночной игре) Origin не разбирает. */
@Mixin(Connection.class)
public class ConnectionMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void hvoyaSorter$sent(Packet<?> packet, CallbackInfo info) {
        Origin.sent(packet);
    }
}
