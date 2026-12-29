package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.net.CrimsonCue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A bolt that falls from above: the warning on the ground, the strike and what it leaves behind. */
final class SkyBolt {
    private static final Vec3 UP = CrimsonBolt.UP, EAST = CrimsonBolt.EAST, SOUTH = CrimsonBolt.SOUTH;
    final Vec3 ground;
    private final double radius, height;
    private final int start, fall, style, target;
    private final long seed;
    private final Vec3 source;
    private final boolean open;
    private Vec3 spot;

    SkyBolt(ClientLevel world, CrimsonCue cue, int tick, long seed) {
        ground = cue.point().add(0, .06, 0);
        spot = ground;
        radius = Mth.clamp(cue.a() / 100.0, .5, 24);
        start = tick;
        fall = tick + Mth.clamp(cue.b(), 0, 60);
        style = cue.c();
        target = style == CrimsonCue.ECHO_BOLT ? (int) cue.other().x : -1;
        this.seed = seed;
        double tall = style == CrimsonCue.JUDGMENT_BOLT ? 22 : style == CrimsonCue.BLOW_BOLT ? 11 : 19;
        var viewer = Minecraft.getInstance().player;
        Vec3 from = ground.add(0, 1.6, 0);
        var roof = viewer == null ? null : world.clip(new ClipContext(from, from.add(0, tall, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        open = roof == null || roof.getType() == HitResult.Type.MISS;
        height = open ? tall : Math.max(2.4, roof.getLocation().y - ground.y);
        double slant = style == CrimsonCue.JUDGMENT_BOLT ? 0 : height * .16;
        source = new Vec3(CrimsonBolt.noise(seed) * slant, height, CrimsonBolt.noise(seed + 1) * slant);
    }

    private int life() { return style == CrimsonCue.JUDGMENT_BOLT ? 46 : style == CrimsonCue.BLOW_BOLT ? 11 : 20; }

    boolean finished(int tick) { return tick - fall > life(); }

    private double power() { return style == CrimsonCue.JUDGMENT_BOLT ? 1 : style == CrimsonCue.ECHO_BOLT ? .5 : style == CrimsonCue.STORM_BOLT ? .34 : .16; }

    Vec3 shake(Vec3 viewer, float now) {
        return CrimsonScene.tremor(viewer, ground, now - fall, 4.6 * power(), style == CrimsonCue.JUDGMENT_BOLT ? 20 : 9, 24);
    }

    /** How much this bolt whitens the screen of somebody nearby. */
    float glare(Vec3 eye, float now) {
        float age = now - fall;
        if (age < 0 || age > 8 || style == CrimsonCue.BLOW_BOLT) { return 0; }
        double far = Math.max(0, 1 - eye.distanceTo(ground) / 40);
        return (float) (Mth.square(1 - age / 8) * far * power() * .5);
    }

    void render(CrimsonBolt bolt, ClientLevel world, float partial, float now) {
        if (target >= 0 && now <= fall + 1 && world.getEntity(target) instanceof Entity prey) { spot = floor(world, prey.getPosition(partial), prey); }
        Vec3 at = spot;
        if (now < fall) { warning(bolt, at, now); } else { strike(bolt, at, now - fall); }
        if (style == CrimsonCue.JUDGMENT_BOLT) { gate(bolt, at, now); }
    }

    /** A bolt that looks for somebody in the air goes through them and still ends on the ground. */
    private static Vec3 floor(ClientLevel world, Vec3 feet, Entity prey) {
        var below = world.clip(new ClipContext(feet.add(0, .2, 0), feet.add(0, -7, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, prey));
        return (below.getType() == HitResult.Type.MISS ? feet : below.getLocation()).add(0, .06, 0);
    }

    private void warning(CrimsonBolt bolt, Vec3 at, float now) {
        float t = Mth.clamp((now - start) / Math.max(1, fall - start), 0, 1);
        if (style == CrimsonCue.BLOW_BOLT) { return; }
        bolt.wave(at, radius * (1.15 - .15 * t), radius * .25, CrimsonBolt.CRIMSON, .25F + .6F * t);
        bolt.wave(at, radius * (1 - t), .35, CrimsonBolt.ROSE, .8F);
        if (style == CrimsonCue.JUDGMENT_BOLT) {
            seal(bolt, at, t, now);
        } else {
            bolt.flare(at, .3 + .5 * t, CrimsonBolt.CRIMSON, t * .7F);
        }
        // Leader: a thin thread that looks for the ground before the discharge.
        double reach = Math.pow(t, 1.7) * .96;
        bolt.bolt(at.add(source), at.add(source).lerp(at, reach), seed + bolt.beat, .008 + .008 * power(), .055, .25F + .45F * t, 3);
    }

    /** The mark of the judged ground: rings that turn against each other and a triple bolt closing on the center. */
    private void seal(CrimsonBolt bolt, Vec3 at, float t, float now) {
        double grow = CrimsonScene.out(t * 2.2F), r = radius * grow;
        float alpha = Math.min(1, t * 3);
        bolt.orbit(at, EAST, SOUTH, r * .93, 0, Mth.TWO_PI, 3, 0, .022, alpha * .9F);
        bolt.orbit(at, EAST, SOUTH, r * .62, 0, Mth.TWO_PI, 3, 0, .016, alpha * .9F);
        bolt.orbit(at, EAST, SOUTH, r * .78, now * .05, Mth.TWO_PI, bolt.beat, .03, .014, alpha);
        for (int i = 0; i < 3; i++) {
            double angle = -now * .045 + i * 2.0944;
            Vec3[] line = {CrimsonBolt.polar(at, r * .93, angle), CrimsonBolt.polar(at, r * .5, angle + .35), CrimsonBolt.polar(at, r * .6, angle - .12), CrimsonBolt.polar(at, r * .1, angle + .18)};
            bolt.strand(line, .035, alpha, .2, .9);
            for (int j = 0; j < 4; j++) {
                double mark = now * .03 + (i * 4 + j) * Mth.TWO_PI / 12;
                bolt.ray(CrimsonBolt.polar(at, r * .66, mark), CrimsonBolt.polar(at, r * (j == 0 ? .88 : .74), mark), .05, .02, CrimsonBolt.ROSE, alpha, alpha * .7F);
            }
        }
        for (int i = 0; i < 5; i++) {
            double angle = CrimsonBolt.chance(bolt.beat * 3 + i) * Mth.TWO_PI;
            Vec3 foot = CrimsonBolt.polar(at, r * .93, angle);
            bolt.bolt(foot, foot.add(0, .5 + 1.6 * t * CrimsonBolt.chance(bolt.beat + i), 0), bolt.beat * 5 + i, .012, .13, alpha, 0);
        }
        bolt.flare(at.add(0, .2, 0), .5 + 1.3 * t, CrimsonBolt.CRIMSON, t * .6F);
    }

    /** Hole in the clouds from which the judgment falls. Under a roof there is no sky to open. */
    private void gate(CrimsonBolt bolt, Vec3 at, float now) {
        if (!open) { return; }
        float grow = CrimsonScene.out((now - start) / 16), fade = grow * (1 - CrimsonScene.smooth((now - fall - 14) / 26));
        if (fade <= .01F) { return; }
        Vec3 center = at.add(0, height, 0);
        float lit = now >= fall ? Math.max(0, 1 - (now - fall) / 9) : .12F * (float) CrimsonBolt.chance(bolt.beat);
        clouds(bolt, center, 2.1, 6.4 * grow, 34, seed, now, fade, lit);
        bolt.orbit(center.add(0, -.6, 0), EAST, SOUTH, 2 * grow, now * .12, 5.2, seed + bolt.beat, .08, .035, fade);
        bolt.orbit(center.add(0, -.3, 0), EAST, SOUTH, 3.4 * grow, -now * .09, 4.4, seed + bolt.beat + 1, .09, .026, fade * .9F);
        bolt.flare(center, 2.3 * grow, CrimsonBolt.CRIMSON, fade * (.45F + .55F * lit));
        for (int i = 0; i < 3; i++) {
            double a = CrimsonBolt.chance(seed + bolt.beat * 3 + i) * Mth.TWO_PI, b = a + 1 + CrimsonBolt.noise(seed + bolt.beat + i);
            bolt.bolt(CrimsonBolt.polar(center.add(0, -.5, 0), 2 * grow, a), CrimsonBolt.polar(center.add(0, -.2, 0), 5.4 * grow, b), bolt.beat * 7 + i, .025, .12, fade, 2);
        }
    }

    /** Slow spiral of storm clouds around an eye. */
    static void clouds(CrimsonBolt bolt, Vec3 center, double inside, double outside, int count, long seed, float now, float alpha, float lit) {
        for (int i = 0; i < count; i++) {
            double place = Math.sqrt((i + .5) / count), r = Mth.lerp(place, inside, outside);
            double angle = i * 2.39996 + now * .022 * (1.6 - place);
            Vec3 at = CrimsonBolt.polar(center, r, angle).add(0, CrimsonBolt.noise(seed + i) * .9 + place * .8, 0);
            float flash = (float) Math.max(0, CrimsonBolt.noise(seed * 3 + i * 5L + bolt.beat / 2) - .72) * 1.8F;
            bolt.puff(at, (1.1 + .7 * CrimsonBolt.chance(seed + i * 3L)) * (outside * .24), alpha * .6F, alpha * (.05F + lit * .5F + flash));
        }
    }

    private void strike(CrimsonBolt bolt, Vec3 at, float age) {
        boolean great = style == CrimsonCue.JUDGMENT_BOLT;
        float life = great ? 17 : style == CrimsonCue.BLOW_BOLT ? 9 : 11;
        // It is reborn twice before it dies, like a real discharge.
        float alpha = Math.max(0, 1 - age / life), flicker = age < 2 ? 1 : .55F + .45F * (float) CrimsonBolt.noise(seed + (long) (age / 1.4));
        long shape = seed + (long) (age / 2.6) * 7;
        double width = great ? .15 : style == CrimsonCue.ECHO_BOLT ? .07 : style == CrimsonCue.STORM_BOLT ? .055 : .034;
        Vec3 top = at.add(source);
        if (alpha > 0) {
            bolt.bolt(top, at, shape, width * (.45 + .55 * alpha), great ? .035 : .055, alpha * flicker, great ? 7 : 4);
            if (great) {
                column(bolt, top, at, age);
                for (int i = 0; i < 4; i++) {
                    Vec3 shift = CrimsonBolt.polar(Vec3.ZERO, .7 + .5 * CrimsonBolt.chance(seed + i), i * 1.57 + age * .3);
                    bolt.bolt(top.add(shift), at.add(shift.scale(1.6)), shape + i * 3 + 1, .045, .05, alpha * flicker, 3);
                }
            } else if (style != CrimsonCue.BLOW_BOLT) {
                bolt.bolt(top, at, shape + 1, width * .4, .08, alpha * flicker * .8F, 2);
            }
        }
        float wave = CrimsonScene.out(age / (great ? 11 : 7)), fade = Math.max(0, 1 - age / (great ? 18 : 10));
        bolt.wave(at, radius * (.2 + (great ? 1.15 : .95) * wave), radius * .45, CrimsonBolt.CRIMSON, fade);
        if (great) { bolt.wave(at.add(0, .5, 0), radius * 1.5 * CrimsonScene.out(age / 14), 1.1, CrimsonBolt.ROSE, fade * .5F); }
        bolt.flare(at.add(0, .3, 0), (great ? 5.2 : 1.9 * radius / 2) * (.4 + .6 * wave), CrimsonBolt.CRIMSON, fade * .7F);
        bolt.flare(at.add(0, .3, 0), (great ? 2.4 : .8) * alpha, CrimsonBolt.HOT, alpha);
        int roots = great ? 15 : style == CrimsonCue.BLOW_BOLT ? 4 : 7;
        float glow = Math.max(0, 1 - age / (great ? 44 : 17));
        for (int i = 0; i < roots; i++) {
            double angle = i * Mth.TWO_PI / roots + .4 * CrimsonBolt.noise(seed + i * 3L);
            Vec3 tip = CrimsonBolt.polar(at, radius * wave * (.55 + .5 * CrimsonBolt.chance(seed + i * 5L)), angle);
            // The roots stay burnt in the ground, so they do not change shape.
            bolt.bolt(at, tip, seed + i * 11L, (great ? .034 : .018) * glow, .11, glow * glow, great ? 3 : 1, true);
        }
        bolt.sparks(at, UP, age, great ? 24 : 12, seed, great ? 46 : style == CrimsonCue.BLOW_BOLT ? 10 : 18, great ? .75 : .36);
    }

    /** Body of light around the great bolt. */
    private void column(CrimsonBolt bolt, Vec3 top, Vec3 at, float age) {
        double wide = 2.3 * Math.max(0, 1 - age / 12);
        if (wide <= .02) { return; }
        float alpha = Math.max(0, 1 - age / 12);
        Vec3 side = top.subtract(at).cross(bolt.eye().subtract(at)).normalize();
        beam(bolt.shade(), top, at, side, wide * 1.2, CrimsonBolt.SHADE, alpha * .4F);
        var glow = bolt.glow().twoSided();
        beam(glow, top, at, side, wide * 1.5, CrimsonBolt.DEEP, alpha * .8F);
        beam(glow, top, at, side, wide * .6, CrimsonBolt.CRIMSON, alpha);
        beam(glow, top, at, side, wide * .24, CrimsonBolt.HOT, alpha);
    }

    /** The light dies towards both ends, so that the ground does not cut it in a straight line. */
    private static void beam(ArcaneMesh mesh, Vec3 top, Vec3 at, Vec3 side, double wide, int color, float alpha) {
        double tall = top.distanceTo(at);
        Vec3 high = top.lerp(at, .2), low = at.lerp(top, Math.min(.4, 1.8 / tall));
        CrimsonBolt.edge(mesh, top, side, wide, 0, high, side, wide, alpha, color);
        CrimsonBolt.edge(mesh, high, side, wide, alpha, low, side, wide, alpha, color);
        CrimsonBolt.edge(mesh, low, side, wide, alpha, at, side, wide, 0, color);
    }
}
