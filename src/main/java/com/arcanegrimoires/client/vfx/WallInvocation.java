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

final class WallInvocation {
    private static final int ORANGE = 0xFF5410, GOLD = 0xFFAB30, WHITE = 0xFFF4BC;
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), DOWN = UP.scale(-1);
    private static final int GROUND_SECTIONS = 12;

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

    void render(ArcaneMesh glow, float age, Vec3 eye, Entity caster, ClientLevel level, float partial, int frame) {
        float sinceStamp = age - FireSpells.WALL_KICK_TICKS;
        if (sinceStamp > 12) { return; }
        ArcaneMesh twoSided = glow.twoSided();
        Boot boot = captureFrame == frame ? captured : fallback(caster, partial, age);
        if (sinceStamp <= .25F) { remember(boot.point(), age); }
        drawArc(glow, age, eye);
        if (sinceStamp < 0) {
            flameOnBoot(twoSided, boot, eye, age);
            return;
        }
        if (wavePath == null) {
            var point = floorHit != null ? floorHit : snapToGround(boot.point(), level, caster, .24, 4);
            if (captureFrame == frame && boot.point().subtract(point).horizontalDistanceSqr() < .36) {
                point = new Vec3(boot.point().x, point.y, boot.point().z);
            }
            buildPath(point.add(0, .045, 0), level, caster);
        }
        drawStamp(twoSided, sinceStamp);
        if (sinceStamp <= FireSpells.WALL_WAVE_TICKS + 3) { drawWave(twoSided, sinceStamp); }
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

    private void drawArc(ArcaneMesh glow, float age, Vec3 eye) {
        SparkPoint previous = null;
        for (SparkPoint point : arc) {
            float fade = Mth.clamp(1 - (age - point.age) / 4.1F, 0, 1);
            if (previous != null && fade > .02F) {
                Vec3 view = eye.subtract(point.point).normalize();
                float width = .07F + fade * .12F;
                glow.line(previous.point, point.point, view, width * 2.15, ORANGE, fade * .36F);
                glow.line(previous.point, point.point, view, width, GOLD, fade * .8F);
                glow.line(previous.point, point.point, view, width * .32, WHITE, fade);
            }
            previous = point;
        }
    }

    private void flameOnBoot(ArcaneMesh glow, Boot boot, Vec3 eye, float age) {
        float heat = ProceduralPlayerPose.outCubic((age + .35F) / 1.45F);
        Vec3 foot = boot.point();
        Vec3 shin = foot.subtract(boot.down().scale(.46));
        Vec3 view = eye.subtract(foot).normalize();
        Vec3 u = (Math.abs(view.y) < .9 ? UP : EAST).cross(view).normalize();
        glow.glowDisc(foot, u, view.cross(u), .29, ORANGE, heat * .63F);
        glow.glowDisc(foot, u, view.cross(u), .135, WHITE, heat);
        for (int lick = 0; lick < 3; lick++) {
            double angle = lick * 2 * Math.PI / 3 + age * 1.1;
            glow.ribbon(t -> ArcaneMesh.radial(shin.lerp(foot, t).add(0, .13 * (1 - t), 0), right, forward,
                    (.08 + .065 * Math.sin(t * Math.PI)), angle + t * 5.4), 6, view, .09, ORANGE, WHITE, heat * .86F);
        }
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

    private void drawStamp(ArcaneMesh mesh, float age) {
        Vec3 center = wavePath[0];
        float fade = 1 - ProceduralPlayerPose.inOutSine(age / 10);
        if (fade <= .01F) { return; }
        float bloom = ProceduralPlayerPose.outCubic((age + .25F) / 3);
        RunicSeal.incendiary(mesh, center, right, forward, .24 + .48 * bloom, age * 2.8, fade);
        mesh.ring(center.add(0, .03, 0), right, forward, .35 + .62 * bloom, age * .2, 32, .065, GOLD, fade);
        for (int spark = 0; spark < 10; spark++) {
            double angle = spark * Math.PI * .2;
            Vec3 ray = ArcaneMesh.radial(center, right, forward, .36 + bloom * (.49 + (spark % 3) * .085), angle)
                    .add(0, .31 * Math.sin(Math.PI * bloom * .8), 0);
            mesh.cross(ray.lerp(center, .21), ray, .038, WHITE, fade);
        }
    }

    private void drawWave(ArcaneMesh glow, float age) {
        double head = Mth.clamp(age / FireSpells.WALL_WAVE_TICKS, 0, 1);
        double trail = Math.max(0, head - .50);
        float fade = 1 - ProceduralPlayerPose.outCubic((age - FireSpells.WALL_WAVE_TICKS) / 3);
        for (int lane = -1; lane <= 1; lane++) {
            final int branch = lane;
            glow.ribbon(t -> along(Mth.lerp(t, trail, head))
                            .add(right.scale(branch * .19 * Math.sin(t * Math.PI)))
                            .add(0, .035 + .14 * t * (1 + .43 * Math.sin(t * 13 + branch + age * 2.1)), 0),
                    12, UP, lane == 0 ? .195 : .10, ORANGE, lane == 0 ? WHITE : GOLD, fade);
        }
        Vec3 point = along(head).add(0, .105, 0);
        glow.line(point.add(right.scale(-.16)), point.add(right.scale(.16)), UP, .12, WHITE, fade);
    }
}
