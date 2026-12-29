package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.WeightPose;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.SquidRenderer;
import net.minecraft.world.entity.animal.Squid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Under the weight a squid lies on the ground instead of turning with the way it swims. */
@Mixin(SquidRenderer.class)
abstract class WeightSquidMixin {
    @ModifyExpressionValue(method = "setupRotations(Lnet/minecraft/world/entity/animal/Squid;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"))
    private float arcane$levelOut(float turn, @Local(argsOnly = true) Squid squid, @Local(argsOnly = true, ordinal = 2) float partial) {
        return turn * (1 - WeightPose.grip(squid, partial));
    }
}
