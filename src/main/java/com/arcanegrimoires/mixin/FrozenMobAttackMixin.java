package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class FrozenMobAttackMixin {
    @Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
    private void arcane$cancelFrozenMelee(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (SpellEffects.frozenBeforeAction((Mob) (Object) this)) { cir.setReturnValue(false); }
    }
}
