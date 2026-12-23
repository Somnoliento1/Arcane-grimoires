package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** Phoenix anatomy: a jointed wing with primaries, secondaries and coverts, each feather burning at the tip. */
final class PhoenixFeathers {
    record Frame(Vec3 root, Vec3 side, Vec3 up, Vec3 back) {
        Vec3 point(double x, double y, double z) { return root.add(side.scale(x)).add(up.scale(y)).add(back.scale(z)); }
    }

    /** Shoulder, elbow, wrist and fingertip of one wing at one instant. */
    private record Arm(Vec3 shoulder, Vec3 elbow, Vec3 wrist, Vec3 finger, Vec3 out, Vec3 down, Vec3 back) {
        Vec3 along(double t) {
            if (t < .34) { return shoulder.lerp(elbow, t / .34); }
            return t < .72 ? elbow.lerp(wrist, (t - .34) / .38) : wrist.lerp(finger, (t - .72) / .28);
        }
    }

    private static final int FLIGHT_FEATHERS = 17, COVERTS = 11;

    private PhoenixFeathers() {}

    static void wings(AshFire ash, Frame frame, double time, double spread, double size, double strength, double dissolve) {
        for (int side = -1; side <= 1; side += 2) {
            Arm arm = arm(frame, side, time, spread, size);
            double solid = strength * (1 - smooth(dissolve * 1.6));
            flightFeathers(ash, arm, side, time, spread, size, strength, dissolve);
            coverts(ash, arm, side, time, size, solid);
            if (solid > .02) {
                ash.strip(arm::along, 12, t -> (.27 - .17 * t) * size, t -> .95 - .28 * t, t -> solid * ash.near(arm.along(t)));
            }
            shed(ash, arm, side, time, size, strength, dissolve);
        }
    }

    private static Arm arm(Frame frame, int side, double time, double spread, double size) {
        double beat = Math.sin(time * .19), late = Math.sin(time * .19 - .75), last = Math.sin(time * .19 - 1.35);
        double closed = 1 - spread;
        Vec3 shoulder = frame.point(side * .13 * size, .04 * size, .02);
        Vec3 elbow = bone(frame, shoulder, side, .58 + .26 * beat + .30 * closed, .30 + .75 * closed, .92 * size);
        Vec3 wrist = bone(frame, elbow, side, .40 + .34 * late - .22 * closed, -.10 + .85 * closed, 1.18 * size);
        Vec3 finger = bone(frame, wrist, side, -.02 + .42 * last - .95 * closed, .06 + .50 * closed, .86 * size);
        Vec3 out = finger.subtract(shoulder).normalize();
        Vec3 down = frame.up.scale(-1).add(out.scale(out.dot(frame.up))).normalize();
        return new Arm(shoulder, elbow, wrist, finger, out, down, frame.back);
    }

    private static Vec3 bone(Frame frame, Vec3 from, int side, double lift, double sweep, double length) {
        double flat = Math.cos(lift) * length;
        return from.add(frame.side.scale(side * flat * Math.cos(sweep))).add(frame.up.scale(Math.sin(lift) * length))
                .add(frame.back.scale(flat * Math.sin(sweep)));
    }

    private static void flightFeathers(AshFire ash, Arm arm, int side, double time, double spread, double size,
                                       double strength, double dissolve) {
        for (int i = 0; i < FLIGHT_FEATHERS; i++) {
            double f = i / (FLIGHT_FEATHERS - 1.0);
            double gone = Mth.clamp(dissolve * 2.1 - (1 - f) * .9, 0, 1);
            if (gone >= .98) { continue; }
            Vec3 root = arm.along(.05 + .93 * f);
            double fan = Math.pow(f, 1.7) * (1.32 * spread + .12);
            double flutter = .07 * Math.sin(time * .34 - i * .55 + side * .2) + .05 * Math.sin(time * .83 + i * 1.9);
            Vec3 direction = arm.down.scale(Math.cos(fan)).add(arm.out.scale(Math.sin(fan) + .14))
                    .add(arm.back.scale(.20 + flutter)).normalize();
            double length = size * (.78 + 1.02 * Math.sin(Math.PI * (.16 + .62 * f))) * (1 - .55 * gone);
            double clear = strength * ash.near(root.add(direction.scale(length * .4))) * (1 - gone);
            Vec3 curl = arm.back.scale(length * (.16 + .5 * flutter)).add(arm.out.scale(length * .10));
            feather(ash, root, direction.scale(length), curl, arm.back, (.31 - .08 * f) * size, .96, .24, clear);
            if (i % 2 == 0 && clear > .05) {
                Vec3 tip = root.add(direction.scale(length * .84)).add(curl.scale(.72));
                ash.tongue(tip, direction.add(0, .55, 0), .52 * size, .17 * size, i + 5 * side, time, .60, clear * .85);
            }
        }
    }

    private static void coverts(AshFire ash, Arm arm, int side, double time, double size, double strength) {
        if (strength < .02) { return; }
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < COVERTS; i++) {
                double f = (i + row * .5) / COVERTS;
                Vec3 root = arm.along(f * .96 + .02).subtract(arm.back.scale(.025 * (row + 1)));
                double fan = Math.pow(f, 1.7) * 1.15;
                Vec3 direction = arm.down.scale(Math.cos(fan)).add(arm.out.scale(Math.sin(fan) + .2)).normalize();
                double length = size * (row == 0 ? .74 : .43) * (1 - .30 * f) * (1 + .05 * Math.sin(time * .3 + i));
                feather(ash, root, direction.scale(length), arm.back.scale(length * .1), arm.back,
                        size * (row == 0 ? .25 : .20), row == 0 ? .84 : 1, row == 0 ? .50 : .66,
                        strength * ash.near(root));
            }
        }
    }

    /** Broad vane with a rounded outline, a glowing shaft and a temperature that drops towards the tip. */
    static void feather(AshFire ash, Vec3 base, Vec3 shape, Vec3 curl, Vec3 normal, double width, double root, double tip, double alpha) {
        if (alpha < .02 || shape.lengthSqr() < .0004) { return; }
        Vec3 across = normal.cross(shape).normalize();
        int sections = 5;
        Vec3 lastMiddle = null, lastLeft = null, lastRight = null;
        int lastHot = 0, lastEdge = 0;
        float lastAlpha = 0;
        for (int i = 0; i <= sections; i++) {
            double t = i / (double) sections;
            double half = width * .5 * Math.min(1, .28 + t * 2.4) * Math.pow(1 - t * .97, .42);
            Vec3 middle = base.add(shape.scale(t)).add(curl.scale(t * t));
            Vec3 left = middle.subtract(across.scale(half * .72)).add(shape.scale(.05 * t)), right = middle.add(across.scale(half * 1.25)).subtract(shape.scale(.05));
            double warmth = Mth.lerp(t, root, tip);
            int hot = heat(warmth), edge = heat(warmth - .16);
            float strong = (float) (alpha * (1 - .22 * t));
            if (lastMiddle != null) {
                ash.pigment.shaded(lastLeft, lastEdge, lastAlpha * .88F, lastMiddle, lastHot, lastAlpha, middle, hot, strong, left, edge, strong * .88F);
                ash.pigment.shaded(lastMiddle, lastHot, lastAlpha, lastRight, lastEdge, lastAlpha * .80F, right, edge, strong * .80F, middle, hot, strong);
                ash.light.shaded(lastLeft, lastEdge, 0, lastMiddle, lastHot, lastAlpha * .34F, middle, hot, strong * .34F, left, edge, 0);
                ash.light.shaded(lastMiddle, lastHot, lastAlpha * .34F, lastRight, lastEdge, 0, right, edge, 0, middle, hot, strong * .34F);
                ash.pigment.line(lastMiddle, middle, normal, width * .085, heat(warmth + .22), strong);
            }
            lastMiddle = middle;
            lastLeft = left;
            lastRight = right;
            lastHot = hot;
            lastEdge = edge;
            lastAlpha = strong;
        }
    }

    /** Loose ash while the wings live, and a storm of it when they burn out. */
    private static void shed(AshFire ash, Arm arm, int side, double time, double size, double strength, double dissolve) {
        for (int i = 0; i < 7; i++) {
            double life = Mth.frac(time * .021 + i * .618 + side * .23);
            Vec3 from = arm.along(noise(i + 7)).add(arm.down.scale(size * (.5 + .7 * noise(i))));
            Vec3 at = from.add(arm.back.scale(life * .7)).add(.25 * Math.sin(time * .07 + i), -1.15 * life, .2 * Math.cos(time * .06 + i));
            double amount = strength * (1 - dissolve) * Math.sin(Math.PI * life) * ash.near(at);
            if (i % 2 == 0) { ash.flake(at, .055 * amount, i, time, .8 - life); }
            else { ash.ember(at, .028, .85 - .4 * life, amount); }
        }
        if (dissolve <= 0 || dissolve >= 1) { return; }
        for (int i = 0; i < 46; i++) {
            double f = noise(i + 100), born = (1 - f) * .42, life = (dissolve - born) / (1 - born);
            if (life <= 0) { continue; }
            Vec3 from = arm.along(f).add(arm.down.scale(size * 1.3 * noise(i + 200)));
            Vec3 at = from.add(arm.out.scale(life * .8 * noise(i))).add(arm.back.scale(life * (.2 + noise(i + 3))))
                    .add(.2 * Math.sin(time * .3 + i), life * (1.7 * noise(i + 5) - .5), 0);
            double amount = Math.sin(Math.PI * Math.min(1, life * .9 + .1)) * ash.near(at);
            if (i % 3 == 0) { ash.ember(at, .038, .9 - .5 * life, amount * strength); }
            else { ash.flake(at, .085 * amount, i, time * 1.4, .95 - life * 1.5); }
        }
    }
}
