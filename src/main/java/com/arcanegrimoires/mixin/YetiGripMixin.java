package com.arcanegrimoires.mixin;

import com.arcanegrimoires.mob.HornedYetiEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sneaking does not free a player from the yeti's hand. */
@Mixin(Player.class)
abstract class YetiGripMixin {
    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void arcane$held(CallbackInfoReturnable<Boolean> callback) {
        if (((Player) (Object) this).getVehicle() instanceof HornedYetiEntity) callback.setReturnValue(false);
    }
}
