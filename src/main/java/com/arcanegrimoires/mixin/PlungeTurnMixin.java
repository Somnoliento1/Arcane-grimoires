package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.CollapseView;
import com.arcanegrimoires.client.vfx.ImbueView;
import com.arcanegrimoires.client.vfx.PlungeView;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Whoever falls against a wall has the wall as its ground, and whoever is driven into the ground is lower than it says, whatever draws it. */
@Mixin(EntityRenderDispatcher.class)
abstract class PlungeTurnMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void arcane$turn(EntityRenderer<Entity> renderer, Entity entity, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light, Operation<Void> render) {
        if (ImbueView.inside(entity) || CollapseView.inside(entity)) { return; }
        stack.pushPose();
        boolean turned = CollapseView.turn(entity, stack, partial) || PlungeView.turn(entity, stack, partial) || ImbueView.move(entity, stack, partial);
        var dying = turned && entity instanceof LivingEntity living && living.deathTime > 0 ? living : null;
        int death = dying == null ? 0 : dying.deathTime;
        if (dying != null) {
            // It is already lying down, so it only turns red.
            dying.deathTime = 0;
            dying.hurtTime = Math.max(1, dying.hurtTime);
        }
        render.call(renderer, entity, yaw, partial, stack, buffers, light);
        if (dying != null) { dying.deathTime = death; }
        stack.popPose();
    }

    /** The shadow stays under the place where the game believes that the entity is. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;getShadowRadius(Lnet/minecraft/world/entity/Entity;)F"))
    private float arcane$shadow(EntityRenderer<Entity> renderer, Entity entity, Operation<Float> radius) {
        return ImbueView.away(entity) || CollapseView.away(entity) ? 0 : radius.call(renderer, entity);
    }
}
