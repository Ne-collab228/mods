package studio.hvoya.finder.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.hvoya.finder.Watcher;

/** Подсматривает, по чему щёлкнул игрок: только так можно узнать, чей сундук открылся. */
@Mixin(MultiPlayerGameMode.class)
public class GameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void hvoya$useItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                 CallbackInfoReturnable<InteractionResult> info) {
        Watcher.clickBlock(player, hit);
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void hvoya$destroyBlock(BlockPos pos, CallbackInfoReturnable<Boolean> info) {
        Watcher.breakBlock(pos);
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void hvoya$useItem(CallbackInfoReturnable<InteractionResult> info) {
        Watcher.clickOther();
    }

    @Inject(method = "interact", at = @At("HEAD"))
    private void hvoya$interact(CallbackInfoReturnable<InteractionResult> info) {
        Watcher.clickEntity();
    }

    //? if <26.1
    @Inject(method = "interactAt", at = @At("HEAD"))
    private void hvoya$interactAt(CallbackInfoReturnable<InteractionResult> info) {
        Watcher.clickEntity();
    }
    //? end
}
