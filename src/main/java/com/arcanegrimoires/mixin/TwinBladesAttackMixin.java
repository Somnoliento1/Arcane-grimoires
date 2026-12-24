package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.SteelScene;
import com.arcanegrimoires.magic.ThornBeast;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Announces each attack before it is sent, so the twin swords answer every click once, whether it hits or not. */
@Mixin(Minecraft.class)
abstract class TwinBladesAttackMixin {
    @Shadow public LocalPlayer player;
    @Shadow public HitResult hitResult;
    @Shadow protected int missTime;

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void arcane$sweep(CallbackInfoReturnable<Boolean> callback) {
        if (player == null || missTime > 0 || hitResult == null || hitResult.getType() == HitResult.Type.BLOCK
                || player.isHandsBusy() || ThornBeast.active(player) || !ClientPlayNetworking.canSend(ArcaneNetwork.Action.ID)) { return; }
        if (SteelScene.predictSwing(player)) {
            ClientPlayNetworking.send(new ArcaneNetwork.Action(ArcaneNetwork.TWIN_SWING, 0));
        }
    }
}
