package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.TemporalLoop;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class TemporalChainDespawnMixin {
    @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
    private void arcane$keepTemporallyAnchoredMob(CallbackInfo ci) {
        if (TemporalLoop.preventsDespawn((Mob)(Object)this)) ci.cancel();
    }
}
