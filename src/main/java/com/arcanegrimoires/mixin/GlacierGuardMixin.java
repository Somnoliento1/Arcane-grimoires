package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.GlacierGuard;
import net.minecraft.world.entity.animal.SnowGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SnowGolem.class)
abstract class GlacierGuardMixin {
    // Keep normal movement and AI, but skip biome melting and permanent snow trails on summons only.
    @Inject(method="aiStep",at=@At(value="FIELD",target="Lnet/minecraft/world/level/Level;isClientSide:Z",ordinal=0),cancellable=true)
    private void arcane$temporaryGuardian(CallbackInfo ci) {
        if ((Object)this instanceof GlacierGuard) ci.cancel();
    }
}
