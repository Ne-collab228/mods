package studio.hvoya.hud.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.hvoya.hud.Harvest;

@Mixin(BlockItem.class)
public class BlockItemMixin {
    // Поставленные игроком тыквы и арбузы не должны считаться урожаем.
    @Inject(method = "place", at = @At("RETURN"))
    private void hvoyaHud$placed(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        // В одиночной игре метод зовёт ещё и встроенный сервер.
        if (context.getLevel().isClientSide() && cir.getReturnValue().consumesAction()) {
            Harvest.placed(context.getLevel(), context.getClickedPos());
        }
    }
}
