package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.PlayerFootLayer.Boot;
import com.arcanegrimoires.magic.FireSpells;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** The burning kick: fire gathers on the boot, the stomp cracks the ground and the cracks race to the wall. */
final class WallInvocation {
    private static final Vec3 DOWN = UP.scale(-1);
    private static final int GROUND_SECTIONS = 12, STAMP_TICKS = 24;

    private record SparkPoint(float age, Vec3 point) {}

    private final Vec3 origin, wall, forward, right;
    private final Deque<SparkPoint> arc = new ArrayDeque<>();
    private Boot captured;
    private int captureFrame = -1;
    private Vec3 floorHit;
    private Vec3[] wavePath;

    WallInvocation(ArcaneVisuals.SpellCue cue) {
        origin = cue.origin().add(0, -1.62, 0);
        wall = cue.target();
        forward = cue.facing();
        right = forward.cross(UP);
    }

    void capture(Boot boot, int frame) {
        captured = boot;
        captureFrame = frame;
    }

    void stamp(Vec3 point) {
        if (wavePath == null) { floorHit = point; }
    }

    void render(AshFire ash, float age, Entity caster, ClientLevel level, float partial, int frame) {
        float sinceStamp = age - FireSpells.WALL_KICK_TICKS;
        if (sinceStamp > STAMP_TICKS) { return; }
        Boot boot = captureFrame == frame ? captured : fallback(caster, partial, age);
        if (sinceStamp <= .25F) { remember(boot.point(), age); }
        drawArc(ash, age);
        if (sinceStamp < 0) {
            flameOnBoot(ash, boot, age);
            return;
        }
        if (wavePath == null) {
            var point = floorHit != null ? floorHit : snapToGround(boot.point(), level, caster, .24, 4);
            if (captureFrame == frame && boot.point().subtract(point).horizontalDistanceSqr() < .36) {
                point = new Vec3(boot.point().x, point.y, boot.point().z);
            }
            buildPath(point.add(0, .045, 0), level, caster);
        }
        drawWave(ash, sinceStamp);
        drawStamp(ash, sinceStamp);
    }

    private Boot fallback(Entity caster, float partial, float age) {
        Vec3 feet = caster == null ? origin : caster.getPosition(partial);
        double angle = CastChoreography.wallLegPitch(age);
        Vec3 down = DOWN.scale(Math.cos(angle)).add(forward.scale(-Math.sin(angle)));
        return new Boot(feet.add(right.scale(.12)).add(0, .75, 0).add(down.scale(.75)), down);
    }

    private void remember(Vec3 point, float age) {
        if (!arc.isEmpty() && arc.getLast().point.distanceToSqr(point) > 9) { arc.clear(); }
        if (arc.isEmpty() || age - arc.getLast().age >= .22F) { arc.addLast(new SparkPoint(age, point)); }
        while (arc.size() > 25 || age - arc.getFirst().age > 5) { arc.removeFirst(); }
    }

    private void drawArc(AshFire ash, float age) {
        var points = arc.toArray(SparkPoint[]::new);
        if (points.length < 2) { return; }
        int joints = points.length - 1;
        ash.strip(t -> {
            int i = Math.min(joints - 1, (int) (t * joints));
            return points[i].point.lerp(points[i + 1].point, t * joints - i);
        }, joints, t -> .10 + .24 * t, t -> .32 + .62 * t, t -> {
            var point = points[(int) Math.round(t * joints)];
            return Mth.clamp(1 - (age - point.age) / 4.6, 0, 1) * (.25 + .75 * t);
        });
        for (int i = 0; i < points.length; i += 2) {
            double old = age - points[i].age;
            Vec3 at = fall(points[i].point, new Vec3(signed(i) * .03, .02, signed(i + 1) * .03), old, .006);
            ash.flake(at, .045 * (1 - old / 5.5), i, age * 2, .9 - old * .22);
        }
    }

    private void flameOnBoot(AshFire ash, Boot boot, float age) {
        double heat = ease((age + .35) / 2.2);
        Vec3 foot = boot.point(), shin = foot.subtract(boot.down().scale(.40));
        for (int lick = 0; lick < 7; lick++) {
            double angle = lick * TURN / 7 + age * .7;
            Vec3 root = ArcaneMesh.radial(foot.lerp(shin, lick % 3 * .34), right, forward, .13, angle);
            ash.tongue(root, UP.add(ArcaneMesh.radial(Vec3.ZERO, right, forward, .35, angle)), .42 * heat, .15, lick + 4, age * 1.7, .97, heat);
        }
        ash.glow(foot, .42 * heat, .82, .85 * heat);
    }

    private static Vec3 snapToGround(Vec3 at, ClientLevel level, Entity caster, double above, double below) {
        if (caster == null) { return at; }
        var hit = level.clip(new ClipContext(at.add(0, above, 0), at.add(0, -below, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
    }

    private void buildPath(Vec3 from, ClientLevel level, Entity caster) {
        wavePath = new Vec3[GROUND_SECTIONS + 1];
        wavePath[0] = from;
        wavePath[GROUND_SECTIONS] = wall.add(0, .02, 0);
        for (int i = 1; i < GROUND_SECTIONS; i++) {
            var guess = from.lerp(wall, i / (double) GROUND_SECTIONS);
            wavePath[i] = snapToGround(guess, level, caster, .65, 1.15).add(0, .055, 0);
        }
    }

    private Vec3 along(double t) {
        double offset = Mth.clamp(t * GROUND_SECTIONS, 0, GROUND_SECTIONS);
        int i = Math.min(GROUND_SECTIONS - 1, (int) offset);
        return wavePath[i].lerp(wavePath[i + 1], offset - i);
    }

    private void drawStamp(AshFire ash, float age) {
        Vec3 center = wavePath[0];
        double bloom = ease((age + .25) / 5), fade = 1 - smooth(age / 11), rest = 1 - age / STAMP_TICKS;
        ash.scorch(center.add(0, -.03, 0), right, forward, .55 + .5 * bloom, 17, .75 * smooth(rest * 2.5));
        ash.cracks(center.add(0, -.02, 0), right, forward, .10, .45 + .95 * bloom, 8, 23, .075, .95 * rest, smooth(rest * 2.2));
        for (int i = 0; i < 8; i++) {
            Vec3 at = ArcaneMesh.radial(center, right, forward, .35 + .85 * bloom, i * TURN / 8 + noise(i)).add(0, .12 + age * .02, 0);
            ash.puff(at, .15 + .24 * bloom, i + 3, .7 - age * .1, .50 * rest);
        }
        ash.shock(center.add(0, .03, 0), right, forward, .2 + 1.5 * bloom, .5, .67, fade);
        ash.crown(center, right, forward, UP, .12 + .5 * bloom, 9, .75 * fade, .26 * fade, .7, age * 1.6, .97, fade);
        for (int i = 0; i < 8; i++) {
            Vec3 speed = ArcaneMesh.radial(new Vec3(0, .11 + .08 * noise(i + 2), 0), right, forward, .05 + .05 * noise(i), i * GOLDEN);
            Vec3 at = fall(center, speed, age, .013);
            if (at.y > center.y - .05) { ash.slag(at, .12 * smooth(rest * 2), i + 5, age * .4, .85 * rest); }
        }
    }

    /** A fuse of eruptions that travels from the boot to the wall. */
    private void drawWave(AshFire ash, float age) {
        double head = Mth.clamp(age / FireSpells.WALL_WAVE_TICKS, 0, 1), rest = smooth((1 - age / STAMP_TICKS) * 2.2);
        int joints = 14;
        Vec3 last = along(0);
        for (int i = 1; i <= joints * head; i++) {
            double t = i / (double) joints;
            Vec3 next = along(t).add(right.scale(signed(i + 70) * .17 * Math.sin(t * Math.PI))).add(0, -.02, 0);
            double passed = age - t * FireSpells.WALL_WAVE_TICKS;
            ash.fracture(last, next, UP, .15 - .003 * passed, 1 - passed * .045, rest);
            double burst = 1 - smooth(passed / 7);
            for (int lane = -1; lane <= 1; lane++) {
                ash.tongue(next.add(right.scale(lane * .16)), UP.add(forward.scale(.45)).add(right.scale(lane * .4)),
                        (.55 + .65 * t) * burst * (lane == 0 ? 1 : .62), .27 * burst, i * 3 + lane, age * 1.6, .97, burst);
            }
            last = next;
        }
    }
}
