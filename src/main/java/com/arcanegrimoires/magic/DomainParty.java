package com.arcanegrimoires.magic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;

public final class DomainParty {
    private DomainParty() {}

    public static boolean teammates(Entity target, Entity other) {
        return target instanceof ServerPlayer && other instanceof Player && target != other
                && target.level()==other.level() && MalakorDomain.inVoid(target.level());
    }

    // Resolve the attacking player before damage, potion application or explosion knockback.
    public static boolean friendly(Entity target, Entity source) {
        if (!(target instanceof ServerPlayer victim) || !MalakorDomain.inVoid(target.level())) return false;
        for (int depth=0; source!=null && depth<5; depth++) {
            if (source instanceof Player) return !victim.getUUID().equals(source.getUUID());
            if (source instanceof BoundSpirit spirit) return spirit.ownerId()!=victim.getId();
            if (source instanceof ShadowEcho echo) return !echo.ownedBy(victim);
            if (source instanceof LivingEntity && SpellEffects.otherSummon(victim,source)) return true;
            if (source instanceof TraceableEntity shot) source=shot.getOwner();
            else if (source instanceof OwnableEntity pet) source=pet.getOwner();
            else break;
        }
        return false;
    }
}
