package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.BentLimb;
import com.arcanegrimoires.client.vfx.Skeleton;
import com.arcanegrimoires.client.vfx.WeightPose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

@Mixin(ModelPart.class)
abstract class BentLimbMixin implements BentLimb {
    @Shadow @Final private List<ModelPart.Cube> cubes;
    @Shadow @Final private Map<String, ModelPart> children;
    @Shadow public boolean visible;
    @Shadow public boolean skipDraw;
    @Shadow public abstract void translateAndRotate(PoseStack stack);
    @Unique private float arcane$angle;
    @Unique private float arcane$knee;
    @Unique private Skeleton arcane$skeleton;

    @Override public void arcane$bend(float angle, float knee) { arcane$angle = angle; arcane$knee = knee; }
    @Override public float arcane$angle() { return arcane$angle; }
    @Override public float arcane$knee() { return arcane$knee; }
    @Override public void arcane$fold(PoseStack stack) {
        if (arcane$angle == 0) return;
        stack.translate(0, arcane$knee / 16, 0);
        stack.mulPose(Axis.XP.rotation(arcane$angle));
        stack.translate(0, -arcane$knee / 16, 0);
    }

    @Override public float arcane$length() {
        float length = 0;
        for (var cube : cubes) length = Math.max(length, cube.maxY);
        return length;
    }

    @Override public Map<String, ModelPart> arcane$children() { return children; }
    @Override public Skeleton arcane$skeleton() { return arcane$skeleton; }
    @Override public void arcane$skeleton(Skeleton skeleton) { arcane$skeleton = skeleton; }

    /** Armor and clothes copy the pose of the body part they cover. */
    @Inject(method = "copyFrom", at = @At("TAIL"))
    private void arcane$copyBend(ModelPart part, CallbackInfo ci) {
        var other = BentLimb.of(part);
        arcane$bend(other.arcane$angle(), other.arcane$knee());
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            at = @At("HEAD"), cancellable = true)
    private void arcane$drawBent(PoseStack stack, VertexConsumer vertices, int light, int overlay, int color, CallbackInfo ci) {
        WeightPose.dress(arcane$skeleton);
        if (arcane$angle == 0 || !visible) return;
        stack.pushPose();
        translateAndRotate(stack);
        if (!skipDraw) BentLimb.draw(cubes, arcane$angle, arcane$knee, stack.last(), vertices, light, overlay, color);
        for (var child : children.values()) child.render(stack, vertices, light, overlay, color);
        stack.popPose();
        ci.cancel();
    }
}
