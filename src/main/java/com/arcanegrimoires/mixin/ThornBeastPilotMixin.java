package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.CollapseView;
import com.arcanegrimoires.magic.ThornBeast;
import com.arcanegrimoires.client.vfx.IronwoodLayer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class ThornBeastPilotMixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void arcane$pilotSkin(EntityModel<?> model, PoseStack stack, VertexConsumer vertices,
                                  int light, int overlay, int color, Operation<Void> render, LivingEntity entity,
                                  float yaw, float partial) {
        if (entity instanceof AbstractClientPlayer player && model instanceof PlayerModel<?> parent && ThornBeast.active(player)) {
            stack.pushPose();
            try {
                ArcaneScene.positionThornPilot(player, parent, stack, partial);
                render.call(model, stack, vertices, light, overlay, color);
            } finally {
                stack.popPose();
            }
        } else {
            render.call(model, stack, vertices, light, overlay, color);
        }
    }

    @WrapOperation(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void arcane$pilotEquipment(RenderLayer<?, ?> layer, PoseStack stack, MultiBufferSource buffers, int light,
                                       Entity entity, float walk, float weight, float partial, float age, float yaw,
                                       float pitch, Operation<Void> render) {
        if ((layer instanceof CapeLayer || layer instanceof HumanoidArmorLayer<?, ?, ?>)
                && entity instanceof AbstractClientPlayer wearer && IronwoodLayer.active(wearer)) return;
        if (layer instanceof CustomHeadLayer<?, ?> && CollapseView.headless(entity) || layer instanceof ItemInHandLayer<?, ?> && CollapseView.busy(entity)) { return; }
        if (!(entity instanceof AbstractClientPlayer player) || !(layer.getParentModel() instanceof PlayerModel<?> parent)
                || !ThornBeast.active(player)) {
            render.call(layer, stack, buffers, light, entity, walk, weight, partial, age, yaw, pitch);
            return;
        }
        if (layer instanceof CapeLayer || layer instanceof ElytraLayer<?, ?> || layer instanceof ItemInHandLayer<?, ?>) return;
        if (!(layer instanceof HumanoidArmorLayer<?, ?, ?> || layer instanceof CustomHeadLayer<?, ?>)) {
            render.call(layer, stack, buffers, light, entity, walk, weight, partial, age, yaw, pitch);
            return;
        }
        stack.pushPose();
        try {
            ArcaneScene.positionThornPilot(player, parent, stack, partial);
            render.call(layer, stack, buffers, light, entity, walk, weight, partial, age, yaw, pitch);
        } finally {
            stack.popPose();
        }
    }
}
