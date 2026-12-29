package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class SceneLensMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void arcane$keepLensClear(Entity body, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (ArcaneScene.coversLens(body, x, y, z)) { cir.setReturnValue(false); }
    }
}
