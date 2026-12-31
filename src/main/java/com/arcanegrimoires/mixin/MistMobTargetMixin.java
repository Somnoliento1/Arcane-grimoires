package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.MistCurtain;
import com.arcanegrimoires.magic.HallucinogenicSpores;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MistMobTargetMixin {
    @Inject(method="setTarget",at=@At("HEAD"),cancellable=true)
    private void arcane$preventMistTarget(LivingEntity target,CallbackInfo ci){
        Mob mob = (Mob)(Object)this;
        if (target != null && (mob instanceof net.minecraft.world.entity.animal.Bee
                && com.arcanegrimoires.magic.BookUtility.active(target,"thornwood") || MistCurtain.disorients(mob) || HallucinogenicSpores.rejects(mob, target) || com.arcanegrimoires.magic.Imbue.blind(mob, target))) ci.cancel();
    }
}
