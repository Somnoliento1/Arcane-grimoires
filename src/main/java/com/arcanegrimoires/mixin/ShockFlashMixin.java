package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

@Mixin(value = GeoEntityRenderer.class, remap = false)
abstract class ShockFlashMixin {
    @ModifyReturnValue(method = "getPackedOverlay", at = @At("RETURN"))
    private int arcane$breathe(int overlay, Entity entity, float white, float partial) {
        return entity instanceof LivingEntity living && ArcaneScene.recovers(living) ? OverlayTexture.pack(OverlayTexture.u(white), false) : overlay;
    }
}
