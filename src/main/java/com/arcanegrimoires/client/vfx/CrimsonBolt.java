package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Lightning drawn as strips that always face the viewer: a white-hot core, a crimson body and a soft halo. */
final class CrimsonBolt {
    static final int CRIMSON = 0xFF2A40, DEEP = 0xB00020, HOT = 0xFFE3E4, ROSE = 0xFF7D88, SHADE = 0x6A0512, SMOKE = 0x16060A;
    static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);

    private final ArcaneMesh glow, shade, solid;
    private final Vec3 eye;
    /** Changes a few times per second, and with it every bolt that is still alive. */
    final long beat;

    /** The shade hides nothing behind it, so only bodies with a surface go to the solid mesh. */
    CrimsonBolt(ArcaneMesh glow, ArcaneMesh shade, ArcaneMesh solid, Vec3 eye, float time) {
        this.glow = glow;
        this.shade = shade;
        this.solid = solid;
        this.eye = eye;
        beat = (long) Math.floor(time / 1.7);
    }

    static double noise(long seed) {
        long x = seed * 0x9E3779B97F4A7C15L;
        x = (x ^ x >>> 30) * 0xBF58476D1CE4E5B9L;
        x = (x ^ x >>> 27) * 0x94D049BB133111EBL;
        return ((x ^ x >>> 31) >>> 11) * 0x1.0p-52 - 1;
    }

    static double chance(long seed) { return noise(seed) * .5 + .5; }

    static Vec3 side(Vec3 along) {
        Vec3 ref = Math.abs(along.y) < .92 ? UP : EAST;
        return along.cross(ref).normalize();
    }

    /** Midpoint displacement: big bends first, then smaller ones on top of them. */
    static Vec3[] path(Vec3 a, Vec3 b, long seed, double jag, boolean flat) {
        Vec3 delta = b.subtract(a);
        double length = delta.length();
        int levels = length < 1.0E-3 ? 1 : Mth.clamp((int) Math.ceil(Math.log(length / .42) / Math.log(2)), 2, 6);
        int count = 1 << levels;
        var points = new Vec3[count + 1];
        points[0] = a;
        points[count] = b;
        Vec3 axis = length < 1.0E-3 ? UP : delta.scale(1 / length);
        Vec3 x = side(axis), y = flat ? Vec3.ZERO : axis.cross(x);
        double sway = length * jag;
        for (int step = count; step > 1; step /= 2) {
            for (int i = step / 2; i < count; i += step) {
                long key = seed * 131 + i * 7L + step * 1009L;
                points[i] = points[i - step / 2].add(points[i + step / 2]).scale(.5)
                        .add(x.scale(noise(key) * sway)).add(y.scale(noise(key + 3) * sway));
            }
            sway *= .54;
        }
        return points;
    }

    /** A bolt with its branches. The width is the one of the white core. */
    void bolt(Vec3 a, Vec3 b, long seed, double width, double jag, float alpha, int branches) {
        bolt(a, b, seed, width, jag, alpha, branches, false);
    }

    void bolt(Vec3 a, Vec3 b, long seed, double width, double jag, float alpha, int branches, boolean flat) {
        if (alpha <= .01F) { return; }
        var main = path(a, b, seed, jag, flat);
        strand(main, width, alpha, .25, .12);
        double length = a.distanceTo(b);
        for (int i = 0; i < branches; i++) {
            long key = seed * 31 + i * 97L;
            int from = 1 + (int) (chance(key) * (main.length - 3) * .85);
            Vec3 way = main[from + 1].subtract(main[from]).normalize();
            Vec3 x = side(way), y = flat ? Vec3.ZERO : way.cross(x);
            double open = .5 + .55 * chance(key + 1);
            Vec3 out = way.add(x.scale(Math.signum(noise(key + 2)) * open)).add(y.scale(noise(key + 3) * open)).normalize();
            Vec3 tip = main[from].add(out.scale(length * (.12 + .2 * chance(key + 4))));
            var branch = path(main[from], tip, key + 5, jag * 1.25, flat);
            strand(branch, width * .55, alpha * .8F, 0, 1);
            if (length > 6 && branch.length > 4) {
                int fork = branch.length / 2;
                Vec3 end = branch[fork].add(out.add(x.scale(noise(key + 8))).normalize().scale(length * .07));
                strand(path(branch[fork], end, key + 9, jag * 1.3, flat), width * .32, alpha * .7F, 0, 1);
            }
        }
    }

    /** Draws a line of points. Each taper says how much of the width is lost towards that end. */
    void strand(Vec3[] points, double width, float alpha, double taperStart, double taperEnd) {
        int last = points.length - 1;
        if (last < 1 || alpha <= .01F) { return; }
        Vec3 beforeSide = null, before = null;
        double beforeWidth = 0;
        // From far away a thin core would fall between two pixels.
        double floor = Math.max(.004, eye.distanceTo(points[last / 2]) * .0011);
        for (int i = 0; i <= last; i++) {
            Vec3 along = points[Math.min(last, i + 1)].subtract(points[Math.max(0, i - 1)]);
            Vec3 side = along.cross(eye.subtract(points[i]));
            side = side.lengthSqr() < 1.0E-10 ? side(along.normalize()) : side.normalize();
            double t = i / (double) last;
            double w = Math.max(floor, width * (1 - taperStart * Math.max(0, 1 - t * 3)) * (1 - taperEnd * Math.max(0, t * 1.6 - .6)));
            // Right in front of the lens it would be a white plank.
            w *= Mth.clamp(eye.distanceTo(points[i]) / 2.6, .2, 1);
            if (before != null) { segment(before, beforeSide, beforeWidth, points[i], side, w, alpha); }
            before = points[i];
            beforeSide = side;
            beforeWidth = w;
        }
    }

    private void segment(Vec3 a, Vec3 sideA, double widthA, Vec3 b, Vec3 sideB, double widthB, float alpha) {
        // Against a bright sky the light alone would wash out, so the bolt carries its own shade.
        edge(shade, a, sideA, widthA * 3.2, b, sideB, widthB * 3.2, SHADE, alpha * alpha * .5F);
        edge(glow, a, sideA, widthA * 11, b, sideB, widthB * 11, DEEP, alpha * .3F);
        edge(glow, a, sideA, widthA * 4, b, sideB, widthB * 4, CRIMSON, alpha * .95F);
        Vec3 u = sideA.scale(widthA), v = sideB.scale(widthB);
        glow.quad(a.subtract(u), a.add(u), b.add(v), b.subtract(v), HOT, alpha);
    }

    /** A strip whose light dies towards both sides. */
    static void edge(ArcaneMesh mesh, Vec3 a, Vec3 sideA, double widthA, Vec3 b, Vec3 sideB, double widthB, int color, float alpha) {
        edge(mesh, a, sideA, widthA, alpha, b, sideB, widthB, alpha, color);
    }

    static void edge(ArcaneMesh mesh, Vec3 a, Vec3 sideA, double widthA, float alphaA, Vec3 b, Vec3 sideB, double widthB, float alphaB, int color) {
        Vec3 u = sideA.scale(widthA), v = sideB.scale(widthB);
        mesh.shaded(a.subtract(u), color, 0, a, color, alphaA, b, color, alphaB, b.subtract(v), color, 0);
        mesh.shaded(a, color, alphaA, a.add(u), color, 0, b.add(v), color, 0, b, color, alphaB);
    }

    /** Piece of a circle that crackles, such as the current orbiting a charged enemy. */
    void orbit(Vec3 center, Vec3 u, Vec3 v, double radius, double from, double sweep, long seed, double jag, double width, float alpha) {
        int count = Math.max(6, (int) (Math.abs(sweep) * radius * 7));
        var points = new Vec3[Math.min(48, count) + 1];
        Vec3 axis = u.cross(v);
        for (int i = 0; i < points.length; i++) {
            double t = i / (points.length - 1.0), hold = Math.sin(Math.PI * t);
            double r = radius * (1 + jag * noise(seed * 17 + i) * (.35 + .65 * hold));
            points[i] = ArcaneMesh.radial(center, u, v, r, from + sweep * t).add(axis.scale(radius * jag * noise(seed * 19 + i * 3L)));
        }
        strand(points, width, alpha, 1, .2);
    }

    /** Round light that always faces the viewer. */
    void flare(Vec3 at, double radius, int color, float alpha) { flare(glow, at, radius, color, alpha); }

    void flare(ArcaneMesh mesh, Vec3 at, double radius, int color, float alpha) {
        if (alpha <= .005F || radius <= .001) { return; }
        Vec3 out = eye.subtract(at).normalize();
        Vec3 x = side(out);
        mesh.glowDisc(at, x, out.cross(x), radius, color, alpha);
    }

    /** Flat ring on the ground, brighter on its outer edge. */
    void wave(Vec3 center, double radius, double thickness, int color, float alpha) {
        if (alpha <= .005F || radius <= .01) { return; }
        int sides = Mth.clamp((int) (radius * 9), 18, 72);
        double inside = Math.max(0, radius - thickness), outside = radius + thickness * .18;
        for (int i = 0; i < sides; i++) {
            double a = Mth.TWO_PI * i / sides, b = Mth.TWO_PI * (i + 1) / sides;
            Vec3 pa = polar(center, radius, a), pb = polar(center, radius, b);
            glow.twoSided().shaded(polar(center, inside, a), color, 0, pa, color, alpha, pb, color, alpha, polar(center, inside, b), color, 0);
            glow.twoSided().shaded(pa, color, alpha, polar(center, outside, a), color, 0, polar(center, outside, b), color, 0, pb, color, alpha);
        }
    }

    static Vec3 polar(Vec3 center, double radius, double angle) {
        return center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    }

    /** Sparks thrown from a point, which bend down as they lose speed. */
    void sparks(Vec3 at, Vec3 normal, float age, float life, long seed, int count, double speed) {
        if (age < 0 || age >= life) { return; }
        float fade = 1 - age / life;
        Vec3 x = side(normal), y = normal.cross(x);
        for (int i = 0; i < count; i++) {
            long key = seed * 53 + i * 11L;
            double angle = chance(key) * Mth.TWO_PI, open = .35 + 1.15 * chance(key + 1);
            Vec3 way = normal.scale(.35 + .65 * chance(key + 2)).add(x.scale(Math.cos(angle) * open)).add(y.scale(Math.sin(angle) * open))
                    .scale(speed * (.45 + .75 * chance(key + 3)));
            Vec3 now = flight(at, way, age), old = flight(at, way, Math.max(0, age - 1.3F));
            ray(old, now, .02, .05 * fade + .012, CRIMSON, fade * .3F, fade * .85F);
            ray(old.lerp(now, .5), now, .004, .02 * fade + .006, HOT, fade * .5F, fade);
        }
    }

    /** Straight streak of light with its own width and strength on each end. */
    void ray(Vec3 from, Vec3 to, double widthFrom, double widthTo, int color, float alphaFrom, float alphaTo) {
        Vec3 along = to.subtract(from);
        Vec3 side = along.cross(eye.subtract(to));
        if (side.lengthSqr() < 1.0E-10) { return; }
        side = side.normalize();
        Vec3 u = side.scale(widthFrom * .5), v = side.scale(widthTo * .5);
        glow.shaded(from.subtract(u), color, alphaFrom, from.add(u), color, alphaFrom, to.add(v), color, alphaTo, to.subtract(v), color, alphaTo);
    }

    private static Vec3 flight(Vec3 at, Vec3 way, float age) {
        double run = (1 - Math.exp(-age * .22)) / .22;
        return at.add(way.scale(run)).add(0, -.018 * age * age, 0);
    }

    /** Current that runs over the skin of a body, between random points of its box. */
    void crackle(Vec3 feet, double width, double height, long seed, int count, double thickness, float alpha) {
        for (int i = 0; i < count; i++) {
            long key = seed * 71 + i * 13L;
            double angle = chance(key) * Mth.TWO_PI, bend = angle + noise(key + 1) * 1.7;
            double r = width * .62;
            Vec3 a = polar(feet, r, angle).add(0, height * (.08 + .9 * chance(key + 2)), 0);
            Vec3 b = polar(feet, r, bend).add(0, height * (.08 + .9 * chance(key + 3)), 0);
            bolt(a, b, key + 4, thickness, .2, alpha * (float) (.55 + .45 * chance(key + 5)), 0);
        }
    }

    /** A puff of storm cloud, dark in the middle and lit from inside when it flashes. */
    void puff(Vec3 at, double radius, float alpha, float flash) {
        flare(shade, at, radius, SMOKE, alpha);
        flare(at.add(0, -radius * .2, 0), radius * .8, CRIMSON, flash);
    }

    ArcaneMesh glow() { return glow; }
    ArcaneMesh shade() { return shade; }
    ArcaneMesh solid() { return solid; }
    Vec3 eye() { return eye; }
}
