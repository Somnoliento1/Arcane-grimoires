package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Slime;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Slime.class)
abstract class FrozenSlimeMixin {
    @Inject(method = "dealDamage", at = @At("HEAD"), cancellable = true)
    private void arcane$cancelFrozenContact(LivingEntity target, CallbackInfo ci) {
        if (SpellEffects.frozenBeforeAction((Slime) (Object) this)) { ci.cancel(); }
    }
}
