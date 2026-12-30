package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.SaberView;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The horizon goes dark with the sky of {@link SaberDuskMixin}. */
@Mixin(FogRenderer.class)
abstract class SaberDuskFogMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void arcane$takeHorizon(Camera camera, float partial, ClientLevel level, int distance, float darken, CallbackInfo ci) {
        float dusk = SaberView.dusk(partial);
        if (dusk <= 0) return;
        fogRed *= 1 - .84F * dusk;
        fogGreen *= 1 - .82F * dusk;
        fogBlue *= 1 - .68F * dusk;
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0);
    }
}
