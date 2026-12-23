package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class FireSpells {
    public static final int SPARK_INTERVAL = 3;
    public static final int WALL_TICKS = 160;
    public static final int WALL_KICK_TICKS = 7;
    public static final int WALL_WAVE_TICKS = 3;
    public static final int WALL_START_TICKS = WALL_KICK_TICKS + WALL_WAVE_TICKS;

    private FireSpells() {}

    public static void spark(Cast c) {
        Vec3 palm = c.eye.add(c.look.scale(0.8)).add(0, -0.31, 0);
        c.later(2 * SPARK_INTERVAL + 1, age -> {
            if (age % SPARK_INTERVAL == 0) {
                int bolt = age / SPARK_INTERVAL;
                Vec3 direction = c.aimFrom(palm, 26).add(c.right.scale((bolt - 1) * 0.04));
                c.tracedProjectile(palm, direction, 1.85, 26, 0.16, hit -> {
                    c.damage(hit, 5);
                    c.ignite(hit, 4);
                }, (step, from, to, impact) -> c.sparkTrace(bolt, step, from, to, impact));
                c.sound(SoundEvents.FIRECHARGE_USE, palm, 0.58F, 1.28F);
            }
            return true;
        });
    }

    public static void boost(Cast c) {
        Vec3 feet = c.player.position();
        c.move(c.player, boostVelocity(c.look));
        c.player.resetFallDistance();
        c.sound(SoundEvents.BLAZE_SHOOT, feet, 0.65F, 0.8F);
        var floor = c.level.clip(new ClipContext(feet.add(0, .04, 0), feet.add(0, -32, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        c.focusVisual(floor.getType() == HitResult.Type.MISS ? feet : floor.getLocation());
    }

    public static Vec3 boostVelocity(Vec3 look) { return look.scale(1.65).add(0, 0.47, 0); }

    public static void wall(Cast c) {
        Vec3 center = c.ground(c.player.position().add(c.forward.scale(3)));
        c.focusVisual(center, c.forward);
        c.later(WALL_TICKS + WALL_START_TICKS - 1, age -> {
            int elapsed = age + 1;
            if (elapsed == WALL_KICK_TICKS) { stamp(c); }
            int wallAge = elapsed - WALL_START_TICKS;
            if (wallAge < 0) { return true; }
            if (wallAge == 0) { c.sound(SoundEvents.FIRECHARGE_USE, center, 0.9F, 0.7F); }
            for (var projectile : c.projectiles(center.add(0, 1.5, 0), 5)) {
                Vec3 rel = projectile.position().subtract(center);
                Vec3 next = rel.add(projectile.getDeltaMovement());
                double n = rel.dot(c.forward), after = next.dot(c.forward);
                boolean intersects = Math.abs(n) < 0.25 || n * after <= 0;
                double t = Math.abs(n - after) < 1e-6 ? 0 : Math.max(0, Math.min(1, n / (n - after)));
                Vec3 intercept = rel.lerp(next, t);
                if (projectile instanceof AbstractArrow && intersects && Math.abs(intercept.dot(c.right)) <= 2
                        && intercept.y >= -0.1 && intercept.y <= 3) {
                    Vec3 point = center.add(intercept);
                    c.wallIntercept(point);
                    projectile.discard();
                }
            }
            if (wallAge % 10 == 0) {
                for (var target : c.enemies(center.add(0, 1.2, 0), 3.4)) {
                    Vec3 rel = target.position().subtract(center);
                    if (Math.abs(rel.dot(c.forward)) < 0.75 && Math.abs(rel.dot(c.right)) < 2.2 && rel.y < 3) {
                        c.ignite(target, 3);
                        c.damage(target, 4);
                    }
                }
            }
            return true;
        });
    }

    private static void stamp(Cast c) {
        Vec3 boot = c.player.position().add(c.forward.scale(.10)).add(c.right.scale(.12));
        var floor = c.level.clip(new ClipContext(boot.add(0, .22, 0), boot.add(0, -4, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        Vec3 point = floor.getType() == HitResult.Type.MISS ? boot : floor.getLocation();
        c.sound(SoundEvents.GENERIC_EXPLODE.value(), point, .72F, .83F);
        c.sound(SoundEvents.BLAZE_SHOOT, point, .68F, .66F);
        ArcaneVisuals.wallStamp(c, point);
    }

    public static void lash(Cast c) {
        MagmaLash.cast(c);
    }

    public static void rain(Cast c) {
        MeteorShower.start(c);
    }

    public static void phoenix(Cast c) {
        c.focusVisual(c.player.position().add(0, 1.25, 0), c.forward);
        c.sound(SoundEvents.BLAZE_AMBIENT, c.player.position(), 0.8F, 0.6F);
        c.later(PhoenixMantle.TRANSFORM_TICKS, age -> {
            if (age + 1 == PhoenixMantle.TRANSFORM_TICKS && !c.player.isSpectator()) {
                PhoenixMantle.start(c.player);
                c.sound(SoundEvents.FIRECHARGE_USE, c.player.position(), .87F, .75F);
            }
            return true;
        });
    }

    public static void solar(Cast c) {
        SolarPillar.cast(c);
    }

    public static void supernova(Cast c) {
        Supernova.start(c);
    }
}
