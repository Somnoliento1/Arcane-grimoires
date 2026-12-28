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
    @org.spongepowered.asm.mixin.injection.Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void arcane$breath(DamageSource source, float amount,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if ((source.is(DamageTypes.DRAGON_BREATH) || source.is(DamageTypes.INDIRECT_MAGIC)
                && (source.getDirectEntity() instanceof com.arcanegrimoires.experimental.WyvernEntity
                    || source.getDirectEntity() instanceof net.minecraft.world.entity.AreaEffectCloud
                    && source.getEntity() instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon))
                && WyvernArmor.tempered((LivingEntity)(Object)this)) ci.setReturnValue(false);
    }

    // After vanilla armor, before Resistance and enchantments. A flaming projectile gets one reduction.
    @ModifyVariable(method = "getDamageAfterMagicAbsorb", at = @At("HEAD"), argsOnly = true)
    private float arcane$wyvernSet(float amount, DamageSource source, float original) {
        if (amount <= 0 || !WyvernArmor.complete((LivingEntity) (Object) this)) return amount;
        boolean tempered = WyvernArmor.tempered((LivingEntity)(Object)this);
        if (source.is(DamageTypeTags.IS_FIRE)) return amount * (tempered ? .65F : .80F);
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return amount * (tempered ? .70F : .80F);
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
                || source.is(DamageTypeTags.WITCH_RESISTANT_TO)) return amount * (tempered ? .60F : .84F);
        return amount;
    }
}
