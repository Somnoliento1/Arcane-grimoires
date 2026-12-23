package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Weapon models of Acero Fantasmal, built from solid beveled geometry with a thin glow on the edges.
 * Every weapon is placed by its grip end, the direction of its point and the normal of its flat side.
 */
final class SteelArmory {
    enum Model {
        DAGGER(.92), LONGSWORD(1.62), GREATSWORD(2.05), RAPIER(1.62), SABRE(1.45), SPEAR(2.10), AXE(1.35), HALBERD(2.15), COLOSSUS(2.10);

        /** Distance from the grip end to the point at scale one. */
        final double length;
        Model(double length) { this.length = length; }
    }

    static final int STEEL = 0xDDE5F6, SHADE = 0x56607C, WHITE = 0xFDFEFF, SILVER = 0xC9D7F5, GOLD = 0xFFDC91, BRONZE = 0xB98436;
    static final int GRIP = 0x2E2838, GEM = 0x76B9FF, IRON = 0x3B4054;
    private static final Vec3 LIGHT = new Vec3(.38, .82, .43);
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0);

    /** Local axes of a weapon: y runs along the blade, x across it and z out of its flat side. */
    record Frame(Vec3 origin, Vec3 x, Vec3 y, Vec3 z, double scale) {
        static Frame of(Vec3 origin, Vec3 direction, Vec3 flat, double scale) {
            Vec3 y = direction.normalize();
            Vec3 x = y.cross(flat);
            if (x.lengthSqr() < 1.0E-4) { x = y.cross(Math.abs(y.y) < .9 ? UP : EAST); }
            x = x.normalize();
            return new Frame(origin, x, y, x.cross(y), scale);
        }

        Vec3 at(double px, double py, double pz) {
            return origin.add(x.scale(px * scale)).add(y.scale(py * scale)).add(z.scale(pz * scale));
        }
    }

    private final ArcaneMesh solid, glow;
    private final Frame f;
    private final float alpha;

    private SteelArmory(ArcaneMesh solid, ArcaneMesh glow, Frame frame, float alpha) {
        this.solid = solid;
        this.glow = glow;
        this.f = frame;
        this.alpha = alpha;
    }

    /** @param runes brightness of the engraved runes, from zero to one */
    static void draw(ArcaneMesh solid, ArcaneMesh glow, Model model, Vec3 grip, Vec3 direction, Vec3 flat,
                     double scale, float alpha, float runes) {
        if (alpha <= .01F || scale <= .01 || direction.lengthSqr() < 1.0E-6) { return; }
        new SteelArmory(solid, glow, Frame.of(grip, direction, flat, scale), alpha).build(model, runes);
    }

    static void drawAtTip(ArcaneMesh solid, ArcaneMesh glow, Model model, Vec3 tip, Vec3 direction, Vec3 flat,
                          double scale, float alpha, float runes) {
        draw(solid, glow, model, tip.subtract(direction.normalize().scale(model.length * scale)), direction, flat, scale, alpha, runes);
    }

    private void build(Model model, float runes) {
        switch (model) {
            case DAGGER -> {
                hilt(.05, .25, .027, .048);
                // The guard opens in a V toward the blade.
                for (int s = -1; s <= 1; s += 2) {
                    bar(s * .012, .25, s * .17, .36, .034, .030, GOLD);
                    bar(s * .17, .36, s * .185, .41, .022, .020, BRONZE);
                }
                box(0, .27, 0, .050, .040, .042, BRONZE);
                gem(0, .275, .046, .025);
                blade(new double[][]{{.29, .072}, {.40, .092}, {.52, .070}, {.70, .058}, {.82, .036}, {.92, 0}}, .024, .30, 0);
                runes(.36, .72, .018, 3, runes);
            }
            case LONGSWORD -> {
                hilt(.05, .36, .026, .052);
                guard(.38, .27, .05, .034);
                box(0, .43, 0, .062, .045, .036, BRONZE);
                gem(0, .385, .042, .028);
                blade(new double[][]{{.42, .070}, {.60, .064}, {1.20, .054}, {1.46, .042}, {1.62, 0}}, .021, .32, 0);
                runes(.54, 1.32, .019, 5, runes);
            }
            case GREATSWORD -> {
                hilt(.06, .46, .034, .066);
                guard(.49, .36, .085, .046);
                box(0, .56, 0, .098, .07, .048, BRONZE);
                gem(0, .50, .056, .040);
                // Parrying lugs above the ricasso.
                blade(new double[][]{{.54, .078}, {.70, .078}, {.71, .150}, {.77, .108}, {1.45, .094}, {1.82, .070}, {2.05, 0}}, .030, .30, 0);
                runes(.84, 1.72, .030, 6, runes);
            }
            case COLOSSUS -> {
                hilt(.08, .46, .046, .088);
                guard(.50, .46, .12, .070);
                for (int s = -1; s <= 1; s += 2) { bar(s * .10, .52, s * .25, .76, .055, .05, GOLD); }
                box(0, .57, 0, .150, .085, .064, BRONZE);
                gem(0, .52, .074, .060);
                blade(new double[][]{{.60, .125}, {.76, .125}, {.78, .215}, {.88, .165}, {1.45, .150}, {1.84, .118}, {2.10, 0}}, .042, .34, 0);
                runes(.90, 1.80, .046, 7, runes);
            }
            case RAPIER -> {
                hilt(.05, .32, .022, .044);
                bar(-.21, .34, .21, .34, .020, .020, GOLD);
                for (int i = 0; i < 10; i++) {
                    double a = i * Math.PI / 5, b = (i + 1) * Math.PI / 5;
                    bar(.105 * Math.cos(a), .35 + .035 * Math.sin(a), .105 * Math.cos(b), .35 + .035 * Math.sin(b), .016, .05, SILVER);
                }
                blade(new double[][]{{.36, .034}, {.70, .029}, {1.30, .021}, {1.62, 0}}, .017, .30, 0);
            }
            case SABRE -> {
                hilt(.05, .32, .025, .044);
                bar(-.13, .33, .15, .36, .030, .036, GOLD);
                bar(.15, .36, .13, .15, .018, .022, GOLD);
                bar(.13, .15, .02, .05, .018, .022, GOLD);
                blade(new double[][]{{.36, .058}, {.70, .062}, {1.05, .064}, {1.28, .052}, {1.45, 0}}, .018, .26, .19);
            }
            case SPEAR -> {
                shaft(0, 1.62, .022);
                box(0, 1.60, 0, .040, .055, .040, GOLD);
                for (int s = -1; s <= 1; s += 2) { bar(s * .02, 1.60, s * .12, 1.72, .028, .022, SILVER); }
                blade(new double[][]{{1.64, .034}, {1.76, .082}, {1.90, .058}, {2.10, 0}}, .024, .26, 0);
            }
            case AXE -> {
                shaft(0, 1.30, .026);
                axeHead(1.08, 1, 1);
                axeHead(1.08, -1, .62);
                box(0, 1.08, 0, .055, .10, .050, BRONZE);
                gem(0, 1.08, .054, .030);
                box(0, 1.32, 0, .020, .03, .020, GOLD);
            }
            case HALBERD -> {
                shaft(0, 1.72, .024);
                axeHead(1.50, 1, .95);
                bar(-.03, 1.52, -.26, 1.46, .050, .026, SILVER);
                box(0, 1.50, 0, .048, .09, .044, BRONZE);
                blade(new double[][]{{1.70, .030}, {1.80, .050}, {2.15, 0}}, .022, .28, 0);
            }
        }
    }

    /** Double-edged blade: two bevels and a darker fuller on each side. Rows are {height, half width}. */
    private void blade(double[][] rows, double thickness, double fuller, double curve) {
        double base = rows[0][0], span = rows[rows.length - 1][0] - base;
        for (int i = 0; i + 1 < rows.length; i++) {
            double y0 = rows[i][0], y1 = rows[i + 1][0], w0 = rows[i][1], w1 = rows[i + 1][1];
            double c0 = -curve * Mth.square((y0 - base) / span), c1 = -curve * Mth.square((y1 - base) / span);
            double t0 = w0 == 0 ? 0 : thickness, t1 = w1 == 0 ? 0 : thickness;
            for (int side = -1; side <= 1; side += 2) {
                Vec3 l0 = f.at(c0 - w0, y0, 0), l1 = f.at(c1 - w1, y1, 0), r0 = f.at(c0 + w0, y0, 0), r1 = f.at(c1 + w1, y1, 0);
                Vec3 a0 = f.at(c0 - w0 * fuller, y0, side * t0), a1 = f.at(c1 - w1 * fuller, y1, side * t1);
                Vec3 b0 = f.at(c0 + w0 * fuller, y0, side * t0), b1 = f.at(c1 + w1 * fuller, y1, side * t1);
                face(l0, a0, a1, l1, STEEL, 1.10);
                face(a0, b0, b1, a1, SHADE, 1.12);
                face(b0, r0, r1, b1, STEEL, .92);
            }
            double edge = .011 * f.scale;
            glow.line(f.at(c0 - w0, y0, 0), f.at(c1 - w1, y1, 0), f.z, edge, SILVER, alpha * .55F);
            glow.line(f.at(c0 + w0, y0, 0), f.at(c1 + w1, y1, 0), f.z, edge, SILVER, alpha * .55F);
        }
    }

    private void hilt(double from, double to, double radius, double pommel) {
        shaft(from, to, radius);
        int bands = 4;
        for (int i = 1; i <= bands; i++) {
            box(0, Mth.lerp(i / (double) (bands + 1), from, to), 0, radius * 1.18, .008, radius * 1.18, BRONZE);
        }
        // Faceted pommel.
        Vec3 top = f.at(0, from + pommel * .9, 0), low = f.at(0, from - pommel, 0);
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3, b = a + Math.PI / 3;
            Vec3 p = f.at(pommel * Math.cos(a), from, pommel * Math.sin(a)), q = f.at(pommel * Math.cos(b), from, pommel * Math.sin(b));
            face(p, q, top, top, GOLD, 1);
            face(q, p, low, low, BRONZE, 1);
        }
        gem(0, from, pommel * .82, pommel * .42);
    }

    private void shaft(double from, double to, double radius) {
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3, b = a + Math.PI / 3;
            double ax = radius * Math.cos(a), az = radius * Math.sin(a), bx = radius * Math.cos(b), bz = radius * Math.sin(b);
            face(f.at(ax, from, az), f.at(bx, from, bz), f.at(bx, to, bz), f.at(ax, to, az), GRIP, 1.25);
        }
    }

    /** Cross guard whose arms bend slightly toward the blade and end in points. */
    private void guard(double y, double reach, double rise, double thick) {
        for (int s = -1; s <= 1; s += 2) {
            bar(0, y, s * reach * .62, y + rise * .15, thick, thick * .92, GOLD);
            bar(s * reach * .62, y + rise * .15, s * reach, y + rise, thick * .78, thick * .7, BRONZE);
        }
    }

    private void axeHead(double y, int side, double size) {
        double[][] outer = {{.10, -.045}, {.30, -.20}, {.34, -.09}, {.355, 0}, {.34, .09}, {.30, .20}, {.10, .045}};
        Vec3[] rim = new Vec3[outer.length];
        for (int i = 0; i < rim.length; i++) { rim[i] = f.at(side * outer[i][0] * size, y + outer[i][1] * size, 0); }
        for (int face = -1; face <= 1; face += 2) {
            Vec3 low = f.at(side * .03, y - .05, face * .030), high = f.at(side * .03, y + .05, face * .030);
            Vec3 mid = f.at(side * .20 * size, y, face * .020);
            face(low, rim[0], mid, high, IRON, 1.3);
            face(high, mid, rim[6], high, IRON, 1.3);
            for (int i = 0; i + 1 < rim.length; i++) { face(mid, rim[i], rim[i + 1], mid, i == 0 || i == 5 ? SHADE : STEEL, 1.05); }
        }
        for (int i = 1; i < 5; i++) { glow.line(rim[i], rim[i + 1], f.z, .015 * f.scale, SILVER, alpha * .6F); }
    }

    /** Square bar between two points of the weapon's plane. */
    private void bar(double x0, double y0, double x1, double y1, double width, double depth, int color) {
        double length = Math.hypot(x1 - x0, y1 - y0);
        double nx = -(y1 - y0) / length * width * .5, ny = (x1 - x0) / length * width * .5, z = depth * .5;
        prism(new Vec3[]{f.at(x0 - nx, y0 - ny, -z), f.at(x0 + nx, y0 + ny, -z), f.at(x0 + nx, y0 + ny, z), f.at(x0 - nx, y0 - ny, z)},
                new Vec3[]{f.at(x1 - nx, y1 - ny, -z), f.at(x1 + nx, y1 + ny, -z), f.at(x1 + nx, y1 + ny, z), f.at(x1 - nx, y1 - ny, z)}, color);
    }

    private void box(double x, double y, double z, double hx, double hy, double hz, int color) {
        prism(new Vec3[]{f.at(x - hx, y - hy, z - hz), f.at(x + hx, y - hy, z - hz), f.at(x + hx, y - hy, z + hz), f.at(x - hx, y - hy, z + hz)},
                new Vec3[]{f.at(x - hx, y + hy, z - hz), f.at(x + hx, y + hy, z - hz), f.at(x + hx, y + hy, z + hz), f.at(x - hx, y + hy, z + hz)}, color);
    }

    private void prism(Vec3[] low, Vec3[] high, int color) {
        face(low[0], low[1], low[2], low[3], color, 1);
        face(high[3], high[2], high[1], high[0], color, 1);
        for (int i = 0; i < 4; i++) { face(low[i], low[(i + 1) % 4], high[(i + 1) % 4], high[i], color, 1); }
    }

    private void gem(double x, double y, double z, double size) {
        for (int side = -1; side <= 1; side += 2) {
            Vec3 peak = f.at(x, y, side * (z + size * .5));
            Vec3[] rim = {f.at(x - size, y, side * z), f.at(x, y + size, side * z), f.at(x + size, y, side * z), f.at(x, y - size, side * z)};
            for (int i = 0; i < 4; i++) { face(rim[i], rim[(i + 1) % 4], peak, peak, i % 2 == 0 ? GEM : 0x3E7FD6, 1.15); }
            glow.glowDisc(peak, f.x, f.y, size * 2.1 * f.scale, GEM, alpha * .5F);
        }
    }

    private void runes(double from, double to, double width, int count, float light) {
        if (light <= .01F) { return; }
        double step = (to - from) / count, line = .009 * f.scale;
        for (int side = -1; side <= 1; side += 2) {
            double z = side * .046;
            for (int i = 0; i < count; i++) {
                double y = from + step * i, top = y + step * .62;
                double lean = i % 2 == 0 ? width : -width;
                float ink = alpha * light;
                glow.line(f.at(0, y, z), f.at(0, top, z), f.z, line, GOLD, ink);
                glow.line(f.at(0, top, z), f.at(lean, Mth.lerp(.62, y, top), z), f.z, line, GOLD, ink);
                if (i % 3 != 1) { glow.line(f.at(0, Mth.lerp(.5, y, top), z), f.at(-lean, Mth.lerp(.12, y, top), z), f.z, line, GOLD, ink); }
            }
        }
    }

    private void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, double gain) { face(solid, a, b, c, d, color, gain, alpha); }

    /** Quad with fixed directional shading, so metal keeps its volume under any world light. */
    static void face(ArcaneMesh solid, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, double gain, float alpha) {
        Vec3 normal = c.subtract(a).cross(d.equals(c) ? b.subtract(a) : d.subtract(b)).normalize();
        double light = (.56 + .50 * Math.abs(normal.dot(LIGHT))) * gain;
        solid.quad(a, b, c, d, scale(color, light), alpha);
    }

    static int scale(int color, double light) {
        int red = (int) Math.min(255, (color >> 16 & 255) * light);
        int green = (int) Math.min(255, (color >> 8 & 255) * light);
        int blue = (int) Math.min(255, (color & 255) * light);
        return red << 16 | green << 8 | blue;
    }

    /** Free-standing box used by structures such as the guillotine. */
    static void block(ArcaneMesh solid, Vec3 center, Vec3 x, Vec3 y, Vec3 z, double hx, double hy, double hz, int color, float alpha) {
        Vec3 u = x.scale(hx), v = y.scale(hy), w = z.scale(hz);
        Vec3[] low = {center.subtract(u).subtract(v).subtract(w), center.add(u).subtract(v).subtract(w),
                center.add(u).subtract(v).add(w), center.subtract(u).subtract(v).add(w)};
        Vec3 rise = v.scale(2);
        face(solid, low[0], low[1], low[2], low[3], color, 1, alpha);
        face(solid, low[3].add(rise), low[2].add(rise), low[1].add(rise), low[0].add(rise), color, 1, alpha);
        for (int i = 0; i < 4; i++) {
            Vec3 a = low[i], b = low[(i + 1) % 4];
            face(solid, a, b, b.add(rise), a.add(rise), color, 1, alpha);
        }
    }

    /**
     * Spectral guillotine. The blade's lowest corner stands {@code drop} blocks above the ground.
     * @param rise how much of the frame has come out of the ground, from zero to one
     */
    static void guillotine(ArcaneMesh solid, ArcaneMesh glow, Vec3 ground, Vec3 facing, double height, double rise,
                           double drop, float alpha, double time) {
        if (alpha <= .01F || rise <= .01) { return; }
        Vec3 z = facing.multiply(1, 0, 1).normalize();
        Vec3 x = UP.cross(z);
        double sunk = (rise - 1) * height;
        Vec3 base = ground.add(0, sunk, 0);
        double half = 1.95;
        for (int s = -1; s <= 1; s += 2) {
            Vec3 post = base.add(x.scale(s * half));
            block(solid, post.add(0, height / 2, 0), x, UP, z, .17, height / 2, .20, IRON, alpha);
            // Rails the blade slides on.
            block(solid, post.add(x.scale(-s * .20)).add(0, height / 2, 0), x, UP, z, .035, height / 2, .07, BRONZE, alpha);
            block(solid, post.add(0, .22, 0), x, UP, z, .34, .22, .62, SHADE, alpha);
            for (int face = -1; face <= 1; face += 2) {
                Vec3 foot = post.add(z.scale(face * 1.35)).add(0, .06, 0), hold = post.add(0, 2.5, 0);
                Vec3 along = hold.subtract(foot);
                block(solid, foot.lerp(hold, .5), x, along.normalize(), x.cross(along.normalize()), .075, along.length() / 2, .09, IRON, alpha);
                for (int i = 0; i < 9; i++) {
                    double y = 1.1 + i * (height - 2) / 9;
                    Vec3 at = post.add(z.scale(face * .215)).add(0, y, 0);
                    float pulse = alpha * (float) (.45 + .35 * Math.sin(time * .35 - i * .8));
                    glow.line(at, at.add(0, .52, 0), z, .035, GOLD, pulse);
                    glow.line(at.add(0, .52, 0), at.add(x.scale(i % 2 == 0 ? .10 : -.10)).add(0, .30, 0), z, .035, GOLD, pulse);
                }
            }
        }
        Vec3 beam = base.add(0, height + .22, 0);
        block(solid, beam, x, UP, z, half + .52, .26, .30, IRON, alpha);
        block(solid, beam.add(0, .33, 0), x, UP, z, half + .20, .07, .22, GOLD, alpha);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 cap = beam.add(x.scale(s * half)).add(0, .36, 0);
            draw(solid, glow, Model.SPEAR, cap.subtract(0, 1.55 * 1.4, 0), UP, z, 1.4, alpha, 0);
        }
        heavyBlade(solid, glow, base.add(0, drop - sunk, 0), x, z, alpha);
        Vec3 yoke = base.add(0, drop - sunk + 2.95, 0);
        if (beam.y - yoke.y > .3) {
            for (int s = -1; s <= 1; s += 2) {
                Vec3 at = x.scale(s * .8);
                block(solid, yoke.add(at).lerp(beam.add(at), .5), x, UP, z, .035, (beam.y - yoke.y) / 2, .035, GRIP, alpha);
            }
        }
    }

    /** Slanted slab of steel: a dark body, a bright bevel along the diagonal edge and a lead weight on top. */
    private static void heavyBlade(ArcaneMesh solid, ArcaneMesh glow, Vec3 low, Vec3 x, Vec3 z, float alpha) {
        double w = 1.70, slant = 1.05, top = 2.45, bevel = .46, t = .13;
        Vec3 left = low.add(x.scale(-w)), right = low.add(x.scale(w)).add(0, slant, 0);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 out = z.scale(side * t);
            Vec3 bl = left.add(0, bevel, 0).add(out), br = right.add(0, bevel, 0).add(out);
            Vec3 tl = low.add(x.scale(-w)).add(0, top, 0).add(out), tr = low.add(x.scale(w)).add(0, top, 0).add(out);
            face(solid, left, right, br, bl, STEEL, 1.12, alpha);
            face(solid, bl, br, tr, tl, SHADE, 1.10, alpha);
            // Engraved line and seal on the body.
            Vec3 lift = z.scale(side * .012);
            glow.line(bl.add(0, .10, 0).add(x.scale(.14)).add(lift), br.add(0, .10, 0).subtract(x.scale(.14)).add(lift), z, .035, GOLD, alpha * .8F);
            Vec3 seal = low.add(x.scale(-.25)).add(0, 1.72, 0).add(out).add(lift);
            glow.ring(seal, x, UP, .36, 0, 18, .035, GOLD, alpha * .85F);
            glow.ring(seal, x, UP, .24, .5, 4, .03, GOLD, alpha * .7F);
        }
        for (int s = -1; s <= 1; s += 2) {
            Vec3 edge = s < 0 ? left : right;
            Vec3 a = edge.add(0, bevel, 0), b = low.add(x.scale(s * w)).add(0, top, 0), out = z.scale(t);
            face(solid, a.subtract(out), a.add(out), b.add(out), b.subtract(out), STEEL, .9, alpha);
            face(solid, edge, a.subtract(out), a.add(out), edge, STEEL, .9, alpha);
        }
        block(solid, low.add(0, top + .24, 0), x, UP, z, w + .06, .26, .24, IRON, alpha);
        block(solid, low.add(0, top + .02, 0), x, UP, z, w + .09, .05, .27, GOLD, alpha);
        glow.line(left, right, z, .07, WHITE, alpha * .9F);
        glow.line(left, right, UP, .10, SILVER, alpha * .45F);
    }
}
