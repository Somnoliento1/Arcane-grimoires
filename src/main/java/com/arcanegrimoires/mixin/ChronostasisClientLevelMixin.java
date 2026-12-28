package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ChronostasisClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ChronostasisClientLevelMixin {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void arcane$holdEntity(Entity entity, CallbackInfo ci) {
        if (com.arcanegrimoires.client.vfx.WinterView.holdShot(entity)
                || !(entity instanceof LocalPlayer) && ChronostasisClient.frozen(entity)) { ci.cancel(); }
    }

    @Inject(method = "tickPassenger", at = @At("HEAD"), cancellable = true)
    private void arcane$holdPassenger(Entity vehicle, Entity passenger, CallbackInfo ci) {
        if (!(passenger instanceof LocalPlayer) && ChronostasisClient.frozen(passenger)) { ci.cancel(); }
    }
}
