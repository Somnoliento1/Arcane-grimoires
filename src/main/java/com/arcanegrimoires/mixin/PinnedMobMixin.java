package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.MagicRuntime;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class PinnedMobMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void arcane$pausePinnedMob(CallbackInfo ci) {
        if (MagicRuntime.actionsBlocked((Mob) (Object) this)) {
            ci.cancel();
        }
    }
}
