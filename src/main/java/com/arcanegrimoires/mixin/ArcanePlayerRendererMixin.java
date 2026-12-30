package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ProceduralPlayerPose;
import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.CrimsonScene;
import com.arcanegrimoires.client.vfx.GraniteLayer;
import com.arcanegrimoires.magic.ThornBeast;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class ArcanePlayerRendererMixin {
    @Inject(method="getRenderOffset(Lnet/minecraft/client/player/AbstractClientPlayer;F)Lnet/minecraft/world/phys/Vec3;",
            at=@At("RETURN"),cancellable=true)
    private void arcane$carry(AbstractClientPlayer player,float partial,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.phys.Vec3> ci){
        var offset=com.arcanegrimoires.client.MalakorRenderer.carryOffset(player,partial);
        if(offset!=net.minecraft.world.phys.Vec3.ZERO) ci.setReturnValue(ci.getReturnValue().add(offset));
    }
    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void arcane$hideThornPilotBody(AbstractClientPlayer player, CallbackInfo ci) {
        if (!ThornBeast.active(player)) return;
        var model = ((PlayerRenderer) (Object) this).getModel();
        model.body.visible = false;
        model.jacket.visible = false;
        model.rightArm.visible = false;
        model.leftArm.visible = false;
        model.rightSleeve.visible = false;
        model.leftSleeve.visible = false;
        model.rightLeg.visible = false;
        model.leftLeg.visible = false;
        model.rightPants.visible = false;
        model.leftPants.visible = false;
    }

    /** Seen through its own eyes, with the hands in front. */
    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void arcane$hideOwnHead(AbstractClientPlayer player, CallbackInfo ci) {
        if (!com.arcanegrimoires.client.vfx.CollapseView.headless(player)) { return; }
        var model = ((PlayerRenderer) (Object) this).getModel();
        model.head.visible = model.hat.visible = false;
    }

    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void arcane$hideThornPilotHands(PoseStack stack, MultiBufferSource buffers, int light,
                                           AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        if (ThornBeast.active(player)) ci.cancel();
    }

    // Vanilla only straightens the arm's pitch here, so the rest of the standing pose would twist the hand on screen.
    @WrapOperation(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/PlayerModel;setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V"))
    private void arcane$plainHand(PlayerModel<AbstractClientPlayer> model, LivingEntity player, float walk, float strength,
                                  float age, float yaw, float pitch, Operation<Void> setup) {
        ProceduralPlayerPose.firstPersonHand = true;
        try { setup.call(model, player, walk, strength, age, yaw, pitch); }
        finally { ProceduralPlayerPose.firstPersonHand = false; }
    }

    @Inject(method = "scale(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("TAIL"))
    private void arcane$widenBeast(AbstractClientPlayer player, PoseStack stack, float partial, CallbackInfo ci) {
        float width = ThornBeast.widthCorrection(player);
        if (width != 1) stack.scale(width, 1, width);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("TAIL"))
    private void arcane$root(AbstractClientPlayer player, PoseStack stack, float age, float yaw, float partial,
                             float scale, CallbackInfo ci) {
        ProceduralPlayerPose.root(player, stack, yaw, partial);
    }

    @Inject(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getSkin()Lnet/minecraft/client/resources/PlayerSkin;"))
    private void arcane$recordRightPalm(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                         ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        boolean right = arm == ((PlayerRenderer) (Object) this).getModel().rightArm;
        if (right) {
            ArcaneScene.captureFirstPersonLash(player, stack, arm);
        }
        if (right == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT)) {
            ArcaneScene.leviathanArmFoam(player, stack, arm, buffers, right, 0);
            com.arcanegrimoires.client.vfx.ImbueView.fist(player, stack, arm, buffers, right, light);
        }
    }

    @Inject(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getSkin()Lnet/minecraft/client/resources/PlayerSkin;"), cancellable = true)
    private void arcane$plasmaHand(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                   ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        if (CrimsonScene.plasmaHand(player, stack, buffers, arm)) { ci.cancel(); }
    }

    @Inject(method = "renderHand", at = @At("TAIL"))
    private void arcane$wearGranite(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                    ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        GraniteLayer.hand(player, stack, buffers, light, arm, arm == ((PlayerRenderer) (Object) this).getModel().rightArm);
    }
}


