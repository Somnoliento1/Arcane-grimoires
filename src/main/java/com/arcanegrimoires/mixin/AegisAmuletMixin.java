package com.arcanegrimoires.mixin;

import com.arcanegrimoires.charm.Charms;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class AegisAmuletMixin {
    @ModifyReturnValue(method = "getDamageAfterMagicAbsorb", at = @At("RETURN"))
    private float arcane$aegis(float damage, DamageSource source, float original) {
        return Charms.shield((LivingEntity) (Object) this, source, damage);
    }
}
