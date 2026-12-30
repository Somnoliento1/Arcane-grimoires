package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.SaberView.Brush;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleUnaryOperator;

import static com.arcanegrimoires.client.vfx.SaberView.GOLD;
import static com.arcanegrimoires.client.vfx.SaberView.PALE;
import static com.arcanegrimoires.client.vfx.SaberView.WHITE;
import static com.arcanegrimoires.client.vfx.SaberView.across;
import static com.arcanegrimoires.client.vfx.SaberView.ease;
import static com.arcanegrimoires.client.vfx.SaberView.outCubic;

/**
 * The shapes that the light of Excalibur takes, in the hands of Saber or of a player: flames with a hard edge that point the way
 * they run, one color inside the other from an orange rim to a white core. They are painted, so they are as golden at midday as
 * at night, and only what glows around them is light.
 */
final class ExcaliburLight {
    static final int RIM = 0xFF8A14, FLAME = 0xFFC02E, YELLOW = 0xFFE26A, CORE = 0xFFFBEA;
    static final Vec3 EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    /** Each color of a flame: how wide it is, how opaque, and how much it bites into the next one. */
    private static final int[] COLORS = {RIM, FLAME, YELLOW, CORE};
    private static final double[] WIDTHS = {1, .8, .56, .32}, BITES = {.46, .42, .5, .7};
    private static final float[] ALPHAS = {.88F, .95F, .97F, 1};

    private ExcaliburLight() {}

    /**
     * One color of a flame along a straight line. The teeth of its edge lean forward and run with it.
     * @param side to where it is wide
     * @param half half its width, for a distance from the start
     * @param tooth length of a tooth, and bite how far it stands out, as a part of the width
     * @param run how far the teeth have gone
     */
    static void flame(ArcaneMesh mesh, Vec3 from, Vec3 way, Vec3 side, double length, DoubleUnaryOperator half, double tooth, double bite, double run,
                      int seed, int color, DoubleUnaryOperator alpha) {
        if (length < .02) return;
        for (int hand = -1; hand <= 1; hand += 2) {
            double gone = run + (hand > 0 ? tooth * .43 : 0);
            long first = (long) Math.floor(-gone / tooth) - 1;
            for (long k = first; ; k++) {
                double start = k * tooth + gone, end = start + tooth;
                if (start >= length) break;
                if (end <= 0) continue;
                int id = (int) (k * 7 + hand * 3 + seed * 101);
                double peak = start + tooth * (.72 + .24 * AshFire.noise(id)), stands = bite * (.25 + 1.1 * AshFire.noise(id + 5000));
                double a = Math.max(0, start), b = Mth.clamp(peak, a, length), c = Math.min(length, end);
                Vec3 middleA = from.add(way.scale(a)), middleB = from.add(way.scale(b)), middleC = from.add(way.scale(c));
                Vec3 edgeA = middleA.add(side.scale(hand * half.applyAsDouble(a))), edgeC = middleC.add(side.scale(hand * half.applyAsDouble(c)));
                Vec3 tip = middleB.add(side.scale(hand * half.applyAsDouble(b) * (1 + stands)));
                float alphaA = (float) alpha.applyAsDouble(a), alphaB = (float) alpha.applyAsDouble(b), alphaC = (float) alpha.applyAsDouble(c);
                mesh.shaded(middleA, color, alphaA, middleB, color, alphaB, tip, color, alphaB, edgeA, color, alphaA);
                mesh.shaded(middleB, color, alphaB, middleC, color, alphaC, edgeC, color, alphaC, tip, color, alphaB);
            }
        }
    }

    /** A whole flame, always wide for whoever looks. @param layers how many of its colors, from the core outwards */
    static void blaze(Brush brush, Vec3 from, Vec3 way, double length, DoubleUnaryOperator half, double tooth, double run, int seed, int layers, DoubleUnaryOperator alpha) {
        Vec3 side = way.cross(brush.eye().subtract(from));
        if (side.lengthSqr() < 1.0E-6) return;
        blaze(brush, from, way, side.normalize(), length, half, tooth, run, seed, layers, alpha);
    }

    static void blaze(Brush brush, Vec3 from, Vec3 way, Vec3 side, double length, DoubleUnaryOperator half, double tooth, double run, int seed, int layers, DoubleUnaryOperator alpha) {
        for (int i = COLORS.length - layers; i < COLORS.length; i++) {
            double wide = WIDTHS[i], solid = ALPHAS[i];
            flame(brush.colors(), from, way, side, length, s -> wide * half.applyAsDouble(s), tooth * (1 + .22 * (i % 3)), BITES[i], run * (1 + .16 * i), seed * 4 + i, COLORS[i],
                    s -> solid * alpha.applyAsDouble(s));
        }
        flame(brush.mesh(), from, way, side, length, s -> .4 * half.applyAsDouble(s), tooth * 1.4, .5, run * 1.4, seed * 4 + 9, WHITE, s -> .4 * alpha.applyAsDouble(s));
    }

    /** A ring that bites outwards all around, smooth on the inside. */
    static void thorns(ArcaneMesh mesh, Vec3 center, Vec3 u, Vec3 v, double inner, double outer, double spike, int count, double turn, int seed, int color, float inside, float rim) {
        if (outer <= 0 || inside <= 0 && rim <= 0) return;
        double step = Mth.TWO_PI / count;
        for (int i = 0; i < count; i++) {
            double a = turn + i * step, b = a + step * (.3 + .4 * AshFire.noise(seed + i)), c = a + step;
            double far = outer + spike * (.2 + 1.1 * AshFire.noise(seed + i + 300));
            Vec3 innerA = ArcaneMesh.radial(center, u, v, inner, a), innerB = ArcaneMesh.radial(center, u, v, inner, b), innerC = ArcaneMesh.radial(center, u, v, inner, c);
            Vec3 tip = ArcaneMesh.radial(center, u, v, far, b);
            mesh.shaded(innerA, color, inside, innerB, color, inside, tip, color, rim, ArcaneMesh.radial(center, u, v, outer, a), color, rim);
            mesh.shaded(innerB, color, inside, innerC, color, inside, ArcaneMesh.radial(center, u, v, outer, c), color, rim, tip, color, rim);
        }
    }

    /** One wave of light over the ground: yellow discs with a white rim that tears as it opens. @param age from 0 to 1 */
    static void burst(Brush brush, Vec3 floor, double size, double age, int seed, float power) {
        burst(brush, floor, EAST, SOUTH, size, age, seed, power);
    }

    static void burst(Brush brush, Vec3 center, Vec3 u, Vec3 v, double size, double age, int seed, float power) {
        if (age <= 0 || age >= 1 || power <= 0) return;
        double open = size * outCubic(age), thick = size * .3 * (1 - age);
        float left = power * (float) (1 - age * age);
        int count = 20 + (int) (size * 2.4);
        thorns(brush.colors(), center, u, v, Math.max(0, open - thick * 1.9), open, size * .13, count, seed, seed, RIM, 0, .75F * left);
        thorns(brush.colors(), center, u, v, Math.max(0, open - thick * 1.1), open - thick * .16, size * .1, count, seed + .1, seed + 40, YELLOW, .15F * left, .9F * left);
        thorns(brush.mesh(), center, u, v, Math.max(0, open - thick * .5), open - thick * .25, size * .1, count, seed + .1, seed + 40, WHITE, 0, left);
    }

    /** Thin straight lines that leave a point over the ground, every one with its own length. */
    static void rays(Brush brush, Vec3 center, Vec3 u, Vec3 v, double from, double to, int count, double turn, int seed, float power) {
        if (power <= 0) return;
        for (int i = 0; i < count; i++) {
            double angle = turn + (i + .7 * AshFire.noise(seed + i)) * Mth.TWO_PI / count, far = Mth.lerp(.35 + .65 * AshFire.noise(seed + i + 90), from, to);
            Vec3 way = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, angle), side = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, angle + Mth.HALF_PI).scale(.03 + .1 * AshFire.noise(seed + i + 170));
            Vec3 start = center.add(way.scale(from)), end = center.add(way.scale(far)), widest = start.lerp(end, .25);
            for (var mesh : new ArcaneMesh[]{brush.colors(), brush.mesh()}) {
                mesh.shaded(start, YELLOW, 0, widest.add(side), YELLOW, power, end, PALE, .5F * power, widest.subtract(side), YELLOW, power);
            }
        }
    }

    /**
     * The ground and the air while somebody calls the light: everything around is golden, waves leave their feet and embers rise.
     * @param gathered from 0 to 1, how much of it is there
     * @param grown from 0 to 1, how much the sword already has
     */
    static void gather(Brush brush, Vec3 floor, Vec3 heel, Vec3 way, double length, float now, float gathered, float grown) {
        if (gathered <= 0) return;
        double beat = 1 + .05 * Math.sin(now * .9);
        brush.colors().glowDisc(floor, EAST, SOUTH, (4 + 6.5 * grown) * beat, RIM, .62F * gathered);
        brush.mesh().glowDisc(floor.add(0, .01, 0), EAST, SOUTH, (2.4 + 4 * grown) * beat, GOLD, .55F * gathered);
        for (int i = 0; i < 3; i++) {
            double wide = (1.1 + .75 * i) * (1 + .9 * grown) * beat;
            thorns(brush.colors(), floor.add(0, .02 + .004 * i, 0), EAST, SOUTH, wide * .72, wide, .3 + .35 * grown, 22 + 7 * i, now * (.02 + .012 * i) * (i == 1 ? -1 : 1), 60 + i * 31 + (int) (now / 3) * 13 % 97,
                    i == 0 ? CORE : i == 1 ? YELLOW : FLAME, .1F * gathered, (.75F - .15F * i) * gathered);
        }
        for (int i = 0; i < 2; i++) {
            double run = (now / 15 + i * .5) % 1;
            burst(brush, floor.add(0, .04, 0), 4 + 5.5 * grown, run, 11 + i * 50 + (int) Math.floor(now / 15 + i * .5), .5F * gathered * (.3F + .7F * grown));
        }
        // It rises from the ground in tongues, higher near the one who calls it.
        for (int i = 0; i < 26; i++) {
            double life = (now * (.045 + .03 * AshFire.noise(i)) + AshFire.noise(i + 30)) % 1, angle = i * 2.39996, far = (.9 + 1.9 * Math.sqrt(AshFire.noise(i + 60))) * (1 + .8 * grown);
            Vec3 foot = floor.add(Math.cos(angle) * far, 0, Math.sin(angle) * far);
            double tall = (.5 + 1.5 * AshFire.noise(i + 90)) * (.5 + 1.1 * grown);
            // Not on the face of whoever looks.
            float light = gathered * (float) (Math.sin(Math.PI * life) * Mth.clamp((foot.add(0, .8, 0).distanceTo(brush.eye()) - 1.5) / 1.5, 0, 1));
            blaze(brush, foot.add(0, tall * .7 * life, 0), new Vec3(-Math.cos(angle) * .1, 1, -Math.sin(angle) * .1).normalize(), tall * (.5 + .5 * life),
                    s -> .11 * Math.sin(Math.PI * Math.min(1, .12 + .88 * s / tall)), .5, now * .16, i, 3, s -> .85 * light * Math.min(1, (tall - s) * 3));
        }
        if (heel == null || grown <= 0) return;
        for (int i = 0; i < 4; i++) {
            // And goes to the sword.
            double turn = i * Mth.HALF_PI + now * .16;
            Vec3 at = heel.add(way.scale(.35 * length));
            brush.path(u -> floor.add(0, .1, 0).lerp(at, u * u).add(ArcaneMesh.radial(Vec3.ZERO, EAST, SOUTH, (2.9 + 1.5 * grown) * Math.pow(1 - u, 1.4) + .25, turn + u * 5)),
                    26, .16, i % 2 == 0 ? CORE : GOLD, .75F * gathered * grown, u -> Math.sin(Math.PI * Math.min(1, u + .04)));
        }
    }

    /** The light in the sword: as narrow as the steel at the hilt, and closed in a point that reaches the sky. */
    static void blade(Brush brush, Vec3 heel, Vec3 way, double length, double wide, float now, float power) {
        if (power <= 0 || length < .2) return;
        // A bit in front of the steel, that is lost in it.
        heel = heel.add(brush.eye().subtract(heel).normalize().scale(.16));
        final Vec3 hilt = heel;
        double beat = 1 + .05 * Math.sin(now * 1.3) + .04 * Math.sin(now * 2.9);
        DoubleUnaryOperator half = s -> .5 * wide * beat * Math.min(1, .1 + .9 * Math.pow(s / Math.min(9, length * .6), .75)) * Math.min(1, Math.pow(Math.max(0, length - s) / Math.min(11, length * .55), .7));
        brush.shaft(heel, heel.add(way.scale(length)), RIM, 24, u -> 5.2 * half.applyAsDouble(u * length) + .3, u -> .34 * power * Math.min(1, .3 + u * 6));
        // The guard and the start of the steel can be seen through it.
        blaze(brush, heel, way, length, half, 1.1 + .05 * length, now * .85, 3, 4, s -> power * Math.min(1, .08 + .6 * s));
        // White strands braided around it.
        Vec3 side = across(way), other = way.cross(side);
        for (int i = 0; i < 5; i++) {
            double turn = i * Mth.TWO_PI / 5 - now * .24;
            brush.path(u -> {
                double s = length * .8 * u, angle = turn + s * .55, open = 1.5 * half.applyAsDouble(s) + .06;
                return hilt.add(way.scale(s)).add(side.scale(Math.cos(angle) * open)).add(other.scale(Math.sin(angle) * open));
            }, 40, .07 + .035 * wide, i % 2 == 0 ? CORE : YELLOW, .9F * power, u -> Math.sin(Math.PI * Math.min(1, .05 + u)));
        }
        for (int i = 0; i < 30; i++) {
            // Sparks that it throws to the sides.
            double life = (now * (.05 + .04 * AshFire.noise(i)) + AshFire.noise(i + 40)) % 1, angle = i * 2.39996, s = length * (.05 + .75 * AshFire.noise(i + 80));
            Vec3 out = side.scale(Math.cos(angle)).add(other.scale(Math.sin(angle)));
            Vec3 at = heel.add(way.scale(s + 2.5 * life)).add(out.scale(half.applyAsDouble(s) + wide * 1.1 * life));
            brush.stroke(at, at.add(way.scale(.5)).add(out.scale(.3)), .08, i % 3 == 0 ? CORE : FLAME, 0, power * (float) Math.sin(Math.PI * life));
        }
        brush.glow(heel.add(way.scale(.6)), (1.1 + .5 * wide) * beat, GOLD, .7F * power);
        brush.glow(heel.add(way.scale(.4)), (.4 + .18 * wide) * beat, WHITE, .8F * power);
    }

    /** What the sword leaves in the air when it comes down: a fan from where it was to where it is. @param angles in radians above the aim */
    static void fan(Brush brush, Vec3 heel, Vec3 aim, Vec3 up, double from, double to, double length, float power) {
        if (power <= 0 || from - to < .01) return;
        int steps = Mth.ceil((from - to) / .07);
        for (int i = 0; i < steps; i++) {
            double a = Mth.lerp(i / (double) steps, from, to), b = Mth.lerp((i + 1.0) / steps, from, to);
            float alphaA = power * i / steps, alphaB = power * (i + 1) / steps;
            Vec3 wayA = aim.scale(Math.cos(a)).add(up.scale(Math.sin(a))), wayB = aim.scale(Math.cos(b)).add(up.scale(Math.sin(b)));
            double farA = length * (.86 + .14 * AshFire.noise(i * 3 + 7)), farB = length * (.86 + .14 * AshFire.noise(i * 3 + 10));
            for (int band = 0; band < 3; band++) {
                double near = band == 0 ? .05 : band == 1 ? .3 : .62, end = band == 0 ? 1 : band == 1 ? .93 : .85;
                int color = band == 0 ? RIM : band == 1 ? FLAME : CORE;
                brush.colors().shaded(heel.add(wayA.scale(farA * near)), color, 0, heel.add(wayB.scale(farB * near)), color, 0, heel.add(wayB.scale(farB * end)), color, .8F * alphaB, heel.add(wayA.scale(farA * end)), color, .8F * alphaA);
            }
        }
    }

    /** Where the beam ends: a white blow, a star, and a pillar that opens the sky. @param ground whether there is some to stand on */
    static void impact(Brush brush, Vec3 at, Vec3 floor, Vec3 axis, float age, float power, int seed) {
        if (age < 0 || power <= 0) return;
        Vec3 back = axis.reverse(), side = across(axis), up = side.cross(axis);
        float flash = (float) Math.exp(-age * .42) * power;
        Vec3 near = at.add(back.scale(.6));
        brush.paint().glow(near, 6.5 * outCubic(age / 3 + .3), YELLOW, .95F * flash);
        brush.glow(near, 5 * outCubic(age / 3 + .3), WHITE, flash);
        Vec3 look = brush.eye().subtract(near).normalize(), wide = across(look), tall = look.cross(wide);
        if (age < 9) {
            float left = power * (1 - ease(age / 9));
            for (int i = 0; i < 22; i++) {
                // Petals of light and shadow.
                double angle = i * Mth.TWO_PI / 22 + .2 * AshFire.noise(seed + i), far = (3 + 5.5 * AshFire.noise(seed + i + 50)) * outCubic((age + 1) / 5);
                Vec3 way = ArcaneMesh.radial(Vec3.ZERO, wide, tall, 1, angle), open = ArcaneMesh.radial(Vec3.ZERO, wide, tall, .32 * far * .3, angle + Mth.HALF_PI);
                Vec3 middle = near.add(way.scale(far * .55));
                brush.colors().shaded(near, CORE, left, middle.add(open), YELLOW, .85F * left, near.add(way.scale(far)), RIM, .2F * left, middle.subtract(open), YELLOW, .85F * left);
            }
            double cut = 1 + 13 * outCubic((age + .5) / 3);
            left *= (float) Mth.clamp((near.distanceTo(brush.eye()) - 7) / 6, 0, 1);
            for (int sign = -1; sign <= 1; sign += 2) {
                brush.stroke(near, near.add(tall.scale(sign * cut)), .7 * left, WHITE, left, 0);
                brush.stroke(near, near.add(wide.scale(sign * cut * .7)), .4 * left, WHITE, left, 0);
            }
        }
        burst(brush, near, side, up, 6.5, age / 11, seed + 3, power);
        burst(brush, near, side, up, 4, (age - 2) / 9, seed + 4, power);
        for (int i = 0; i < 40; i++) {
            double angle = i * 2.39996, life = age / (14 + 12 * AshFire.noise(seed + i));
            if (life >= 1) continue;
            Vec3 out = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle))).add(back.scale(.3 + .9 * AshFire.noise(seed + i + 10))).normalize();
            Vec3 spark = near.add(out.scale(9 * outCubic(life) * (.4 + .6 * AshFire.noise(seed + i + 20)))).add(0, -4.5 * life * life, 0);
            brush.stroke(spark.subtract(out.scale(.7 * (1 - life))), spark, .12, i % 3 == 0 ? CORE : FLAME, 0, power * (float) (1 - life));
        }
        if (floor != null) pillar(brush, floor, age - 3, power, seed);
    }

    /** Ticks that the pillar stands. */
    static final float PILLAR = 30;

    static void pillar(Brush brush, Vec3 floor, float age, float power, int seed) {
        if (age <= 0 || age >= PILLAR || power <= 0) return;
        float opens = (float) outCubic(age / 6), closes = ease((age - 13) / (PILLAR - 13)), left = 1 - ease((age - 22) / (PILLAR - 22));
        double tall = 70 * outCubic(age / 9), wide = (.35 + 2.3 * opens) * (1 - .86 * closes) * power * (1 + .05 * Math.sin(age * 2.1));
        DoubleUnaryOperator half = s -> wide * (1 + 1.1 * Math.exp(-s * .55)) * (1 + .1 * Math.sin(s * .5 - age * .8));
        Vec3 sky = new Vec3(0, 1, 0);
        brush.paint().shaft(floor, floor.add(0, tall, 0), RIM, 16, u -> 5.4 * wide, u -> .42 * left * (1 - .7 * u));
        brush.shaft(floor, floor.add(0, tall, 0), GOLD, 16, u -> 7 * wide, u -> .3 * left * (1 - .8 * u));
        blaze(brush, floor, sky, tall, half, 3.4, age * 2.6, seed, 4, s -> left * Math.min(1, (tall - s) * .2) * (1 - .55 * s / 70));
        // Thick broken rings that it leaves on its way up.
        for (int i = 0; i < 5; i++) {
            float since = age - 2 - i * 2.2F;
            if (since <= 0) continue;
            double open = since / 21;
            if (open >= 1) continue;
            Vec3 at = floor.add(0, i == 0 ? .3 : 3.5 + 5.5 * i + since * .12, 0);
            double far = wide + (i == 0 ? 9 : 4.5 + .9 * i) * outCubic(open), thick = (1.5 - .12 * i) * (1 - open);
            float shown = power * (float) (1 - open) * .95F;
            thorns(brush.colors(), at, EAST, SOUTH, far - thick, far, .7, 26, i * 1.7 + since * .02, seed + i * 60, FLAME, 0, .8F * shown);
            thorns(brush.colors(), at.add(0, .05, 0), EAST, SOUTH, far - thick * .6, far - thick * .12, .5, 26, i * 1.7 + since * .02, seed + i * 60, CORE, .25F * shown, shown);
            // The same ring standing, so that it is also seen from its height.
            standing(brush.colors(), at, far - thick * .3, thick * .8, 30, seed + i * 60, shown);
        }
        burst(brush, floor.add(0, .08, 0), 10, age / 14, seed + 8, power);
        rays(brush, floor.add(0, .1, 0), EAST, SOUTH, 1.5, 12 * opens, 34, seed, seed, power * left * (1 - closes));
    }

    /** A broken wall in a circle, white above and golden below. */
    private static void standing(ArcaneMesh mesh, Vec3 center, double radius, double tall, int count, int seed, float alpha) {
        double step = Mth.TWO_PI / count;
        for (int i = 0; i < count; i++) {
            double a = i * step, b = a + step * .5, c = a + step, peak = tall * (.35 + .9 * AshFire.noise(seed + i));
            Vec3 lowA = ArcaneMesh.radial(center, EAST, SOUTH, radius, a), lowB = ArcaneMesh.radial(center, EAST, SOUTH, radius, b), lowC = ArcaneMesh.radial(center, EAST, SOUTH, radius, c);
            Vec3 rise = new Vec3(0, tall * .3, 0), top = new Vec3(0, peak, 0), under = new Vec3(0, -tall * .3, 0);
            mesh.shaded(lowA.add(under), RIM, 0, lowB.add(under), RIM, 0, lowB.add(top), CORE, alpha, lowA.add(rise), YELLOW, .9F * alpha);
            mesh.shaded(lowB.add(under), RIM, 0, lowC.add(under), RIM, 0, lowC.add(rise), YELLOW, .9F * alpha, lowB.add(top), CORE, alpha);
        }
    }
}
