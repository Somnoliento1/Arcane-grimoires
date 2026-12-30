package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleUnaryOperator;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

/** The board modelled in blender/abismo.py and the wave that breaks beside the one who rides it. */
final class SurfModels {
    /** Height of the deck over the ground while dashing. */
    static final float DASH_RISE = .94F;
    static final double BOARD_LENGTH = 1.22;
    private static final Look DECK = new Look(0x06304F, 0x2A9CC0, .97, 1, 1.5, 3, 0, 0, .35);
    private static final Look HULL = new Look(0x072B49, 0x1B86AE, .97, 1, 2, 2, 0, 0, 0);
    private static final Look RAIL = new Look(LUMEN, FOAM, 1, 1, 1, 1, .02, 0, 1);
    // Sections across the wave, from the foot in front of the board to the back of the crest. x goes away from the rider.
    private static final double[][] CALM = {{-1.75, 0}, {-1.15, .26}, {-.45, .74}, {.25, .82}, {.95, .84}, {1.5, .72}, {1.95, .52}, {2.3, .30}, {2.6, .14}, {2.85, .03}};
    private static final double[][] CURL = {{-1.75, 0}, {-1.15, .24}, {-.45, .72}, {.30, .82}, {1.08, 1.14}, {1.60, 1.85}, {1.52, 2.62}, {.98, 2.98}, {.52, 2.72}, {.40, 2.36}};
    private static final double[][] BACK = {{.98, 2.98}, {1.55, 2.92}, {2.08, 2.35}, {2.42, 1.45}, {2.75, .60}, {3.1, 0}};

    private SurfModels() {}

    static void board(AbyssWater water, Vec3 at, Vec3 forward, double bank, double pitch, double size, double alpha) {
        var frame = Frame.of(at, forward, UP, size).nod(0, 0, pitch).roll(bank);
        var parts = AbyssModel.get(AbyssModel.BOARD);
        water.model(parts.get("hull"), frame, HULL, false, p -> alpha, true);
        water.model(parts.get("deck"), frame, DECK, true, p -> alpha, true);
        water.model(parts.get("blade"), frame, HULL.tint(TEAL, LUMEN), false, p -> alpha, true);
        water.model(parts.get("rail"), frame, RAIL, true, p -> alpha * (.8 + .2 * Math.sin(water.time * .2)), true);
        // The circle of the grimoire on the deck, and runes that light up one after the other.
        water.decal(frame.point(0, .085, -.12), frame.x(), frame.z(), size * .20, RING, LUMEN, alpha * .9, true);
        for (int i = 0; i < 6; i++) {
            double z = i < 3 ? -.80 + i * .16 : .22 + (i - 3) * .17, beat = .35 + .65 * Math.pow(.5 + .5 * Math.sin(water.time * .22 - i * .9), 2);
            water.decal(frame.point(0, .088 + .10 * Math.max(0, z - .3), z), frame.x(), frame.z(), size * .075, STAR, LUMEN, alpha * beat, true);
        }
    }

    private static Vec3 section(double[][] a, double t) {
        t = Mth.clamp(t, 0, 1) * (a.length - 1);
        int i = Math.min(a.length - 2, (int) t);
        double f = t - i;
        double[] p = a[Math.max(0, i - 1)], q = a[i], r = a[i + 1], s = a[Math.min(a.length - 1, i + 2)];
        return new Vec3(spline(p[0], q[0], r[0], s[0], f), Math.max(0, spline(p[1], q[1], r[1], s[1], f)), 0);
    }

    private static double spline(double p, double q, double r, double s, double t) {
        return .5 * (2 * q + (r - p) * t + (2 * p - 5 * q + 4 * r - s) * t * t + (3 * q - p - 3 * r + s) * t * t * t);
    }

    /** How much the wave has broken at a distance ahead of the rider: it opens in front and falls apart far behind. */
    private static double curl(double z) { return ease((1.7 - z) / 1.9) * ease((z + 5.6) / 2.6); }
    private static double swell(double z) { return ease((2.9 - z) / 1.6) * ease((z + 6.6) / 3.4); }

    /** @param grown from 0 to 1, how much of the wave has risen */
    static void wave(AbyssWater water, Vec3 at, Vec3 forward, double bank, double age, double grown, double alpha) {
        var f = Frame.of(at, forward, UP, 1).roll(bank * .35);
        double front = 2.9, back = -6.6;
        Patch face = (u, v) -> {
            double z = Mth.lerp(u, front, back), c = curl(z) * grown, s = swell(z) * (.25 + .75 * grown);
            Vec3 p = section(CALM, v).lerp(section(CURL, v), c);
            double ripple = .045 * Math.sin(z * 3.1 + age * .55 + v * 4) * Math.sin(Math.PI * Math.min(1, v * 1.2));
            return f.point(p.x + ripple, p.y * s + ripple, z + .35 * v * v * c);
        };
        Patch spine = (u, v) -> {
            double z = Mth.lerp(u, front, back), c = curl(z) * grown, s = swell(z) * (.25 + .75 * grown);
            Vec3 flat = section(CALM, .78 + .22 * v), p = flat.lerp(section(BACK, v), c);
            return f.point(p.x, p.y * s, z + .35 * .6 * (1 - v) * c);
        };
        Field ends = (u, v) -> alpha * ease(u * 7) * ease((1 - u) * 3.2);
        water.sheet(40, 10, spine, WATER.tile(6, 2).flow(.05, .06).dense(.62, .95), ends);
        water.sheet(40, 22, face, WATER.tile(6, 3).flow(.07, -.10).dense(.50, .95).lit(.8), ends);
        // Foam: the lip that falls, the foot of the wave and the streaks that climb its face.
        Field breaking = (u, v) -> { double z = Mth.lerp(u, front, back); return ends.at(u, v) * ease(curl(z) * grown * 1.8) * (.92 - .25 * v); };
        DoubleUnaryOperator torn = u -> .75 + .25 * Math.sin(u * 41 + age * .25) + .18 * Math.sin(u * 67 - age * .4);
        water.lace(48, (u, v) -> face.at(u, .95 + .05 * v).add(f.way(-.12 * v, -.62 * v * torn.applyAsDouble(u) * Math.pow(curl(Mth.lerp(u, front, back)) * grown, 2), 0)), 10, .05, breaking);
        water.lace(48, (u, v) -> face.at(u, .95 - .20 * v * torn.applyAsDouble(u)), 10, .05, breaking);
        water.lace(48, (u, v) -> face.at(u, .06 * (1 + .5 * Math.sin(u * 29 + age * .3)) + .13 * v * torn.applyAsDouble(u)).add(f.way(0, .035, 0)), 9, .08, (u, v) -> ends.at(u, v) * .8);
        water.lace(48, (u, v) -> face.at(u, .06 * (1 + .5 * Math.sin(u * 29 + age * .3)) * (1 - v)).add(f.way(-.35 * v * torn.applyAsDouble(u), .035, 0)), 9, .08, (u, v) -> ends.at(u, v) * .8);
        water.flecks(30, 6, (u, v) -> face.at(u, .15 + .6 * v).add(f.way(-.015, .02, 0)), 5, 2, .07, -.10, (u, v) -> ends.at(u, v) * .55 * hill(.1 + .8 * v));
        // The wake: two arms of foam that open behind of the board.
        for (int side = -1; side < 2; side += 2) {
            int turn = side;
            water.lace(24, (u, v) -> {
                double z = -1 - 5.4 * u, out = .10 + .75 * u + v * (.16 + .30 * u) * torn.applyAsDouble(u);
                return face.at((front - z) / (front - back), Mth.clamp(.40 + turn * out * .22, 0, 1)).add(0, .04, 0);
            }, 6, .12, (u, v) -> alpha * grown * AbyssWater.ease(u * 6) * (1 - u) * .8);
        }
        for (int i = 0; i < 34; i++) {
            double t = Mth.frac(age * (.045 + .03 * noise(i)) + noise(i + 90)), u = .22 + .52 * noise(i * 3 + (int) (age * .045 + noise(i + 90)) * 7);
            Vec3 lip = face.at(u, i % 3 == 0 ? .05 : .86);
            Vec3 drop = lip.add(f.way((i % 3 == 0 ? -.8 : .5) * t, 1.5 * t - 2.3 * t * t, -1.4 * t));
            water.sprite(drop, .05 + .07 * noise(i + 5), i % 4 == 0 ? BUBBLE : DROP, i % 2 == 0 ? FOAM : SHALLOW, alpha * grown * (1 - t) * 1.3);
        }
        for (int i = 0; i < 7; i++) {
            double t = Mth.frac(age * .05 + i / 7.0);
            water.sprite(face.at(.30 + .07 * i, .84).add(f.way(.2, .3 * t, -.8 * t)), .22 + .35 * t, VAPOUR, FOAM, alpha * grown * hill(t) * .30);
        }
        for (int i = 0; i < 10; i++) { water.glow(face.at(.2 + .06 * i, .30 + .28 * noise(i * 7)), .12, i % 3 == 0 ? VIOLET : LUMEN, alpha * grown * (.35 + .35 * Math.sin(age * .2 + i))); }
    }
}
