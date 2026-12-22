package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.PhoenixFeathers.Frame;
import com.arcanegrimoires.magic.PhoenixMantle;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.PhoenixFeathers.*;

final class PhoenixMantleView {
    private static final int DISSOLVE_TICKS = 17;
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1);
    private static final double TURN = Math.PI * 2;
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

    void render(ArcaneMesh mesh, AbstractClientPlayer player, int tick, float partial, int worldFrame, Vec3 eye) {
        float time = tick + partial;
        int age = tick - castAt;
        Frame back = poseFrame == worldFrame ? posedBack : fallback(player, partial);
        ArcaneMesh glow = mesh.twoSided();
        if (castAt >= 0 && age < PhoenixMantle.TRANSFORM_TICKS) {
            bird(glow, age + partial, back.root(), eye);
        }
        if (endsAt >= 0 && tick < endsAt + DISSOLVE_TICKS) {
            float opened = time - opensAt;
            float bloom = ProceduralPlayerPose.outCubic((opened + .75F) / 6);
            double dissolve = Mth.clamp((time - endsAt) / DISSOLVE_TICKS, 0, 1);
            wings(glow, back, time, .27 + .73 * bloom, .74 + .26 * bloom,
                    .83F * (.38F + .62F * bloom), dissolve, eye);
            if (opened >= 0 && opened < 15) {
                if (fusion == null) { fusion = back.root(); }
                flash(glow, fusion, opened, eye);
            }
        }
    }

    private void bird(ArcaneMesh mesh, float age, Vec3 landing, Vec3 eye) {
        Vec3 forward = cue.facing();
        Vec3 perpendicular = forward.cross(UP).normalize();
        Vec3 pathSide = perpendicular.lengthSqr() < .5 ? EAST : perpendicular;
        Vec3 point = birdPath(age, forward, pathSide, landing);
        Vec3 axis = birdPath(age + .3F, forward, pathSide, landing)
                .subtract(birdPath(age - .3F, forward, pathSide, landing)).normalize();
        Vec3 belly = pathSide.cross(axis).normalize();
        Vec3 side = axis.cross(belly).normalize();
        double dive = Mth.clamp((age - PhoenixMantle.RISE_TICKS) / 14, 0, 1);
        float light = ProceduralPlayerPose.outCubic((age + .7F) / 4) * (1 - ProceduralPlayerPose.inOutSine((age - 26) / 4));
        double scale = (.42 + .33 * ProceduralPlayerPose.outCubic(age / 12)) * (1 - .43 * dive * dive);
        Frame avian = new Frame(point, side, axis, belly);
        wings(mesh, avian, age * 1.36F, 1 - .57 * Math.sin(dive * Math.PI * .94), scale, light, 0, eye);
        body(mesh, avian, scale, light, eye);

        float column = light * (1 - ProceduralPlayerPose.inOutSine((age - 15) / 10));
        if (column > .01F) { risingFire(mesh, age, forward, pathSide, column, eye); }
        if (dive > 0) {
            mesh.ribbon(t -> birdPath((float) (age - 5.4 * (1 - t)), forward, pathSide, landing), 10,
                    eye.subtract(point).normalize(), .23, ORANGE, WHITE, light * .66F);
        }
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

    private static void body(ArcaneMesh mesh, Frame bird, double scale, float light, Vec3 eye) {
        Vec3 neck = bird.point(0, .46 * scale, -.09 * scale);
        Vec3 head = bird.point(0, .68 * scale, -.09 * scale);
        Vec3 beak = bird.point(0, .96 * scale, -.25 * scale);
        Vec3 tail = bird.point(0, -.58 * scale, .09 * scale);
        for (int rib = 0; rib < 8; rib++) {
            double a = rib * TURN / 8, b = a + TURN / 8;
            Vec3 left = ArcaneMesh.radial(bird.root(), bird.side(), bird.back(), .35 * scale, a);
            Vec3 right = ArcaneMesh.radial(bird.root(), bird.side(), bird.back(), .35 * scale, b);
            mesh.quad(tail, left, right, tail, rib % 2 == 0 ? ORANGE : GOLD, light * .46F);
            mesh.quad(left, neck, right, left, GOLD, light * .57F);
        }
        ember(mesh, head, eye, .26 * scale, light);
        mesh.quad(head.add(bird.side().scale(.17 * scale)), beak, head.subtract(bird.side().scale(.17 * scale)), neck,
                WHITE, light * .98F);
        Vec3 crest = bird.point(0, .88 * scale, .46 * scale);
        feather(mesh, neck, crest, bird.side(), .15 * scale, GOLD, light);
        for (int plume = -1; plume <= 1; plume++) {
            feather(mesh, tail, bird.point(plume * .48 * scale, -(plume == 0 ? 2.04 : 1.67) * scale, .45 * scale),
                    bird.back(), .31 * scale, ORANGE, light * .94F);
        }
    }

    private void risingFire(ArcaneMesh mesh, float age, Vec3 forward, Vec3 side, float alpha, Vec3 eye) {
        Vec3 source = cue.target().add(0, -.25, 0);
        double height = .42 + 4.45 * ProceduralPlayerPose.inOutSine(age / PhoenixMantle.RISE_TICKS);
        Vec3 facing = eye.subtract(source).normalize();
        mesh.ribbon(t -> source.add(side.scale(.13 * Math.sin(t * 8 - age * .38))).add(0, height * t, 0),
                12, facing, .47, ORANGE, GOLD, alpha * .42F);
        for (int streamer = 0; streamer < 5; streamer++) {
            double phase = streamer * TURN / 5;
            boolean core = streamer == 0;
            mesh.ribbon(t -> ArcaneMesh.radial(source.add(0, height * t, 0), side, forward,
                            (.09 + .52 * Math.sin(t * Math.PI)) * (core ? .48 : 1), phase + t * 7.7 - age * .31),
                    13, eye.subtract(source).normalize(), core ? .23 : .13, ORANGE,
                    core ? WHITE : GOLD, alpha * .81F);
        }
        for (int mote = 0; mote < 18; mote++) {
            double n = (age * .105 + mote * .618) % 1;
            double angle = mote * 2.399 + age * .23;
            Vec3 center = ArcaneMesh.radial(source.add(0, height * n, 0), EAST, NORTH, .41 + n * .52, angle);
            float fade = alpha * (float) Math.sin(Math.PI * n);
            feather(mesh, center, center.add(side.scale(.17 * Math.sin(angle))).add(0, -.32, 0), forward, .06, GOLD, fade);
            ember(mesh, center, eye, .065, fade * .66F);
        }
    }

    private static void flash(ArcaneMesh mesh, Vec3 center, float time, Vec3 eye) {
        double swell = ProceduralPlayerPose.outCubic(time / 13);
        float fade = (1 - (float) swell) * .9F;
        Vec3 ground = center.add(0, -.83, 0);
        mesh.ring(ground, EAST, NORTH, .25 + swell * 3.2, time * .028, 48, .11, ORANGE, fade);
        mesh.ring(ground.add(0, .065, 0), EAST, NORTH, .16 + swell * 3.05, -time * .061, 44, .051, WHITE, fade);
        ember(mesh, center, eye, .79 - swell * .36, fade * .78F);
        for (int spark = 0; spark < 16; spark++) {
            double angle = spark * TURN / 16;
            Vec3 end = ArcaneMesh.radial(center, EAST, NORTH, .26 + swell * (1.7 + spark % 4 * .31), angle)
                    .add(0, .63 * Math.sin(swell * Math.PI), 0);
            mesh.cross(end.lerp(center, .19), end, .05, GOLD, fade);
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
