package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.SaberView;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While Saber gathers the light in Excalibur, the sky and what it lights grow dark, and the stars come out. */
@Mixin(ClientLevel.class)
abstract class SaberDuskMixin {
    @Inject(method = "getSkyDarken", at = @At("RETURN"), cancellable = true)
    private void arcane$takeDaylight(float partial, CallbackInfoReturnable<Float> light) {
        float dusk = SaberView.dusk(partial);
        if (dusk > 0) light.setReturnValue(light.getReturnValueF() * (1 - .68F * dusk));
    }

    @Inject(method = {"getSkyColor", "getCloudColor"}, at = @At("RETURN"), cancellable = true)
    private void arcane$takeSky(CallbackInfoReturnable<Vec3> color) {
        float dusk = SaberView.dusk(1);
        if (dusk > 0) color.setReturnValue(color.getReturnValue().multiply(1 - .88F * dusk, 1 - .86F * dusk, 1 - .72F * dusk));
    }

    @Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
    private void arcane$showStars(float partial, CallbackInfoReturnable<Float> light) {
        float dusk = SaberView.dusk(partial);
        if (dusk > 0) light.setReturnValue(Math.max(light.getReturnValueF(), .6F * dusk));
    }
}
