package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.LeviathanStage;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class LeviathanBite {
    public static final int WINDUP = 3;
    public static final int GESTURE_TICKS = 10;
    public static final int MAX_FLIGHT = 18;
    public static final double REACH = 16;
    public static final double IMPACT_RADIUS = 2.8;

    public record Path(Vec3 origin, Vec3 target, Vec3 first, Vec3 second) {
        public static Path toward(Vec3 origin, Vec3 target, Vec3 fallback) {
            Vec3 horizontal = target.subtract(origin).multiply(1, 0, 1);
            double length = horizontal.length();
            Vec3 heading = length > .01 ? horizontal.scale(1 / length) : fallback.multiply(1, 0, 1).normalize();
            double rise = Mth.clamp(length * .13, .64, 1.65);
            Vec3 first = origin.add(heading.scale(length * .28)).add(0, rise, 0);
            Vec3 second = target.subtract(heading.scale(length * .22)).add(0, rise * .80, 0);
            return new Path(origin, target, first, second);
        }

        public Vec3 position(double progress) {
            double t = Mth.clamp(progress, 0, 1), u = 1 - t;
            return origin.scale(u * u * u).add(first.scale(3 * u * u * t))
                    .add(second.scale(3 * u * t * t)).add(target.scale(t * t * t));
        }

        public Vec3 direction(double progress) {
            double t = Mth.clamp(progress, 0, 1), u = 1 - t;
            return first.subtract(origin).scale(u * u).add(second.subtract(first).scale(2 * u * t))
                    .add(target.subtract(second).scale(t * t)).normalize();
        }
    }

    private final Cast cast;
    private final Path path;
    private final int flight;
    private Vec3 point;
    private float progress;
    private boolean finished;

    private LeviathanBite(Cast cast) {
        this.cast = cast;
        var enemy = cast.target(REACH);
        Vec3 aim = enemy == null ? cast.aim(REACH) : enemy.getBoundingBox().getCenter();
        Vec3 ray = aim.subtract(cast.eye);
        if (ray.lengthSqr() > REACH * REACH) { aim = cast.eye.add(ray.normalize().scale(REACH)); }
        double hand = cast.caster.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        // The trajectory and the centre of the water seal share the same anchor.
        Vec3 launch = cast.eye.add(cast.forward.scale(.77)).add(cast.right.scale(.77 * hand)).add(0, -.36, 0);
        Vec3 origin = cast.clip(cast.eye, launch);
        path = Path.toward(origin, aim, cast.forward);
        flight = Mth.clamp(Mth.ceil(origin.distanceTo(aim) * .91), 8, MAX_FLIGHT);
        point = origin;
        cast.focusVisual(aim);
    }

    static void cast(Cast cast) {
        var bite = new LeviathanBite(cast);
        bite.sync(LeviathanStage.START);
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, bite.point, .73F, 1.16F);
        cast.schedule(WINDUP + bite.flight, age -> bite.tick(age + 1), bite::cancel, false);
    }

    private boolean tick(int age) {
        if (SpellEffects.frozenBeforeAction(cast.caster)) { return false; }
        if (age <= WINDUP) { return true; }
        float nextProgress = Math.min(1, (age - WINDUP) / (float) flight);
        Vec3 expected = path.position(nextProgress);
        Vec3 clipped = cast.clip(point, expected);
        var contact = cast.firstContact(point, clipped, .52);
        if (contact.isPresent() || clipped.distanceToSqr(expected) > .000001 || nextProgress >= 1) {
            Vec3 impact = contact.orElse(clipped);
            double movement = point.distanceTo(expected);
            double portion = movement > .00001 ? Mth.clamp(point.distanceTo(impact) / movement, 0, 1) : 1;
            progress = (float) Mth.lerp(portion, progress, nextProgress);
            point = impact;
            impact();
            return false;
        }
        progress = nextProgress;
        point = expected;
        return true;
    }

    private void impact() {
        finished = true;
        sync(LeviathanStage.IMPACT);
        Vec3 forward = path.direction(progress).multiply(1, 0, 1).normalize();
        if (forward.lengthSqr() < .001) { forward = cast.forward; }
        for (var hit : cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(IMPACT_RADIUS),
                target -> cast.enemy(target) && target.getBoundingBox().distanceToSqr(point) <= IMPACT_RADIUS * IMPACT_RADIUS)) {
            cast.magicDamage(hit, 17);
            Vec3 outward = hit.position().subtract(point).multiply(1, 0, 1).normalize();
            Vec3 push = forward.scale(.72).add(outward.scale(.24)).normalize().scale(.68).add(0, .28, 0);
            cast.push(hit, push);
            cast.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 40, 0);
        }
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, point, 1.05F, .68F);
    }

    private void cancel() {
        if (!finished) {
            finished = true;
            sync(LeviathanStage.CANCEL);
        }
    }

    private void sync(LeviathanStage stage) {
        ArcaneVisuals.leviathan(cast, new ArcaneVisuals.LeviathanCue(cast.caster.getId(), cast.visualSequence,
                stage, path.origin(), path.target(), cast.forward, flight, progress, point));
    }
}
