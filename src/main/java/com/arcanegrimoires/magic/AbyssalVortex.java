package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class AbyssalVortex {
    public static final int OPEN_TICKS = 8, IMPLODE_TICK = 60, DURATION = 70;
    public static final double REACH = 24, RADIUS = 9, HEIGHT = 17, IMPLOSION_RADIUS = 5;
    private static final Map<ServerLevel, List<AbyssalVortex>> ACTIVE = new IdentityHashMap<>();

    private record Captured(Vec3 velocity, boolean noGravity) {}

    private final Cast cast;
    private final Vec3 center;
    private final AABB bounds;
    private final long start;
    private final Map<Projectile, Captured> captured = new IdentityHashMap<>();
    private int age;

    private AbyssalVortex(Cast cast, Vec3 center) {
        this.cast = cast;
        this.center = center;
        start = cast.level.getGameTime();
        bounds = new AABB(center.x - RADIUS, center.y - .5, center.z - RADIUS,
                center.x + RADIUS, center.y + HEIGHT, center.z + RADIUS);
    }

    static void cast(Cast cast) {
        var ground = findGround(cast);
        if (ground.getType() != HitResult.Type.BLOCK || ground.getDirection() != Direction.UP) {
            cast.fail("Apuntá a una superficie para invocar Vorágine Abisal.");
            return;
        }
        var vortex = new AbyssalVortex(cast, ground.getLocation().add(0, .035, 0));
        cast.focusVisual(vortex.center);
        ACTIVE.computeIfAbsent(cast.level, ignored -> new ArrayList<>()).add(vortex);
        cast.sound(SoundEvents.CONDUIT_ACTIVATE, vortex.center, 1.4F, .79F);
        vortex.sync(0);
        cast.schedule(DURATION, vortex::tick, vortex::finish, false);
    }

    private static BlockHitResult findGround(Cast cast) {
        if (cast.player == null) {
            LivingEntity target = cast.target(REACH);
            if (target != null) {
                Vec3 feet = target.position();
                return cast.level.clip(new ClipContext(feet.add(0, .3, 0), feet.add(0, -REACH, 0),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.caster));
            }
        }
        var aim = cast.level.clip(new ClipContext(cast.eye, cast.eye.add(cast.look.scale(REACH)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.caster));
        if (aim.getType() == HitResult.Type.BLOCK && aim.getDirection() == Direction.UP) { return aim; }
        Vec3 point = aim.getLocation();
        if (aim.getType() == HitResult.Type.BLOCK) {
            point = point.add(Vec3.atLowerCornerOf(aim.getDirection().getNormal()).scale(.035));
        }
        return cast.level.clip(new ClipContext(point.add(0, .08, 0),
                new Vec3(point.x, cast.level.getMinBuildHeight() - 1, point.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.caster));
    }

    private boolean activePull() {
        long elapsed = cast.level.getGameTime() - start;
        return elapsed >= OPEN_TICKS && elapsed < IMPLODE_TICK && cast.validCaster() && !cast.caster.isSpectator();
    }

    private boolean tick(int scheduledAge) {
        age = scheduledAge + 1;
        if (cast.caster.isSpectator() || SpellEffects.frozenBeforeAction(cast.caster)) { return false; }
        if (age >= OPEN_TICKS && age < IMPLODE_TICK) {
            suction();
            for (var projectile : cast.level.getEntitiesOfClass(Projectile.class, bounds, this::hostile)) {
                captureBeforeTick(projectile);
            }
        }
        if (age < IMPLODE_TICK && age % 4 == 0) { spray(); }
        if (age == IMPLODE_TICK) { implode(); }
        if (age % 20 == 0) { sync(age); }
        return age < DURATION;
    }

    private boolean enemy(LivingEntity target) {
        return cast.enemy(target) && !cast.caster.isAlliedTo(target);
    }

    private boolean hostile(Projectile projectile) {
        return cast.hostileProjectile(projectile) && (!(projectile.getOwner() instanceof LivingEntity owner)
                || enemy(owner));
    }

    private boolean inVolume(Entity target) {
        var box = target.getBoundingBox();
        double x = Math.clamp(center.x, box.minX, box.maxX) - center.x;
        double z = Math.clamp(center.z, box.minZ, box.maxZ) - center.z;
        return x*x + z*z <= RADIUS * RADIUS && box.maxY >= bounds.minY && box.minY <= bounds.maxY;
    }

    private void suction() {
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, bounds, this::enemy)) {
            if (!inVolume(target)) { continue; }
            var slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (slow == null || slow.getAmplifier() < 2 || slow.getDuration() <= 2) {
                cast.effect(target, MobEffects.MOVEMENT_SLOWDOWN, Math.min(6, IMPLODE_TICK - age), 2);
            }
            Vec3 radial = center.subtract(target.position()).multiply(1, 0, 1);
            double distance = radial.length();
            if (distance > .15) {
                Vec3 inward = radial.scale(1 / distance), tangent = new Vec3(-inward.z, 0, inward.x);
                Vec3 velocity = target.getDeltaMovement();
                double inwardForce = Math.clamp(Math.min(.39, distance * .19) - velocity.dot(inward), -.06, .14);
                double orbitForce = Math.clamp(Math.min(.27, distance * .11) - velocity.dot(tangent), -.09, .12);
                cast.push(target, inward.scale(inwardForce).add(tangent.scale(orbitForce)));
            }
            if (age % 10 == 0) { cast.magicDamage(target, 3); }
        }
    }

    public static boolean captureBeforeTick(Projectile projectile) {
        var fields = ACTIVE.get(projectile.level());
        if (fields == null) { return false; }
        for (var field : fields) {
            if (field.captured.containsKey(projectile)) { return true; }
        }
        for (var field : fields) {
            if (!field.activePull() || !field.hostile(projectile) || SpellEffects.frozenBeforeAction(projectile)) { continue; }
            Vec3 from = projectile.position();
            Vec3 expected = from.add(projectile.getDeltaMovement());
            if (field.entry(from, expected) == null) { continue; }
            Vec3 to = field.cast.clip(from, expected);
            if (from.distanceToSqr(to) > .000001) {
                var hit = ProjectileUtil.getEntityHitResult(field.cast.level, projectile, from, to,
                        new AABB(from, to).inflate(.3), entity -> entity != projectile.getOwner() && entity.canBeHitByProjectile(), 0);
                if (hit != null) { to = hit.getLocation(); }
            }
            Vec3 entry = field.entry(from, to);
            if (entry != null) {
                field.captured.put(projectile, new Captured(projectile.getDeltaMovement(), projectile.isNoGravity()));
                projectile.setPos(entry);
                projectile.setNoGravity(true);
                projectile.setDeltaMovement(Vec3.ZERO);
                projectile.hurtMarked = true;
                return true;
            }
        }
        return false;
    }

    private Vec3 entry(Vec3 from, Vec3 to) {
        Vec3 step = to.subtract(from), offset = from.subtract(center);
        double a = step.horizontalDistanceSqr(), c = offset.horizontalDistanceSqr() - RADIUS * RADIUS;
        double near = 0, far = 1;
        if (a < 1e-9) {
            if (c > 0) { return null; }
        } else {
            double b = offset.x * step.x + offset.z * step.z;
            double discriminant = b*b - a*c;
            if (discriminant < 0) { return null; }
            double root = Math.sqrt(discriminant);
            near = Math.max(near, (-b - root) / a);
            far = Math.min(far, (-b + root) / a);
        }
        if (Math.abs(step.y) < 1e-9) {
            if (from.y < bounds.minY || from.y > bounds.maxY) { return null; }
        } else {
            double lower = (bounds.minY - from.y) / step.y, upper = (bounds.maxY - from.y) / step.y;
            near = Math.max(near, Math.min(lower, upper));
            far = Math.min(far, Math.max(lower, upper));
        }
        return near <= far ? from.lerp(to, near) : null;
    }

    private void spray() {
        double angle = age * .21;
        Vec3 base = center.add(Math.cos(angle) * 2.5, .8, Math.sin(angle) * 2.5);
        Vec3 lip = center.add(Math.cos(angle + 2) * 5.9, HEIGHT - 1.5, Math.sin(angle + 2) * 5.9);
        cast.particles(ParticleTypes.CLOUD, base, 22, 1.3, .09);
        cast.particles(ParticleTypes.SPLASH, base, 16, 1.5, .16);
        cast.particles(ParticleTypes.BUBBLE_POP, lip, 20, 1.8, .08);
        cast.fx(lip, 10);
    }

    private void implode() {
        for (var projectile : captured.keySet()) {
            if (!projectile.isRemoved() && projectile.level() == cast.level) { projectile.discard(); }
        }
        captured.clear();
        for (var entity : cast.level.getEntities(cast.caster, bounds, this::inVolume)) { entity.clearFire(); }
        if (inVolume(cast.caster)) { cast.caster.clearFire(); }
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            double x = pos.getX() + .5 - center.x, z = pos.getZ() + .5 - center.z;
            if (x*x + z*z <= RADIUS * RADIUS && cast.level.hasChunkAt(pos) && cast.level.getBlockState(pos).is(BlockTags.FIRE)) {
                cast.level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
        var blast = new AABB(center, center).inflate(IMPLOSION_RADIUS);
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, blast, this::enemy)) {
            if (target.getBoundingBox().distanceToSqr(center) > IMPLOSION_RADIUS * IMPLOSION_RADIUS) { continue; }
            cast.magicDamage(target, 16);
            Vec3 outward = target.position().subtract(center).multiply(1, 0, 1).normalize();
            if (outward.lengthSqr() < .001) { outward = cast.forward; }
            cast.move(target, outward.scale(.72).add(0, .85, 0));
        }
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, center, 2.5F, .48F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1.6F, .58F);
        cast.sound(SoundEvents.FIRE_EXTINGUISH, center, 1.2F, .75F);
    }

    private void sync(int elapsed) { ArcaneVisuals.vortexState(cast, center, elapsed); }

    private void finish() {
        var fields = ACTIVE.get(cast.level);
        if (fields != null) {
            fields.remove(this);
            if (fields.isEmpty()) { ACTIVE.remove(cast.level); }
        }
        captured.forEach((projectile, state) -> {
            if (!projectile.isRemoved()) {
                projectile.setNoGravity(state.noGravity());
                projectile.setDeltaMovement(state.velocity());
                projectile.hurtMarked = true;
            }
        });
        captured.clear();
        if (age < DURATION) { sync(-1); }
    }
}
