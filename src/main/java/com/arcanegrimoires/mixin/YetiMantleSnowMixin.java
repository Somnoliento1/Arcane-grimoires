package com.arcanegrimoires.mixin;

import com.arcanegrimoires.mob.YetiMantle;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PowderSnowBlock.class)
abstract class YetiMantleSnowMixin {
    @Inject(method = "canEntityWalkOnPowderSnow", at = @At("HEAD"), cancellable = true)
    private static void arcane$yetiMantle(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (entity instanceof LivingEntity living && YetiMantle.worn(living)) result.setReturnValue(true);
    }
}
