package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.GravityWell;
import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
abstract class ArcaneProjectileMixin {
    @Inject(method = "canHitEntity", at = @At("RETURN"), cancellable = true)
    private void arcane$filterRedirectedHit(Entity target, CallbackInfoReturnable<Boolean> cir) {
        Projectile projectile = (Projectile) (Object) this;
        if (cir.getReturnValue() && target instanceof LivingEntity living
                && projectile.getTags().contains(SpellEffects.REDIRECTED_PROJECTILE)
                && projectile.getOwner() instanceof ServerPlayer caster && !SpellEffects.validTarget(caster, living)) {
            cir.setReturnValue(false);
        }
        if (cir.getReturnValue() && GravityWell.spares(projectile, target)) { cir.setReturnValue(false); }
    }
}
