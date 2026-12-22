package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.ThornBeast;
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

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void arcane$whip(CallbackInfoReturnable<Boolean> callback) {
        if (player != null && ThornBeast.active(player) && ClientPlayNetworking.canSend(ArcaneNetwork.Action.ID)) {
            ClientPlayNetworking.send(new ArcaneNetwork.Action(ArcaneNetwork.THORN_LASH, ThornBeast.SLOT));
            callback.setReturnValue(false);
        }
    }
}
