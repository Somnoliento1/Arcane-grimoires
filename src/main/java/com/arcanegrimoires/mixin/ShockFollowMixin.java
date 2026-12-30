package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ShockPose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AgeableListModel.class, HierarchicalModel.class})
abstract class ShockFollowMixin {
    @Inject(method = "renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", at = @At("HEAD"))
    private void arcane$follow(PoseStack stack, VertexConsumer consumer, int light, int overlay, int color, CallbackInfo ci) {
        ShockPose.follow((EntityModel<?>) (Object) this);
    }
}
