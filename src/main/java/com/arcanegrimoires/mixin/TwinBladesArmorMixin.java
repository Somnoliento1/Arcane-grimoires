package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.MagicRuntime;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class TwinBladesArmorMixin {
    @WrapOperation(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/CombatRules;getDamageAfterAbsorb(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F"))
    private float arcane$pierceArmor(LivingEntity entity, float amount, DamageSource source, float armor, float toughness,
                                     Operation<Float> absorb) {
        return absorb.call(entity, amount, source, MagicRuntime.effectiveArmor(source, armor), toughness);
    }
}
