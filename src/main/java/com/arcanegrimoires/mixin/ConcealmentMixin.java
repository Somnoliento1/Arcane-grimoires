package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.MistCurtain;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TargetingConditions.class)
abstract class ConcealmentMixin {
    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void arcane$hideFromMonsters(LivingEntity seeker, LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (seeker instanceof net.minecraft.world.entity.Mob mob
                && (SpellEffects.has(target, SpellEffects.Mark.CONCEALED)
                        || SpellEffects.has(seeker, SpellEffects.Mark.DAZED)||MistCurtain.disorients(mob))) {
            cir.setReturnValue(false);
        }
    }
}
