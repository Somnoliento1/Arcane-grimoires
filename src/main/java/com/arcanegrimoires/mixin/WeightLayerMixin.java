package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.WeightPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The clothes of strays, bogged and drowned and the wool of sheep are separate models that pose themselves again. */
@Mixin(RenderLayer.class)
abstract class WeightLayerMixin {
    @Inject(method = "coloredCutoutModelCopyLayerRender", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private static void arcane$crushClothes(EntityModel<?> body, EntityModel<?> clothes, ResourceLocation texture, PoseStack stack,
            MultiBufferSource buffers, int light, LivingEntity entity, float walk, float strength, float age, float yaw,
            float pitch, float partial, int color, CallbackInfo ci) {
        WeightPose.apply(entity, clothes, null, partial);
    }
}
