package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.ThornBeast;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
abstract class ThornBeastArmorMixin {
    @Inject(method = "renderArmorPiece", at = @At("HEAD"), cancellable = true)
    private void arcane$hideBeastEquipment(PoseStack stack, MultiBufferSource buffers, LivingEntity entity,
                                           EquipmentSlot slot, int light, HumanoidModel<?> armor, CallbackInfo ci) {
        if (slot != EquipmentSlot.HEAD && entity instanceof Player player && ThornBeast.active(player)) ci.cancel();
        if (slot == EquipmentSlot.HEAD && com.arcanegrimoires.client.vfx.CollapseView.headless(entity)) { ci.cancel(); }
    }
}
