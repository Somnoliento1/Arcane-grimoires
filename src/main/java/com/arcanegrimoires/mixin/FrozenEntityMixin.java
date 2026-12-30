package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.Chronostasis;
import com.arcanegrimoires.magic.AbyssalVortex;
import com.arcanegrimoires.magic.GravityWell;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
abstract class FrozenEntityMixin {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void arcane$skipFrozenEntity(Entity entity, CallbackInfo ci) {
        if (entity instanceof Projectile projectile) {
            if (com.arcanegrimoires.magic.IceCrown.stop(projectile)) { ci.cancel(); return; }
            Chronostasis.launched(projectile);
            if (!SpellEffects.frozenBeforeAction(projectile) && com.arcanegrimoires.magic.MagneticField.hold(projectile)) { ci.cancel(); return; }
        }
        if (SpellEffects.frozenBeforeAction(entity) && !(entity instanceof ServerPlayer)) {
            if (entity.invulnerableTime > 0) { entity.invulnerableTime--; }
            ci.cancel();
        } else if (entity instanceof Projectile projectile && AbyssalVortex.captureBeforeTick(projectile)) {
            ci.cancel();
        } else if (entity instanceof Projectile projectile) {
            GravityWell.pull(projectile);
        }
    }

    @Inject(method = "tickPassenger", at = @At("HEAD"), cancellable = true)
    private void arcane$pauseChronostasisPassenger(Entity vehicle, Entity passenger, CallbackInfo ci) {
        if (SpellEffects.frozenBeforeAction(passenger)) { ci.cancel(); }
    }

    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void arcane$cancelFrozenMobShot(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Projectile projectile && projectile.getOwner() instanceof Mob owner
                && (SpellEffects.frozenBeforeAction(owner) || com.arcanegrimoires.magic.BubblePrison.suspended(owner))) {
            cir.setReturnValue(false);
        }
    }
}
