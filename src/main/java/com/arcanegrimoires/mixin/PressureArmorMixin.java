package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.MagicRuntime;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class PressureArmorMixin {
    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float arcane$reduceProjectileDamage(float amount, DamageSource source, float original) {
        return MagicRuntime.adjustDamage((LivingEntity) (Object) this, source, amount);
    }

    @ModifyVariable(method = "knockback", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double arcane$resistKnockback(double strength) {
        return MagicRuntime.adjustKnockback((LivingEntity) (Object) this, strength);
    }
}
