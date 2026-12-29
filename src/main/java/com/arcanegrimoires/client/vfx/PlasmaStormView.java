package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.PlasmaStorm;
import com.arcanegrimoires.net.CrimsonCue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Tormenta Apocalíptica: the cinematic in which the caster turns into plasma, and the sky that hunts for them. */
final class PlasmaStormView implements CinemaScript {
    private static final Vec3 EAST = CrimsonBolt.EAST, SOUTH = CrimsonBolt.SOUTH;
    private static final double SKY = 16;
    private static final int RETURN = 44;
    private final int caster, start;
    private final long seed;
    private final Vec3 front, side;
    private int end;
    private Vec3 eye, oldEye;
    private double roof = Double.NaN;
    private AbstractClientPlayer posed;

    PlasmaStormView(CrimsonCue cue, int tick) {
        caster = cue.player();
        start = tick - Mth.clamp(cue.a(), 0, PlasmaStorm.TOTAL);
        end = start + PlasmaStorm.TOTAL;
        seed = cue.sequence() * 31 + caster;
        front = new Vec3(cue.other().x, 0, cue.other().z).normalize();
        side = new Vec3(-front.z, 0, front.x);
        eye = oldEye = cue.point();
    }

    void end(int tick) { end = Math.min(end, tick); }
    boolean finished(int tick) {
        boolean done = tick > end + PlasmaStorm.REFORM;
        if (done && posed != null) { SpellPose.PLASMA_STORM.stop(posed); posed = null; }
        return done;
    }

    @Override public int caster() { return caster; }
    @Override public float age(float now) { return end < start + PlasmaStorm.INTRO ? PlasmaStorm.TOTAL : now - start; }
    @Override public int cameraReturn() { return RETURN; }
    @Override public int cameraEnd() { return PlasmaStorm.INTRO; }

    @Override
    public ChronostasisCamera.Shot frame(LocalPlayer player, BlockGetter world, float partial, float age) {
        Vec3 feet = player.getPosition(partial), chest = feet.add(0, 1.2, 0);
        if (age < 13) {
            Vec3 at = chest.add(front.scale(3 - age * .07)).add(side.scale(1.15 - age * .05)).add(0, -.72 + age * .02, 0);
            return SpellCinema.look(world, player, chest, at, chest.add(0, .1, 0), 62, 1);
        }
        if (age < 27) {
            Vec3 at = feet.add(front.scale(-2.5)).add(side.scale(1.4 - (age - 13) * .04)).add(0, .42, 0);
            return SpellCinema.look(world, player, chest, at, feet.add(front.scale(1.2)).add(0, 5.6 + (age - 13) * .1, 0), 84, 2);
        }
        if (age < 38) {
            Vec3 at = chest.add(side.scale(-7.4)).add(front.scale(5.2 - (age - 27) * .1)).add(0, 1.1, 0);
            return SpellCinema.look(world, player, chest, at, feet.add(0, 3.1, 0), 76, 3);
        }
        double turn = .5 + (age - 38) * .075;
        Vec3 at = chest.add(front.scale(Math.cos(turn) * 3.7)).add(side.scale(Math.sin(turn) * 3.7)).add(0, .15, 0);
        return SpellCinema.look(world, player, chest, at, chest.add(0, .25, 0), 66, 4);
    }

    /** How much of the body is plasma. */
    float plasma(float now) {
        float in = CrimsonScene.smooth((now - start - PlasmaStorm.CHANGE + 1) / 5);
        return in * (1 - CrimsonScene.smooth((now - end) / PlasmaStorm.REFORM));
    }

    private float sky(float now) { return CrimsonScene.smooth((now - start - 6) / 22) * (1 - CrimsonScene.smooth((now - end + 4) / 16)); }

    float gloom(Vec3 viewer, float now) { return (float) (sky(now) * .8 * Mth.clamp(2 - viewer.distanceTo(eye) / 22, 0, 1)); }

    void tick(ClientLevel world, int tick) {
        if (!(world.getEntity(caster) instanceof AbstractClientPlayer player)) { return; }
        oldEye = eye;
        eye = eye.distanceToSqr(player.position()) > 900 ? player.position() : eye.lerp(player.position(), .12);
        if (Double.isNaN(roof)) {
            Vec3 from = player.position().add(0, 2, 0);
            var hit = world.clip(new ClipContext(from, from.add(0, SKY, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            roof = hit.getType() == HitResult.Type.MISS ? SKY + 1 : 0;
        }
        int age = tick - start;
        if (posed == null && age < SpellPose.PLASMA_STORM.length() && end > tick) {
            SpellPose.PLASMA_STORM.play(player, age);
            posed = player;
        }
        if (posed != null && end <= tick) { SpellPose.PLASMA_STORM.stop(posed); posed = null; }
    }

    void render(CrimsonBolt bolt, ClientLevel world, float partial, float now) {
        float age = now - start, sky = sky(now);
        Vec3 center = oldEye.lerp(eye, partial);
        if (roof > SKY && sky > .01F && center.distanceTo(bolt.eye()) < 110) {
            float flash = age >= PlasmaStorm.CHANGE ? Math.max(0, 1 - (age - PlasmaStorm.CHANGE) / 12) * .8F : 0;
            Vec3 ceiling = center.add(0, SKY, 0);
            SkyBolt.clouds(bolt, ceiling, 1.5, 17 * sky, 76, seed, now, sky * .9F, flash);
            for (int i = 0; i < 4; i++) {
                double a = CrimsonBolt.chance(seed + bolt.beat * 3 + i) * Mth.TWO_PI, r = 15 * CrimsonBolt.chance(bolt.beat * 5 + i);
                Vec3 from = CrimsonBolt.polar(ceiling.add(0, -.8, 0), r, a);
                bolt.bolt(from, from.add(CrimsonBolt.noise(bolt.beat + i) * 6, -CrimsonBolt.chance(bolt.beat + i * 3L) * 1.4, CrimsonBolt.noise(bolt.beat * 2 + i) * 6),
                        bolt.beat * 7 + i, .035, .13, sky * .9F, 3);
            }
        }
        if (!(world.getEntity(caster) instanceof AbstractClientPlayer player) || player.isSpectator()) { return; }
        Vec3 feet = player.getPosition(partial), heart = feet.add(0, 1.15, 0);
        if (age < PlasmaStorm.CHANGE + 2 && end > now) { gather(bolt, feet, age); }
        float plasma = plasma(now);
        if (plasma > .01F) { body(bolt, player, feet, heart, plasma, partial, now); }
        float close = (now - end) / PlasmaStorm.REFORM;
        if (close > 0 && close < 1 && end >= start + PlasmaStorm.CHANGE) {
            bolt.wave(feet.add(0, .06, 0), 3 * (1 - close) + .3, .6, CrimsonBolt.CRIMSON, 1 - close);
            bolt.flare(heart, 1.8 * (1 - close), CrimsonBolt.CRIMSON, .8F * (1 - close));
        }
    }

    /** The current of the ground climbs into the caster before the change. */
    private void gather(CrimsonBolt bolt, Vec3 feet, float age) {
        float t = Mth.clamp(age / PlasmaStorm.CHANGE, 0, 1), alpha = Math.min(1, age / 6);
        Vec3 floor = feet.add(0, .06, 0), heart = feet.add(0, 1.1, 0);
        for (int i = 0; i < 3; i++) {
            float cycle = Mth.frac(age / 13 + i / 3F);
            bolt.wave(floor, 5.4 * (1 - cycle) + .3, .5, CrimsonBolt.CRIMSON, alpha * cycle * .9F);
        }
        for (int i = 0; i < 7; i++) {
            double angle = i * .8976 + Math.floor(age / 5) * 1.3, reach = 2 + 3.4 * CrimsonBolt.chance(seed + i + (long) (age / 5) * 7);
            Vec3 foot = CrimsonBolt.polar(floor, reach, angle);
            bolt.bolt(foot, floor, seed + i * 3L + bolt.beat, .016 + .012 * t, .1, alpha * .9F, 1, true);
            if (i % 2 == 0) { bolt.bolt(foot, heart.add(0, CrimsonBolt.noise(seed + i + bolt.beat) * .6, 0), seed + i * 5L + bolt.beat * 3, .01 + .012 * t, .13, alpha * t, 1); }
        }
        for (int i = 0; i < 14; i++) {
            // Embers sucked towards the chest.
            float cycle = Mth.frac(age / 11 + i * .0714F);
            double angle = i * 2.39996 + Math.floor(age / 11 + i * .0714F), far = 4.6 * (1 - cycle * cycle);
            Vec3 at = CrimsonBolt.polar(heart, far, angle + cycle).add(0, 1.8 * CrimsonBolt.noise(seed + i) * (1 - cycle), 0);
            Vec3 way = heart.subtract(at).normalize();
            bolt.ray(at.subtract(way.scale(.3 + .5 * cycle)), at, .004, .035, CrimsonBolt.ROSE, 0, alpha * cycle);
        }
        bolt.crackle(feet, .7, 1.8, seed + bolt.beat * 3, 2 + (int) (6 * t), .009 + .009 * t, alpha);
        bolt.flare(heart, .5 + 1.5 * t, CrimsonBolt.CRIMSON, t * .75F);
        bolt.flare(heart, .7 * t * t, CrimsonBolt.HOT, t * t * .8F);
    }

    private void body(CrimsonBolt bolt, AbstractClientPlayer player, Vec3 feet, Vec3 heart, float plasma, float partial, float now) {
        boolean own = CrimsonScene.firstPerson(player);
        Vec3 floor = feet.add(0, .05, 0);
        for (int i = 0; i < 6; i++) {
            // The arcs hold on to a place for a moment before they jump to the next one.
            long hold = (long) Math.floor(now / 5 + i * .37);
            double angle = CrimsonBolt.chance(seed + hold * 13 + i) * Mth.TWO_PI, reach = .9 + 2.3 * CrimsonBolt.chance(seed + hold * 7 + i * 3L);
            Vec3 tip = CrimsonBolt.polar(floor, reach, angle);
            Vec3 from = own ? floor : heart.add(0, CrimsonBolt.noise(hold + i) * .7, 0);
            bolt.bolt(from, tip, seed + bolt.beat * 5 + i, .016, .15, plasma * (own ? .6F : .95F), 1, own);
            bolt.flare(tip, .28, CrimsonBolt.CRIMSON, plasma * .7F);
        }
        bolt.wave(floor, 1.5 + .2 * Math.sin(now * .4), .8, CrimsonBolt.CRIMSON, plasma * .55F);
        if (own) { return; }
        bolt.flare(heart, 1.9 + .15 * Math.sin(now * .7), CrimsonBolt.DEEP, plasma * .5F);
        bolt.flare(heart, .85, CrimsonBolt.CRIMSON, plasma * .45F);
        Vec3 lean = new Vec3(Math.sin(now * .05) * .35, 1, Math.cos(now * .05) * .35).normalize();
        Vec3 u = lean.cross(EAST).normalize(), v = lean.cross(u);
        bolt.orbit(heart, u, v, .95, now * .32, 4.9, seed + bolt.beat, .07, .017, plasma);
        bolt.orbit(heart, EAST, v, 1.15, -now * .25, 4.1, seed + bolt.beat + 5, .08, .012, plasma * .9F);
        Vec3 motion = player.getPosition(1).subtract(player.getPosition(0));
        if (motion.horizontalDistance() > .08) {
            Vec3 way = motion.normalize();
            for (int i = 0; i < 4; i++) {
                Vec3 at = feet.add(0, .35 + i * .42, 0);
                bolt.bolt(at, at.subtract(way.scale(1.5 + 1.3 * CrimsonBolt.chance(bolt.beat + i))).add(0, CrimsonBolt.noise(bolt.beat * 3 + i) * .4, 0), bolt.beat * 7 + i, .018, .12, plasma * .9F, 1);
            }
        }
        bolt.bolt(heart.add(0, .75, 0), heart.add(CrimsonBolt.noise(bolt.beat) * 1.3, 2.3, CrimsonBolt.noise(bolt.beat + 7) * 1.3), bolt.beat * 3, .014, .14, plasma * .8F, 2);
    }
}
