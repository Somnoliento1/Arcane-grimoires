package com.arcanegrimoires.mixin;

import com.arcanegrimoires.boss.ExcaliburItem;
import com.arcanegrimoires.client.vfx.ExcaliburWielder;
import com.arcanegrimoires.client.vfx.WeightPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class BentElbowMixin<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    private BentElbowMixin(RenderLayerParent<T, M> parent) { super(parent); }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void arcane$followElbow(LivingEntity entity, ItemStack item, ItemDisplayContext context, HumanoidArm arm, PoseStack stack,
                                    MultiBufferSource buffers, int light, CallbackInfo ci) {
        WeightPose.grasp(stack, getParentModel(), arm);
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void arcane$raiseExcalibur(LivingEntity entity, ItemStack item, ItemDisplayContext context, HumanoidArm arm, PoseStack stack,
                                       MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (item.getItem() instanceof ExcaliburItem) ExcaliburWielder.grip(entity, arm, stack);
    }
}
