package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.magic.Chronostasis;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
abstract class MagmaStunMovementMixin {
    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3 arcane$stopMagmaStunnedMovement(Vec3 motion) {
        Entity entity = (Entity) (Object) this;
        if (com.arcanegrimoires.magic.BubblePrison.suspended(entity) || com.arcanegrimoires.magic.RaisedGround.holds(entity) || com.arcanegrimoires.magic.Plunge.holds(entity) || com.arcanegrimoires.magic.GravityCollapse.holds(entity) || SpellEffects.has(entity, SpellEffects.Mark.ROOT_GRIP)) {
            entity.setDeltaMovement(Vec3.ZERO);
            return Vec3.ZERO;
        }
        if (Chronostasis.remaining(entity) > 0) { return Vec3.ZERO; }
        if (SpellEffects.remainingWard(entity, SpellEffects.Ward.STASIS) > 0) {
            entity.setDeltaMovement(Vec3.ZERO);
            return Vec3.ZERO;
        }
        if (!SpellEffects.has(entity, SpellEffects.Mark.MAGMA_STUN) && !SpellEffects.has(entity, SpellEffects.Mark.NETTED)) { return motion; }
        entity.setDeltaMovement(0, Math.min(0, entity.getDeltaMovement().y), 0);
        return new Vec3(0, Math.min(0, motion.y), 0);
    }
}
