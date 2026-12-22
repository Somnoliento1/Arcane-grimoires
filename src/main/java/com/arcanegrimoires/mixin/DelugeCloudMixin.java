package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The elevated shot must not be occluded by the vanilla opaque cloud layer. */
@Mixin(LevelRenderer.class)
abstract class DelugeCloudMixin {
    @Inject(method="renderClouds",at=@At("HEAD"),cancellable=true)
    private void arcane$clearCinematicCloudView(CallbackInfo ci){
        if(ArcaneScene.hideDelugeCinemaClouds())ci.cancel();
    }
}
