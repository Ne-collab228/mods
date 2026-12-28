package studio.hvoya.sorter.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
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
        Origin.block(player, hand, hit);
    }

    // Цель сущности берём из прицела, а рука нужна, чтобы отличить вторую руку от нового щелчка.
    // С 26.1 остался один interact, и он принимает место попадания.
    //? if >=26.1
    @Inject(method = "interact", at = @At("HEAD"))
    private void hvoyaSorter$entity(Player player, Entity target, EntityHitResult hit, InteractionHand hand,
            CallbackInfoReturnable<?> info) {
        Origin.entity(hand, false);
    }
    //? else
    @Inject(method = "interact", at = @At("HEAD"))
    private void hvoyaSorter$entity(Player player, Entity target, InteractionHand hand,
            CallbackInfoReturnable<?> info) {
        Origin.entity(hand, false);
    }

    @Inject(method = "interactAt", at = @At("HEAD"))
    private void hvoyaSorter$entityAt(Player player, Entity target, EntityHitResult hit, InteractionHand hand,
            CallbackInfoReturnable<?> info) {
        Origin.entity(hand, true);
    }
    //? end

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
