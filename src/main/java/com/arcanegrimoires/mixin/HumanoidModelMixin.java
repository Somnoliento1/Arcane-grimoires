package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.BentLimb;
import com.arcanegrimoires.client.vfx.ProceduralPlayerPose;
import com.arcanegrimoires.client.vfx.ExcaliburPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void arcane$resetPose(LivingEntity entity, float walk, float strength, float age, float yaw, float pitch,
                                  CallbackInfo ci) {
        if ((Object) this instanceof PlayerModel<?> model && entity instanceof Player) {
            model.head.resetPose();
            model.body.resetPose();
            model.rightArm.resetPose();
            model.leftArm.resetPose();
            model.rightLeg.resetPose();
            model.leftLeg.resetPose();
            BentLimb.of(model.rightLeg).arcane$bend(0, 0);
            BentLimb.of(model.leftLeg).arcane$bend(0, 0);
            BentLimb.of(model.rightArm).arcane$bend(0, 0);
            BentLimb.of(model.leftArm).arcane$bend(0, 0);
        }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void arcane$animate(LivingEntity entity, float walk, float strength, float age, float yaw, float pitch,
                                CallbackInfo ci) {
        if ((Object) this instanceof PlayerModel<?> model && entity instanceof Player player) {
            float partial = Mth.clamp(age - entity.tickCount, 0, 1);
            ProceduralPlayerPose.apply(model, player, walk, strength, partial);
            com.arcanegrimoires.client.vfx.CasterGesture.pose(model, player, partial);
            ProceduralPlayerPose.stand(model, player, partial);
            com.arcanegrimoires.client.vfx.SteelScene.aimArm(model, player, partial);
            ExcaliburPose.aim(model, player, partial);
            com.arcanegrimoires.client.MalakorRenderer.impactPose(model, player, partial);
            if (!ProceduralPlayerPose.firstPersonHand) com.arcanegrimoires.client.SpiritPat.pose(model, player, partial);
            model.hat.copyFrom(model.head);
        }
    }
}
