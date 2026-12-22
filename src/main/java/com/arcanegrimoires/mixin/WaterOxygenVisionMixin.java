package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class WaterOxygenVisionMixin {
    @Inject(method="getWaterVision",at=@At("RETURN"),cancellable=true)
    private void arcane$clearOxygenVision(CallbackInfoReturnable<Float> cir){
        if(ArcaneScene.oxygenVision((LocalPlayer)(Object)this))cir.setReturnValue(1F);
    }
}
