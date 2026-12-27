package studio.hvoya.sorter.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.hvoya.sorter.Origin;

/** Только запоминает, по чему щёлкнул игрок; саму игру не меняет. */
@Mixin(MultiPlayerGameMode.class)
public class GameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void hvoyaSorter$block(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
            CallbackInfoReturnable<?> info) {
        Origin.block(player, hit);
    }

    // interactAt есть не во всех версиях, а цель сущности берём из прицела: так подходят любые аргументы.
    @Inject(method = {"interact", "interactAt"}, at = @At("HEAD"))
    private void hvoyaSorter$entity(CallbackInfoReturnable<?> info) {
        Origin.entity();
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void hvoyaSorter$item(CallbackInfoReturnable<?> info) {
        Origin.GATE.other();
    }

    @Inject(method = "attack", at = @At("HEAD"))
    private void hvoyaSorter$attack(CallbackInfo info) {
        Origin.GATE.other();
    }

    @Inject(method = "startDestroyBlock", at = @At("HEAD"))
    private void hvoyaSorter$dig(CallbackInfoReturnable<?> info) {
        Origin.GATE.other();
    }
}
