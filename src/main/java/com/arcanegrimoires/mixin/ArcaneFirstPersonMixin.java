package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.ArcaneScene;
import com.arcanegrimoires.client.vfx.CrimsonScene;
import com.arcanegrimoires.boss.ExcaliburItem;
import com.arcanegrimoires.client.vfx.ExcaliburPose;
import com.arcanegrimoires.client.vfx.GrimoireCarryLayer;
import com.arcanegrimoires.client.vfx.TideHands;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class ArcaneFirstPersonMixin {
    @Shadow
    private void renderPlayerArm(PoseStack stack, MultiBufferSource buffers, int light, float equip, float swing, HumanoidArm arm) {
        throw new AssertionError();
    }

    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void arcane$showBothSolarHands(float partial, PoseStack stack, MultiBufferSource.BufferSource buffers,
                                          LocalPlayer player, int light, CallbackInfo ci) {
        if (com.arcanegrimoires.client.MalakorRenderer.inIntro() || com.arcanegrimoires.client.vfx.ScribeClashView.filming()) { ci.cancel(); return; }
        if (ArcaneScene.renderThornHands(player, stack, buffers, light, partial)) {
            buffers.endBatch();
            ci.cancel();
            return;
        }
        GrimoireCarryLayer.beginFirstPerson(player,stack,partial);
        if (com.arcanegrimoires.client.SpiritPat.hand(player, stack, buffers, light, partial)
                || !ExcaliburItem.isCharging(player) && TideHands.render(player, stack, buffers, light, partial)) {
            GrimoireCarryLayer.renderFirstPerson(player, stack, buffers, partial, light);
            buffers.endBatch();
            ci.cancel();
            return;
        }
        if (ExcaliburItem.isCharging(player) || !ArcaneScene.twoHandedCast(player, partial) || GrimoireCarryLayer.hasShield(player,false)
                || GrimoireCarryLayer.hasShield(player,true)) { return; }
        for (HumanoidArm arm : HumanoidArm.values()) {
            stack.pushPose();
            ArcaneScene.firstPersonHand(player, stack, partial, arm == HumanoidArm.RIGHT);
            renderPlayerArm(stack, buffers, light, 0, 0, arm);
            stack.popPose();
        }
        GrimoireCarryLayer.renderFirstPerson(player,stack,buffers,partial,light);
        buffers.endBatch();
        ci.cancel();
    }

    @Inject(method = "renderHandsWithItems", at = @At("TAIL"))
    private void arcane$drawGrimoireHands(float partial,PoseStack stack,MultiBufferSource.BufferSource buffers,
                                          LocalPlayer player,int light,CallbackInfo ci){
        if(!GrimoireCarryLayer.firstPersonActive())return;
        GrimoireCarryLayer.renderFirstPerson(player,stack,buffers,partial,light);
        buffers.endBatch();
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void arcane$poseHand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                 float swing, ItemStack item, float equip, PoseStack stack,
                                 MultiBufferSource buffers, int light, CallbackInfo ci) {
        stack.pushPose();
        if (hand == InteractionHand.MAIN_HAND && ExcaliburPose.firstPerson(player, stack, partial)) return;
        boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
        TideHands.comeBack(player, stack, partial);
        ArcaneScene.firstPersonHand(player, stack, partial, hand == InteractionHand.MAIN_HAND ? mainRight : !mainRight);
        if (hand == InteractionHand.MAIN_HAND) { com.arcanegrimoires.client.vfx.ImbueView.firstPerson(player, stack, buffers, light, !item.isEmpty(), mainRight, swing, equip, partial); }
    }

    /** The caster of Tormenta Apocalíptica is invisible, but the plasma that stands in for them has hands. */
    @ModifyExpressionValue(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;isInvisible()Z"))
    private boolean arcane$plasmaHands(boolean invisible, AbstractClientPlayer player, float partial) {
        return invisible && !CrimsonScene.plasma(player, partial);
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void arcane$restoreHand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
                                    float swing, ItemStack item, float equip, PoseStack stack,
                                    MultiBufferSource buffers, int light, CallbackInfo ci) {
        stack.popPose();
    }
}





