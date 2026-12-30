package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ShockPose;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

@Mixin(value = GeoModel.class, remap = false)
abstract class ShockGeoMixin {
    @Inject(method = "handleAnimations", at = @At("HEAD"))
    private void arcane$release(GeoAnimatable animatable, long instance, AnimationState<?> state, float partial, CallbackInfo ci) {
        ShockPose.release((GeoModel<?>) (Object) this);
    }

    @Inject(method = "handleAnimations", at = @At("RETURN"))
    private void arcane$convulse(GeoAnimatable animatable, long instance, AnimationState<?> state, float partial, CallbackInfo ci) {
        if (animatable instanceof LivingEntity entity) { ShockPose.apply(entity, (GeoModel<?>) (Object) this, partial); }
    }
}
