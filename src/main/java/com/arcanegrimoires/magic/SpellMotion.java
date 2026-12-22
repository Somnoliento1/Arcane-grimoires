package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import java.util.List;

final class SpellMotion {
    private SpellMotion() {}

    static void boost(Cast c, String effect, int ticks, double amount, List<Holder<Attribute>> attributes) {
        ResourceLocation id = ArcaneGrimoires.id(effect);
        for (var key : attributes) {
            var instance = c.player.getAttribute(key);
            if (instance != null) {
                instance.removeModifier(id);
                instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        MagicRuntime.schedule(c.player, ticks, age -> true, () -> {
            for (var key : attributes) {
                var instance = c.player.getAttribute(key);
                if (instance != null) { instance.removeModifier(id); }
            }
        });
    }

    static void lock(Cast c, LivingEntity target, int ticks, double lift) {
        MagicRuntime.pin(c.player, target, ticks);
        Vec3 start = target.position();
        MagicRuntime.schedule(c.player, ticks, age -> {
            if (!c.enemy(target) || target.level() != c.level) { return false; }
            double rise = lift * Math.min(1, (age + 1) / 16.0);
            Vec3 at = start.add(0, rise, 0);
            if (c.canPlace(target, at)) {
                if (target instanceof ServerPlayer player && target.position().distanceToSqr(at) > 1e-5) {
                    player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot(),
                            java.util.Set.of(net.minecraft.world.entity.RelativeMovement.X_ROT,
                                    net.minecraft.world.entity.RelativeMovement.Y_ROT));
                } else if (!(target instanceof ServerPlayer)) {
                    target.setPos(at);
                }
                target.setDeltaMovement(Vec3.ZERO);
                target.resetFallDistance();
            }
            return true;
        }, () -> {
            if (lift > 0 && target.level() == c.level && target.isAlive() && !target.onGround()) {
                c.move(target, new Vec3(0, -0.12, 0));
            }
        });
    }

    static void reflect(Cast c, Projectile missile, Vec3 toward, double minSpeed) {
        Vec3 dir = toward.normalize();
        if (dir.lengthSqr() < 1e-5) { dir = c.forward; }
        double speed = Math.max(minSpeed, missile.getDeltaMovement().length());
        missile.setOwner(c.player);
        missile.addTag(SpellEffects.REDIRECTED_PROJECTILE);
        c.move(missile, dir.scale(speed));
    }

    static void teleport(Entity entity, Vec3 at) {
        entity.teleportTo(at.x, at.y, at.z);
        entity.resetFallDistance();
    }

    static boolean hasGround(Cast c, Vec3 point) {
        return c.level.getBlockState(net.minecraft.core.BlockPos.containing(point.add(0, -0.18, 0)))
                .isFaceSturdy(c.level, net.minecraft.core.BlockPos.containing(point.add(0, -0.18, 0)),
                        net.minecraft.core.Direction.UP);
    }
}
