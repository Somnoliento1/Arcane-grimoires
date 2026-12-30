package com.arcanegrimoires.boss;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ExcaliburBeam {
    static final double RANGE = 28;
    static final double RADIUS = 2.25;
    static final float FULL_DAMAGE = 32;

    private ExcaliburBeam() {}

    static Vec3 release(ServerLevel level, LivingEntity caster, ArcaneVisuals.SaberEffect effect, Vec3 from, Vec3 aim) {
        Vec3 end = level.clip(new ClipContext(from, from.add(aim.scale(RANGE)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getLocation();
        double length = from.distanceTo(end);
        ArcaneVisuals.saber(caster, effect, from, aim, length);
        caster.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 2.2F, 1.18F);
        caster.playSound(SoundEvents.GENERIC_EXPLODE.value(), 2.5F, .66F);
        return end;
    }

    static AABB bounds(Vec3 from, Vec3 end) {
        return new AABB(from, end).inflate(RADIUS);
    }

    static boolean reaches(LivingEntity caster, LivingEntity target, Vec3 from, Vec3 end) {
        // The light is round: what it burns is as near to its middle as what is seen.
        Vec3 way = end.subtract(from);
        double along = Mth.clamp(target.getBoundingBox().getCenter().subtract(from).dot(way) / Math.max(1.0E-6, way.lengthSqr()), 0, 1);
        return target.getBoundingBox().distanceToSqr(from.add(way.scale(along))) <= RADIUS * RADIUS && caster.hasLineOfSight(target);
    }
}
