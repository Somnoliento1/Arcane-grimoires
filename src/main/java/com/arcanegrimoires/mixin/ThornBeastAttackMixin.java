package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.WinterView;
import com.arcanegrimoires.magic.ThornBeast;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class ThornBeastAttackMixin {
    @Shadow public LocalPlayer player;

    @Unique private boolean arcane$pillarPress;

    // Only startAttack consumes a charge. Do not mine the new pillar while holding attack.
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void arcane$holdPillar(boolean held, CallbackInfo callback) {
        if (!held) arcane$pillarPress = false;
        if (arcane$pillarPress) callback.cancel();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void arcane$whip(CallbackInfoReturnable<Boolean> callback) {
        arcane$pillarPress = player != null && WinterView.canRaisePillar(player)
                && ClientPlayNetworking.canSend(ArcaneNetwork.Action.ID);
        if (arcane$pillarPress) {
            ClientPlayNetworking.send(new ArcaneNetwork.Action(ArcaneNetwork.ICE_PILLAR, 4));
            callback.setReturnValue(false);
            return;
        }
        if (player != null && ThornBeast.active(player) && ClientPlayNetworking.canSend(ArcaneNetwork.Action.ID)) {
            ClientPlayNetworking.send(new ArcaneNetwork.Action(ArcaneNetwork.THORN_LASH, ThornBeast.SLOT));
            callback.setReturnValue(false);
        }
    }
}
