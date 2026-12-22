package com.arcanegrimoires.boss;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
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
        if (length < .1) return end;
        for (double distance = 0; distance <= length; distance += 3.5) {
            Vec3 point = from.add(aim.scale(distance));
            level.sendParticles(ParticleTypes.GLOW, point.x, point.y, point.z, 4, .68, .53, .68, .10);
            level.sendParticles(ParticleTypes.FLAME, point.x, point.y, point.z, 3, .45, .37, .45, .08);
            level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z, 3, .68, .53, .68, .12);
        }
        return end;
    }

    static AABB bounds(Vec3 from, Vec3 end) {
        return new AABB(from, end).inflate(RADIUS);
    }

    static boolean reaches(LivingEntity caster, LivingEntity target, Vec3 from, Vec3 end) {
        AABB hitbox = target.getBoundingBox().inflate(RADIUS);
        return (hitbox.contains(from) || hitbox.clip(from, end).isPresent()) && caster.hasLineOfSight(target);
    }
}
