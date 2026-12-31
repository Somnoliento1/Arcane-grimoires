package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.BookUtility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerPlayer.class)
abstract class UtilityPlayerMixin {
    @ModifyArg(method="checkMovementStatistics",at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"),index=0)
    private float arcane$normalEffort(float amount) {
        var player=(ServerPlayer)(Object)this;
        return player.onGround() && !player.isInWater() && BookUtility.active(player,"crimson_lightning")
                ? amount/1.2F : amount;
    }
}
