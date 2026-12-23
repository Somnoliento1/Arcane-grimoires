package com.arcanegrimoires.mixin;

import com.arcanegrimoires.metallurgy.WyvernArmor;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class WyvernArmorMixin {
    // After vanilla armor, before Resistance and enchantments. A flaming projectile gets one reduction.
    @ModifyVariable(method = "getDamageAfterMagicAbsorb", at = @At("HEAD"), argsOnly = true)
    private float arcane$wyvernSet(float amount, DamageSource source, float original) {
        if (amount <= 0 || !WyvernArmor.complete((LivingEntity) (Object) this)) return amount;
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_PROJECTILE)) return amount * .80F;
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO)) return amount * .84F;
        return amount;
    }
}
