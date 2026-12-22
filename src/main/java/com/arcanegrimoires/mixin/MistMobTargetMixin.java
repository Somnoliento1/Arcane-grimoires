package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.MistCurtain;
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
        if(target!=null&&MistCurtain.disorients((Mob)(Object)this))ci.cancel();
    }
}
