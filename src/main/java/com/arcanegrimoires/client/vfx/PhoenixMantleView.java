package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.PhoenixFeathers.Frame;
import com.arcanegrimoires.magic.PhoenixMantle;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleFunction;

import static com.arcanegrimoires.client.vfx.AshFire.*;
import static com.arcanegrimoires.client.vfx.PhoenixFeathers.*;

/** Ash gathers around the caster, a phoenix rises out of it, dives, and its wings stay behind. */
final class PhoenixMantleView {
    private static final int DISSOLVE_TICKS = 30, FLASH_TICKS = 24;
    private ArcaneVisuals.SpellCue cue;
    private int castAt = -1, endsAt = -1, opensAt = -40;
    private Vec3 fusion;
    private Frame posedBack;
    private int poseFrame = -1;

    void transform(ArcaneVisuals.SpellCue cue, int tick) {
        this.cue = cue;
        castAt = tick;
    }

    void sync(int remaining, int tick) {
        if (remaining > 0) {
            if (castAt >= 0 && tick - castAt < 60) {
                opensAt = tick;
                fusion = null;
                castAt = -1;
            }
            endsAt = tick + remaining;
        } else if (endsAt >= 0 && endsAt > tick) {
            endsAt = tick;
        }
    }

    boolean finished(int tick) {
        return (endsAt < 0 || tick >= endsAt + DISSOLVE_TICKS)
                && (castAt < 0 || tick - castAt > PhoenixMantle.TRANSFORM_TICKS + 25);
    }

    void capture(Frame frame, int worldFrame) {
        posedBack = frame;
        poseFrame = worldFrame;
    }

    void render(AshFire ash, AbstractClientPlayer player, int tick, float partial, int worldFrame) {
        float time = tick + partial;
        int age = tick - castAt;
        Frame back = poseFrame == worldFrame ? posedBack : fallback(player, partial);
        if (castAt >= 0 && age < PhoenixMantle.TRANSFORM_TICKS) {
            ashes(ash, player.getPosition(partial), age + partial);
            bird(ash, age + partial, back.root());
        }
        if (endsAt >= 0 && tick < endsAt + DISSOLVE_TICKS) {
            float opened = time - opensAt;
            double unfold = smooth((opened + 1) / 9), snap = 1 + .16 * Math.sin(Math.PI * Mth.clamp((opened - 5) / 9, 0, 1));
            double dissolve = Mth.clamp((time - endsAt) / DISSOLVE_TICKS, 0, 1);
            wings(ash, back, time, Math.min(1.12, (.10 + .90 * unfold) * snap), .62 + .38 * ease((opened + 1) / 7), .55 + .45 * unfold, dissolve);
            if (opened >= 0 && opened < FLASH_TICKS) {
                if (fusion == null) { fusion = back.root(); }
                flash(ash, fusion, opened);
            }
        }
    }

    /** The heap of ash the bird is born from: flakes spiral up from the ground and catch fire. */
    private static void ashes(AshFire ash, Vec3 feet, float age) {
        double arrive = ease(age / 5), leave = 1 - smooth((age - 17) / 11), heatUp = smooth(age / 13);
        double presence = arrive * leave;
        ash.scorch(feet.add(0, .015, 0), EAST, SOUTH, 1.5 * arrive, 9, .65 * leave);
        ash.cracks(feet.add(0, .02, 0), EAST, SOUTH, .3, .5 + 1.2 * arrive, 9, 31, .08, .9 * heatUp, leave);
        ash.seal(feet.add(0, .035, 0), EAST, SOUTH, 1.35 * arrive, age * 3, presence);
        for (int i = 0; i < 54; i++) {
            double life = Mth.frac(age * .042 + noise(i + 200));
            double radius = (1.75 - 1.15 * life) * (.7 + .3 * noise(i));
            Vec3 at = ArcaneMesh.radial(feet.add(0, .05 + 3.9 * life * life, 0), EAST, SOUTH, radius, i * GOLDEN + life * 5.2 + age * .06);
            double size = presence * Math.sin(Math.PI * Math.min(1, life + .08)) * ash.near(at);
            if (i % 4 == 0) { ash.ember(at, .036, .6 + .35 * heatUp, size); }
            else { ash.flake(at, .085 * size, i, age * 1.5, heatUp * (.75 * life + .05)); }
        }
        for (int i = 0; i < 7; i++) {
            Vec3 at = ArcaneMesh.radial(feet.add(0, .2 + age * .018, 0), EAST, SOUTH, 1.0 + .3 * noise(i), i * TURN / 7 + age * .05);
            ash.puff(at, .30 + age * .012, i, .3 * heatUp, .38 * presence);
        }
    }

    private void bird(AshFire ash, float age, Vec3 landing) {
        Vec3 forward = cue.facing();
        Vec3 perpendicular = forward.cross(UP).normalize();
        Vec3 pathSide = perpendicular.lengthSqr() < .5 ? EAST : perpendicular;
        double emerge = smooth((age - 2) / 7);
        double dive = Mth.clamp((age - PhoenixMantle.RISE_TICKS) / 14, 0, 1);
        double fire = 1 - smooth((age - 13) / 12);
        if (fire > .01) { risingFire(ash, age, forward, pathSide, fire); }
        if (emerge < .02) { return; }
        Vec3 point = birdPath(age, forward, pathSide, landing);
        Vec3 axis = birdPath(age + .3F, forward, pathSide, landing)
                .subtract(birdPath(age - .3F, forward, pathSide, landing)).normalize();
        Vec3 belly = pathSide.cross(axis).normalize();
        Vec3 side = axis.cross(belly).normalize();
        double light = emerge * (1 - smooth((age - 27) / 3));
        double scale = (.40 + .42 * ease(age / 13)) * (.30 + .70 * emerge) * (1 - .40 * dive * dive);
        if (dive > 0) {
            ash.strip(t -> birdPath((float) (age - 7 * (1 - t)), forward, pathSide, landing), 14, t -> .12 + .62 * t,
                    t -> .24 + .52 * t, t -> light * t * .85);
            for (int i = 0; i < 14; i++) {
                double old = i * .62, life = old / 9;
                if (age - old < PhoenixMantle.RISE_TICKS - 2) { continue; }
                Vec3 at = birdPath((float) (age - old), forward, pathSide, landing).add(signed(i) * .3 * life, -.6 * life * life, signed(i + 1) * .3 * life);
                ash.flake(at, .08 * (1 - life), i, age * 2, .95 - life * 1.4);
            }
        }
        Frame avian = new Frame(point, side, axis, belly);
        wings(ash, avian, age * 2.7F, .25 + .80 * smooth((age - 4) / 6) - .72 * Math.sin(dive * Math.PI * .94), scale, light, 0);
        body(ash, avian, scale, light, age);
    }

    private Vec3 birdPath(float age, Vec3 forward, Vec3 side, Vec3 landing) {
        float rise = Mth.clamp(age / PhoenixMantle.RISE_TICKS, 0, 1);
        Vec3 source = cue.target();
        if (age <= PhoenixMantle.RISE_TICKS) {
            return source.add(0, 4.72 * ProceduralPlayerPose.inOutSine(rise), 0)
                    .add(forward.scale(-.37 * rise)).add(side.scale(.24 * Math.sin(rise * Math.PI)));
        }
        double t = Mth.clamp((age - PhoenixMantle.RISE_TICKS)
                / (PhoenixMantle.TRANSFORM_TICKS - PhoenixMantle.RISE_TICKS), 0, 1);
        Vec3 apex = source.add(0, 4.72, 0).subtract(forward.scale(.37));
        Vec3 turn = apex.add(0, .25, 0).subtract(forward.scale(1.38)).add(side.scale(.91));
        Vec3 below = landing.add(0, .94, 0).subtract(forward.scale(1.61)).add(side.scale(.18));
        return apex.lerp(turn, t).lerp(turn.lerp(below, t), t)
                .lerp(turn.lerp(below, t).lerp(below.lerp(landing, t), t), t);
    }

    private static void body(AshFire ash, Frame bird, double scale, double light, float age) {
        for (int plume = -2; plume <= 2; plume++) {
            double sway = .16 * Math.sin(age * .5 - plume * .7);
            Vec3 shape = bird.point((plume * .20 + sway) * scale, -(2.35 - .28 * Math.abs(plume)) * scale, .30 * scale).subtract(bird.root());
            feather(ash, bird.point(plume * .05 * scale, -.40 * scale, 0), shape, bird.side().scale(plume * .26 * scale), bird.back(),
                    .30 * scale, .92, .22, light);
            if (plume % 2 == 0) {
                Vec3 eyeSpot = bird.point(0, -.40 * scale, 0).add(shape.scale(.93)).add(bird.side().scale(plume * .24 * scale));
                ash.glow(eyeSpot, .21 * scale, .84, light * .9);
            }
        }
        ash.strip(t -> bird.point(0, (-.62 + 1.34 * t) * scale, -.07 * Math.sin(t * Math.PI) * scale), 9,
                t -> scale * (.16 + .62 * Math.sin(Math.PI * Math.min(1, .10 + t * .78))) * (1 - .35 * t), t -> .58 + .36 * t, t -> light);
        Vec3 head = bird.point(0, .80 * scale, -.06 * scale);
        ash.glow(head, .30 * scale, .97, light);
        ash.strip(t -> head.add(bird.up().scale(.40 * scale * t)).add(bird.back().scale(-.13 * scale * t * t)), 4,
                t -> .22 * scale * (1 - t), t -> 1 - .3 * t, t -> light);
        for (int crest = -1; crest <= 1; crest++) {
            feather(ash, head, bird.up().scale(.10 * scale).add(bird.back().scale(.44 * scale)).add(bird.side().scale(crest * .20 * scale)),
                    bird.up().scale(-.24 * scale), bird.side(), .10 * scale, 1, .5, light);
        }
        ash.glow(bird.root(), .95 * scale, .70, light * .5);
    }

    private void risingFire(AshFire ash, float age, Vec3 forward, Vec3 side, double alpha) {
        Vec3 source = cue.target().add(0, -1.2, 0);
        double height = .5 + 5.4 * smooth(age / PhoenixMantle.RISE_TICKS);
        for (int streamer = 0; streamer < 6; streamer++) {
            double phase = streamer * TURN / 6;
            DoubleFunction<Vec3> climb = t -> ArcaneMesh.radial(source.add(0, height * t, 0), side, forward,
                    1.05 * (1 - .82 * t) + .12 * Math.sin(t * 9 - age * .5), phase + t * 5.2 - age * .34);
            ash.strip(climb, 15,
                    t -> .42 * Math.sin(Math.PI * Math.min(1, .12 + t * .84)), t -> .46 + .42 * t, t -> alpha * .88 * Math.min(1, (1 - t) * 4)
                            * smooth((climb.apply(t).distanceTo(ash.eye) - .85) / 1.3));
        }
        ash.crown(source.add(0, .04, 0), side, forward, UP, 1.05, 11, 1.05 * alpha * smooth(age / 7), .40, .12, age, .84, alpha * .9);
    }

    private static void flash(AshFire ash, Vec3 center, float time) {
        double swell = ease(time / 12), fade = 1 - smooth(time / 13), rest = 1 - time / FLASH_TICKS;
        Vec3 ground = center.add(0, -1.36, 0);
        for (int i = 0; i < 14; i++) {
            Vec3 at = ArcaneMesh.radial(ground, EAST, SOUTH, .6 + 2.9 * swell, i * TURN / 14 + noise(i)).add(0, .2 + time * .02, 0);
            ash.puff(at, .28 + .42 * swell, i, .65 - time * .08, .46 * rest);
        }
        ash.shock(ground.add(0, .05, 0), EAST, SOUTH, .3 + 4.1 * swell, 1.1, .70, fade);
        ash.crown(ground, EAST, SOUTH, UP, .5 + 2.1 * swell, 16, 1.15 * fade, .42 * fade, .8, time * 1.4, .92, fade);
        ash.glow(center, 1.5 - .7 * swell, .92, (1 - smooth(time / 8)) * .85 * ash.near(center));
        for (int i = 0; i < 40; i++) {
            double lift = .02 + .11 * noise(i + 3);
            Vec3 speed = ArcaneMesh.radial(new Vec3(0, lift, 0), EAST, SOUTH, .16 + .22 * noise(i + 70), i * GOLDEN);
            Vec3 at = center.add(0, -.35, 0).add(speed.scale(9 * ease(time / 16))).add(0, -.0035 * time * time, 0);
            if (i % 3 == 0) { ash.ember(at, .04 * rest, .95 - .5 * (1 - rest), rest); }
            else { ash.flake(at, .09 * rest, i, time * 1.6, rest * .75 - .1); }
        }
    }

    private static Frame fallback(AbstractClientPlayer player, float partial) {
        Vec3 forward = Vec3.directionFromRotation(0, player.getViewYRot(partial));
        Vec3 side = forward.cross(UP).normalize();
        Vec3 root = player.getPosition(partial);
        if (player.isFallFlying()) {
            Vec3 look = player.getViewVector(partial);
            Vec3 back = side.cross(look).scale(-1).normalize();
            return new Frame(root.add(0, .53, 0), side, look, back);
        }
        return new Frame(root.add(0, 1.46, 0).subtract(forward.scale(.20)), side, UP, forward.scale(-1));
    }
}
