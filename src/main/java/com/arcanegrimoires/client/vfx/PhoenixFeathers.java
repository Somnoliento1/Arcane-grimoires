package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

final class PhoenixFeathers {
    static final int RED = 0xF43F12, ORANGE = 0xFF791E, GOLD = 0xFFB841, WHITE = 0xFFF0AF;
    private static final int PRIMARIES = 10;

    record Frame(Vec3 root, Vec3 side, Vec3 up, Vec3 back) {
        Vec3 point(double x, double y, double z) { return root.add(side.scale(x)).add(up.scale(y)).add(back.scale(z)); }
    }

    private PhoenixFeathers() {}

    static void wings(ArcaneMesh mesh, Frame frame, float time, double spread, double size,
                      float light, double dissolve, Vec3 eye) {
        for (int side = -1; side <= 1; side += 2) {
            double strike = Math.sin(time * .19 + .72) * .27;
            Vec3 hinge = wingPoint(frame, side, 0, 0, 0, spread, size, strike);
            Vec3 wrist = wingPoint(frame, side, 1.8, .77, .21, spread, size, strike);
            Vec3 tip = wingPoint(frame, side, 3.68, 1.56, .42, spread, size, strike);
            if (dissolve < .52) {
                fireLayer(mesh, frame, side, time, spread, size, strike, light * (1 - (float) (dissolve * 1.9)), eye);
                mesh.ribbon(t -> hinge.lerp(tip, t).lerp(wrist, Math.sin(t * Math.PI) * .38), 9, frame.back,
                        .13 * size, ORANGE, GOLD, light * (1 - (float) dissolve) * .57F);
            }
            for (int index = 0; index < PRIMARIES; index++) {
                double f = index / (double) (PRIMARIES - 1);
                double flutter = Math.sin(time * .32 - index * .52 + side * .18) * .068;
                Vec3 from = wingPoint(frame, side, .10 + 2.72 * f, .10 + .94 * f, .07 + .33 * f,
                        spread, size, strike);
                Vec3 featherTip = wingPoint(frame, side, .65 + 3.08 * f, -.65 + 2.27 * f * f + flutter,
                        .52 + .49 * Math.sin(f * Math.PI), spread, size, strike);
                float near = (float) Mth.clamp((eye.distanceTo(from.lerp(featherTip, .45)) - .52) / .95, 0, 1);
                double broken = Mth.clamp(dissolve * 1.9 - (1 - f) * .73, 0, 1);
                if (near > .02F && broken < .97) {
                    Vec3 shorter = featherTip.lerp(from, broken * .74);
                    feather(mesh, from, shorter, frame.back, (.225 - .091 * f) * size,
                            index % 3 == 0 ? RED : ORANGE, light * near * (float) (1 - broken));
                    if (index < 7) {
                        Vec3 cover = from.lerp(shorter, .55).add(frame.up.scale(.15 * size));
                        feather(mesh, hinge.lerp(from, .84), cover, frame.back, .105 * size, GOLD,
                                light * near * (1 - (float) broken) * .76F);
                    }
                }
                if (dissolve > 0) {
                    fragments(mesh, featherTip, frame, side, index, dissolve, light, eye);
                }
            }
        }
    }

    private static void fireLayer(ArcaneMesh mesh, Frame frame, int side, float age, double spread, double size,
                                  double beat, float alpha, Vec3 eye) {
        Vec3 lastUpper = null, lastLower = null;
        for (int column = 0; column <= 16; column++) {
            double t = column / 16.0;
            double flame = Math.sin(t * 31 - age * .58) * (.055 + .08 * t);
            Vec3 upper = wingPoint(frame, side, 3.54 * t, .04 + 1.4 * t, .03 + .46 * t, spread, size, beat);
            Vec3 lower = wingPoint(frame, side, .40 + 3.33 * t, -.54 + 2.01 * t * t + flame,
                    .43 + .37 * Math.sin(t * Math.PI), spread, size, beat);
            if (lastUpper != null) {
                float near = (float) Mth.clamp((eye.distanceTo(upper.lerp(lower, .5)) - .72) / .9, 0, 1);
                float brightness = alpha * near * (float) (.78 + .22 * Math.sin(t * 24 - age * .44));
                mesh.gradient(lastUpper, upper, lower, lastLower, GOLD, .49F * brightness, ORANGE, .06F * brightness);
                Vec3 middle = upper.lerp(lower, .51), lastMiddle = lastUpper.lerp(lastLower, .51);
                mesh.gradient(lastUpper, upper, middle, lastMiddle, WHITE, .23F * brightness, ORANGE, .03F * brightness);
            }
            lastUpper = upper;
            lastLower = lower;
        }
    }

    private static Vec3 wingPoint(Frame frame, int side, double x, double y, double z, double spread, double size, double beat) {
        double across = .22 + x * spread;
        return frame.point(side * across * size, (y * (.58 + .42 * spread) + x * beat) * size,
                (z + x * (.41 * (1 - spread) + .13 * beat)) * size);
    }

    static void feather(ArcaneMesh mesh, Vec3 base, Vec3 tip, Vec3 normal, double width, int color, float alpha) {
        Vec3 shape = tip.subtract(base);
        if (shape.lengthSqr() < .0001 || alpha < .007F) { return; }
        Vec3 across = normal.cross(shape).normalize().scale(width);
        Vec3 belly = base.lerp(tip, .39);
        Vec3 ridge = belly.add(normal.scale(width * .27));
        Vec3 left = belly.subtract(across), right = belly.add(across.scale(.73));
        mesh.gradient(base, left, tip, ridge, color, alpha * .54F, color, alpha * .27F);
        mesh.gradient(base, ridge, tip, right, GOLD, alpha * .71F, ORANGE, alpha * .23F);
        Vec3 spine = base.lerp(tip, .73).add(normal.scale(width * .09));
        mesh.line(base, spine, normal, width * .50, GOLD, alpha * .47F);
        mesh.line(base, spine, normal, width * .15, WHITE, alpha * .70F);
    }

    static void ember(ArcaneMesh mesh, Vec3 position, Vec3 eye, double size, float alpha) {
        Vec3 normal = eye.subtract(position).normalize();
        Vec3 side = (Math.abs(normal.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).cross(normal).normalize();
        mesh.glowDisc(position, side, normal.cross(side), size * 1.8, ORANGE, alpha * .69F);
        mesh.glowDisc(position, side, normal.cross(side), size, WHITE, alpha);
    }

    private static void fragments(ArcaneMesh mesh, Vec3 tip, Frame frame, int side, int index, double dissolve,
                                  float light, Vec3 eye) {
        for (int piece = 0; piece < 3; piece++) {
            double release = dissolve - (1 - index / 9.0) * .29 - piece * .095;
            if (release <= 0) { continue; }
            Vec3 point = tip.add(frame.side.scale(side * release * (.48 + piece * .25)))
                    .add(0, release * (1.46 + index * .073), 0)
                    .add(frame.back.scale(release * (index % 2 == 0 ? .68 : -.46)));
            float alpha = light * (float) (Math.sin(Math.min(1, release) * Math.PI) * (1 - dissolve * .55));
            ember(mesh, point, eye, .065 + .024 * piece, alpha);
            mesh.cross(point.add(0, -.16, 0), point, .022, GOLD, alpha);
        }
    }
}
