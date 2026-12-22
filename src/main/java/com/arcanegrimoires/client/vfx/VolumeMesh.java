package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleFunction;

final class VolumeMesh {
    private static final double TURN = Math.PI * 2;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);

    private VolumeMesh() {}

    static void sphere(ArcaneMesh skin, Vec3 center, double radius, double age, int accent, float alpha) {
        final int latitudes = 9, longitudes = 24;
        for (int i = 0; i < latitudes; i++) {
            for (int j = 0; j < longitudes; j++) {
                double theta = (j + .45) * TURN / longitudes;
                double bright = (.5 + .5 * Math.cos(theta)) * (.5 + .5 * Math.sin((i + .5) * Math.PI / latitudes));
                double eddy = .5 + .5 * Math.sin(theta * 3 + i * .86 - age * .09);
                int ink = blend(0x080511, accent, .055 + bright * .17 + eddy * .065);
                skin.quad(
                        globe(center, radius, i, j, latitudes, longitudes),
                        globe(center, radius, i + 1, j, latitudes, longitudes),
                        globe(center, radius, i + 1, j + 1, latitudes, longitudes),
                        globe(center, radius, i, j + 1, latitudes, longitudes), ink, alpha);
            }
        }
    }

    private static Vec3 globe(Vec3 center, double radius, int row, int segment, int rows, int sides) {
        double latitude = Math.PI * row / rows - Math.PI / 2;
        double theta = TURN * segment / sides;
        double ring = radius * Math.cos(latitude);
        return center.add(ring * Math.cos(theta), radius * Math.sin(latitude), ring * Math.sin(theta));
    }

    static void crystal(ArcaneMesh solid, ArcaneMesh glow, Vec3 start, Vec3 tip, double width, int sides,
                        double turn, int color, int accent, float alpha) {
        Vec3 direction = tip.subtract(start).normalize();
        if (width <= .01 || direction.lengthSqr() < .1) { return; }
        Vec3 x = crossBasis(direction);
        Vec3 y = direction.cross(x);
        Vec3 waist = start.lerp(tip, .38);
        for (int j = 0; j < sides; j++) {
            double a = turn + j * TURN / sides, b = turn + (j + 1) * TURN / sides;
            Vec3 left = ArcaneMesh.radial(waist, x, y, width, a);
            Vec3 right = ArcaneMesh.radial(waist, x, y, width, b);
            int face = blend(0x14121B, color, .36 + .23 * (1 + Math.cos(a)));
            solid.quad(start, left, right, start, face, alpha);
            solid.quad(left, tip, right, left, blend(face, accent, j % 2 == 0 ? .42 : .19), alpha);
            if (j % 2 == 0) { glow.cross(left, tip, .028, accent, alpha * .66F); }
        }
    }

    static void blade(ArcaneMesh solid, ArcaneMesh glow, Vec3 tip, Vec3 direction, double length, double width,
                      double turn, int color, int accent, float alpha) {
        Vec3 axis = direction.normalize();
        Vec3 x = crossBasis(axis);
        Vec3 y = axis.cross(x);
        Vec3 edge = x.scale(Math.cos(turn)).add(y.scale(Math.sin(turn)));
        Vec3 base = tip.subtract(axis.scale(length));
        crystal(solid, glow, base, tip, width, 4, turn + Math.PI / 4, color, accent, alpha);
        Vec3 guard = base.lerp(tip, .17);
        crystal(solid, glow, guard.subtract(edge.scale(width * 1.7)), guard.add(edge.scale(width * 1.7)),
                width * .37, 4, .6, blend(color, 0xD6A668, .47), accent, alpha);
        glow.cross(base.subtract(axis.scale(width)), guard, width * .37, color, alpha);
    }

    static void tube(ArcaneMesh solid, ArcaneMesh glow, DoubleFunction<Vec3> path, int sections,
                     double width, int color, int accent, float alpha) {
        int sides = 6;
        Vec3[] last = null;
        for (int section = 0; section <= sections; section++) {
            double t = section / (double) sections;
            Vec3 point = path.apply(t);
            Vec3 axis = path.apply(Math.min(1, t + .035)).subtract(path.apply(Math.max(0, t - .035))).normalize();
            Vec3 x = crossBasis(axis), y = axis.cross(x);
            double radius = width * Math.max(.034, Math.pow(1 - t, .73)) * (1 - .07 * Math.sin(t * 21));
            Vec3[] ring = new Vec3[sides];
            for (int j = 0; j < sides; j++) { ring[j] = ArcaneMesh.radial(point, x, y, radius, j * TURN / sides); }
            if (last != null) {
                for (int j = 0; j < sides; j++) {
                    int next = (j + 1) % sides;
                    int face = blend(0x090713, color, .22 + .13 * j);
                    solid.quad(last[j], last[next], ring[next], ring[j], face, alpha);
                    if (j == 1 || j == 4 && section % 3 == 0) {
                        glow.cross(last[j], ring[j], Math.max(.012, radius * .12), accent, alpha * .36F);
                    }
                }
            }
            last = ring;
        }
    }

    static void arc(ArcaneMesh glow, Vec3 start, Vec3 end, int seed, double width, int color, int accent, float alpha) {
        Vec3 delta = end.subtract(start);
        double length = delta.length();
        if (length < .05 || alpha <= .01F) { return; }
        Vec3 axis = delta.scale(1 / length);
        Vec3 x = crossBasis(axis), y = axis.cross(x);
        int segments = Mth.clamp((int) (length * 1.7), 6, 17);
        Vec3 before = start;
        for (int i = 1; i <= segments; i++) {
            double t = i / (double) segments;
            double spread = Math.min(.76, length * .10) * Math.sin(Math.PI * t);
            Vec3 after = start.lerp(end, t).add(x.scale(signed(seed + i * 11) * spread))
                    .add(y.scale(signed(seed + i * 19) * spread));
            glow.cross(before, after, width * 3.0, color, alpha * .20F);
            glow.cross(before, after, width, accent, alpha);
            if (i % 3 == 2 && i < segments) {
                Vec3 branch = after.add(axis.scale(length / segments * .86)).add(x.scale(signed(seed + i * 5) * spread * 2.5))
                        .add(y.scale(signed(seed + i * 31) * spread * 1.7));
                Vec3 bend = after.lerp(branch, .52).add(y.scale(spread * .48));
                glow.cross(after, bend, width * .54, accent, alpha * .68F);
                glow.cross(bend, branch, width * .33, color, alpha * .62F);
            }
            before = after;
        }
    }

    static void burst(ArcaneMesh glow, Vec3 impact, double time, double radius, int color, int light, float fade) {
        glow.ring(impact, EAST, SOUTH, .18 + radius * time, time, 28, .048, color, fade * .76F);
        for (int i = 0; i < 7; i++) {
            double angle = i * 2.39996;
            Vec3 from = ArcaneMesh.radial(impact, EAST, SOUTH, radius * time * .56, angle).add(0, .05, 0);
            Vec3 to = ArcaneMesh.radial(impact, EAST, SOUTH, radius * (.36 + time), angle)
                    .add(0, (.16 + Math.abs(signed(i * 7)) * .4) * (1 - time), 0);
            glow.cross(from, to, .047, light, fade * .82F);
        }
    }

    private static Vec3 crossBasis(Vec3 along) {
        Vec3 ref = Math.abs(along.y) < .91 ? UP : EAST;
        return along.cross(ref).normalize();
    }

    private static double signed(int seed) {
        double raw = Math.sin(seed * 79.17 + 23.1) * 15973.382;
        return (raw - Math.floor(raw)) * 2 - 1;
    }

    static int blend(int a, int b, double t) {
        int red = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255);
        int green = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255);
        int blue = (int) Mth.lerp(t, a & 255, b & 255);
        return red << 16 | green << 8 | blue;
    }
}
