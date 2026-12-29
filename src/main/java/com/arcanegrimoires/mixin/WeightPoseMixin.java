package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.WeightPose;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.BreezeWindLayer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.MushroomCowMushroomLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class WeightPoseMixin {
    @Shadow protected EntityModel<?> model;

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private void arcane$crush(LivingEntity entity, float yaw, float partial, PoseStack stack, MultiBufferSource buffers,
                              int light, CallbackInfo ci) {
        WeightPose.apply(entity, model, stack, partial);
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void arcane$carry(RenderLayer<?, ?> layer, PoseStack stack, MultiBufferSource buffers, int light, Entity entity, float walk,
                              float strength, float partial, float age, float yaw, float pitch, Operation<Void> render) {
        var holder = layer instanceof CapeLayer || layer instanceof ElytraLayer || layer instanceof MushroomCowMushroomLayer || layer instanceof BreezeWindLayer ? "body"
                : layer instanceof CrossedArmsItemLayer ? "arms" : null;
        stack.pushPose();
        if (holder != null) { WeightPose.carry(stack, holder); }
        render.call(layer, stack, buffers, light, entity, walk, strength, partial, age, yaw, pitch);
        stack.popPose();
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN"))
    private void arcane$release(LivingEntity entity, float yaw, float partial, PoseStack stack, MultiBufferSource buffers,
                                int light, CallbackInfo ci) {
        WeightPose.restore();
    }
}
