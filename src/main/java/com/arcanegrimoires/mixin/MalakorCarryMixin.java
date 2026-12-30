package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.MalakorRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class MalakorCarryMixin {
    // The player's physical box stays at the wall, outside the final camera shot.
    @Inject(method="shouldRender",at=@At("HEAD"),cancellable=true)
    private void arcane$carryVisible(Entity entity,Frustum frustum,double x,double y,double z,CallbackInfoReturnable<Boolean> ci){
        if(MalakorRenderer.grabbing(entity)!=null) ci.setReturnValue(true);
    }
}
