package com.arcanegrimoires.client.vfx;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

/**
 * Brush set shared by the eight Ash Flame techniques: flames with body, cinders, slag and smoke.
 * Each flame is painted twice. The pigment layer blends normally, so it stays orange against a bright sky,
 * and the additive layer on top of it supplies the light.
 */
final class AshFire {
    static final RenderType PIGMENT = RenderType.create("ash_soot", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    static final RenderType LIGHT = RenderType.create("ash_flame", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 65536, false, false, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

    static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    static final double TURN = Math.PI * 2, GOLDEN = 2.39996323;
    static final int SMOKE = 0x2B2523, ASH = 0x77706B;
    private static final int[] HEAT = {0x2A0B08, 0x8E1708, 0xE23A0B, 0xFF7414, 0xFFB02F, 0xFFDD78, 0xFFF6D2};
    private static final int[] ROCK = {0x1D1817, 0x2B2321, 0x3A2F2B, 0x241C1E, 0x463830};

    final ArcaneMesh pigment, light, solid;
    final Vec3 eye;

    AshFire(PoseStack stack, MultiBufferSource buffers, Vec3 eye) {
        solid = new ArcaneMesh(stack, buffers.getBuffer(RenderType.debugQuads()));
        pigment = new ArcaneMesh(stack, buffers.getBuffer(PIGMENT));
        light = new ArcaneMesh(stack, buffers.getBuffer(LIGHT));
        this.eye = eye;
    }

    /** Fire temperature: 0 is a dying coal and 1 is white hot. */
    static int heat(double value) {
        double at = Mth.clamp(value, 0, 1) * (HEAT.length - 1);
        int low = Math.min(HEAT.length - 2, (int) at);
        return VolumeMesh.blend(HEAT[low], HEAT[low + 1], at - low);
    }

    static double noise(int seed) {
        double raw = Math.sin(seed * 127.1 + 31.7) * 43758.5453;
        return raw - Math.floor(raw);
    }

    static double signed(int seed) { return noise(seed) * 2 - 1; }
    static double ease(double value) { return ProceduralPlayerPose.outCubic((float) value); }
    static double smooth(double value) { return ProceduralPlayerPose.inOutSine((float) value); }

    /** Fades geometry that would otherwise cover the screen of a first-person caster. */
    double near(Vec3 point) { return smooth((point.distanceTo(eye) - .5) / 1.2); }

    static Vec3 perpendicular(Vec3 axis) { return axis.cross(Math.abs(axis.y) < .92 ? UP : EAST).normalize(); }

    /** Ballistic path for debris; {@code time} is in ticks. */
    static Vec3 fall(Vec3 origin, Vec3 velocity, double time, double gravity) {
        return origin.add(velocity.scale(time)).add(0, -gravity * time * time, 0);
    }

    /** A camera-facing band of flame with soft edges and a hot spine. */
    void strip(DoubleFunction<Vec3> path, int sections, DoubleUnaryOperator width, DoubleUnaryOperator heat,
               DoubleUnaryOperator opacity) {
        Vec3 beforeLeft = null, beforeRight = null, beforeMiddle = null;
        int beforeEdge = 0, beforeBody = 0, beforeCore = 0;
        float beforeAlpha = 0;
        for (int i = 0; i <= sections; i++) {
            double t = i / (double) sections;
            Vec3 middle = path.apply(t);
            Vec3 axis = path.apply(Math.min(1, t + .02)).subtract(path.apply(Math.max(0, t - .02)));
            Vec3 side = axis.scale(100).cross(eye.subtract(middle)).normalize().scale(width.applyAsDouble(t) * .5);
            Vec3 left = middle.subtract(side), right = middle.add(side);
            double warmth = heat.applyAsDouble(t);
            int edge = heat(warmth - .27), body = heat(warmth - .04), core = heat(warmth + .08);
            float alpha = (float) Mth.clamp(opacity.applyAsDouble(t), 0, 1);
            if (beforeMiddle != null && alpha + beforeAlpha > .01F) {
                for (int hand = 0; hand < 2; hand++) {
                    Vec3 outerFrom = hand == 0 ? beforeLeft : beforeRight, outerTo = hand == 0 ? left : right;
                    Vec3 innerFrom = beforeMiddle.lerp(outerFrom, .58), innerTo = middle.lerp(outerTo, .58);
                    pigment.shaded(outerFrom, beforeEdge, 0, innerFrom, beforeEdge, beforeAlpha * .84F,
                            innerTo, edge, alpha * .84F, outerTo, edge, 0);
                    pigment.shaded(innerFrom, beforeEdge, beforeAlpha * .84F, beforeMiddle, beforeBody, beforeAlpha,
                            middle, body, alpha, innerTo, edge, alpha * .84F);
                    light.shaded(beforeMiddle.lerp(outerFrom, .66), beforeCore, 0, beforeMiddle, beforeCore, beforeAlpha * .46F,
                            middle, core, alpha * .46F, middle.lerp(outerTo, .66), core, 0);
                }
            }
            beforeLeft = left;
            beforeRight = right;
            beforeMiddle = middle;
            beforeEdge = edge;
            beforeBody = body;
            beforeCore = core;
            beforeAlpha = alpha;
        }
    }

    /** One flame tongue that sways, tapers and throws off a detached lick at its tip. */
    void tongue(Vec3 base, Vec3 direction, double height, double width, int seed, double time, double warmth, double alpha) {
        if (height < .03 || alpha < .01) { return; }
        Vec3 axis = direction.normalize(), u = perpendicular(axis), v = axis.cross(u);
        double phase = seed * 1.71;
        double tall = height * (.86 + .14 * Math.sin(time * .83 + phase * 2.3));
        DoubleFunction<Vec3> path = t -> {
            double sway = height * .15 * Math.pow(t, 1.35);
            return base.add(axis.scale(tall * t))
                    .add(u.scale(sway * Math.sin(t * 3.9 - time * .61 + phase)))
                    .add(v.scale(sway * Math.cos(t * 3.1 - time * .47 + phase * 1.7)));
        };
        strip(path, 7, t -> width * Math.pow(1 - t, .72) * (.66 + 1.25 * t) * Math.min(1, .34 + t * 4.5) * (1 + .13 * Math.sin(t * 9 - time * .9 + phase)),
                t -> warmth * (1 - .66 * t), t -> alpha * Math.min(1, (1 - t) * 3.2));
        double lick = Mth.frac(time * .085 + noise(seed + 5));
        if (height > .5 && lick < .72) {
            double rise = lick / .72;
            Vec3 from = path.apply(.80).add(axis.scale(tall * .42 * rise));
            double size = height * .19 * (1 - rise);
            strip(t -> from.add(axis.scale(size * 1.5 * t)).add(u.scale(size * .3 * Math.sin(t * 3 + phase - time * .5))), 3,
                    t -> width * .52 * (1 - rise) * Math.sin(Math.PI * Math.min(1, .16 + t * .84)),
                    t -> warmth * (.52 - .22 * t), t -> alpha * (1 - rise));
        }
    }

    /** A ring of tongues. Positive {@code lean} opens it outwards. */
    void crown(Vec3 center, Vec3 u, Vec3 v, Vec3 normal, double radius, int count, double height, double width,
               double lean, double time, double warmth, double alpha) {
        for (int i = 0; i < count; i++) {
            double angle = i * TURN / count + .22 * signed(i + 40);
            Vec3 out = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            tongue(center.add(out.scale(radius)), normal.add(out.scale(lean)), height * (.68 + .5 * noise(i + 9)), width,
                    i * 3 + 1, time, warmth, alpha);
        }
    }

    /** Pressure front: bright on its leading edge, with a trailing veil on the inside. */
    void shock(Vec3 center, Vec3 u, Vec3 v, double radius, double width, double warmth, double alpha) {
        if (alpha < .01 || radius < .02) { return; }
        int sides = Mth.clamp((int) (18 + radius * 5), 24, 88);
        double inside = Math.max(0, radius - width), outside = radius + width * .24;
        int rim = heat(warmth), veil = heat(warmth - .34);
        float strong = (float) alpha;
        for (int i = 0; i < sides; i++) {
            double a = i * TURN / sides, b = (i + 1) * TURN / sides;
            Vec3 innerA = ArcaneMesh.radial(center, u, v, inside, a), innerB = ArcaneMesh.radial(center, u, v, inside, b);
            Vec3 crestA = ArcaneMesh.radial(center, u, v, radius, a), crestB = ArcaneMesh.radial(center, u, v, radius, b);
            Vec3 outerA = ArcaneMesh.radial(center, u, v, outside, a), outerB = ArcaneMesh.radial(center, u, v, outside, b);
            pigment.shaded(innerA, veil, 0, innerB, veil, 0, crestB, rim, strong * .9F, crestA, rim, strong * .9F);
            pigment.shaded(crestA, rim, strong * .9F, crestB, rim, strong * .9F, outerB, veil, 0, outerA, veil, 0);
            light.shaded(innerA, veil, 0, innerB, veil, 0, crestB, rim, strong * .5F, crestA, rim, strong * .5F);
        }
    }

    /** Soft halo that always faces the viewer. */
    void glow(Vec3 center, double radius, double warmth, double alpha) {
        Vec3 view = eye.subtract(center).normalize(), u = perpendicular(view);
        disc(center, u, view.cross(u), radius, warmth, alpha);
    }

    void disc(Vec3 center, Vec3 u, Vec3 v, double radius, double warmth, double alpha) {
        if (alpha < .01 || radius < .01) { return; }
        int color = heat(warmth), rim = heat(warmth - .3), sides = 16;
        float strong = (float) Math.min(1, alpha);
        for (int i = 0; i < sides; i++) {
            double a = i * TURN / sides, b = (i + 1) * TURN / sides;
            Vec3 innerA = ArcaneMesh.radial(center, u, v, radius * .38, a), innerB = ArcaneMesh.radial(center, u, v, radius * .38, b);
            Vec3 outerA = ArcaneMesh.radial(center, u, v, radius, a), outerB = ArcaneMesh.radial(center, u, v, radius, b);
            pigment.shaded(center, color, strong * .72F, innerA, color, strong * .40F,
                    innerB, color, strong * .40F, center, color, strong * .72F);
            pigment.shaded(innerA, color, strong * .40F, outerA, rim, 0, outerB, rim, 0, innerB, color, strong * .40F);
            light.shaded(center, color, strong * .62F, innerA, color, strong * .30F,
                    innerB, color, strong * .30F, center, color, strong * .62F);
            light.shaded(innerA, color, strong * .30F, outerA, rim, 0, outerB, rim, 0, innerB, color, strong * .30F);
        }
    }

    /** Lumpy smoke. {@code warmth} lights it from within while it is still young. */
    void puff(Vec3 center, double radius, int seed, double warmth, double alpha) {
        if (alpha < .01 || radius < .02) { return; }
        Vec3 view = eye.subtract(center).normalize(), u = perpendicular(view), v = view.cross(u);
        int sides = 10;
        double turn = noise(seed) * TURN;
        int inside = VolumeMesh.blend(VolumeMesh.blend(SMOKE, ASH, noise(seed + 3) * .45),
                heat(.18 + warmth * .55), Mth.clamp(warmth, 0, .9));
        int outside = VolumeMesh.blend(SMOKE, ASH, .22 + noise(seed + 3) * .5);
        Vec3 lit = center.add(0, radius * .22, 0);
        float strong = (float) Math.min(1, alpha);
        for (int i = 0; i < sides; i++) {
            double a = turn + i * TURN / sides, b = a + TURN / sides;
            double ra = radius * (.82 + .26 * noise(seed + i * 7)), rb = radius * (.82 + .26 * noise(seed + (i + 1) % sides * 7));
            Vec3 innerA = ArcaneMesh.radial(center, u, v, ra * .62, a), innerB = ArcaneMesh.radial(center, u, v, rb * .62, b);
            pigment.shaded(lit, inside, strong, innerA, outside, strong * .86F, innerB, outside, strong * .86F, lit, inside, strong);
            pigment.shaded(innerA, outside, strong * .86F, ArcaneMesh.radial(center, u, v, ra, a), outside, 0,
                    ArcaneMesh.radial(center, u, v, rb, b), outside, 0, innerB, outside, strong * .86F);
        }
    }

    /** Tumbling flake of ash. Warm flakes keep a burning rim. */
    void flake(Vec3 center, double size, int seed, double time, double warmth) {
        size *= near(center);
        if (size < .008) { return; }
        double yaw = time * (.13 + .12 * noise(seed)) + seed, roll = time * .17 * signed(seed + 2) + seed * 2.1;
        Vec3 a = new Vec3(Math.cos(yaw), Math.sin(roll) * .7, Math.sin(yaw)).normalize();
        Vec3 b = a.cross(new Vec3(Math.sin(roll), Math.cos(roll), .3)).normalize();
        Vec3 u = a.scale(size), v = b.scale(size * (.55 + .4 * noise(seed + 4)));
        int color = VolumeMesh.blend(VolumeMesh.blend(0x4A4441, 0xA39A92, noise(seed + 6)),
                heat(.3 + warmth * .5), Mth.clamp(warmth, 0, 1));
        solid.quad(center.subtract(u).subtract(v), center.add(u).subtract(v), center.add(u).add(v), center.subtract(u).add(v), color, 1);
        if (warmth > .12) {
            Vec3 edge = u.scale(1.12), rise = v.scale(1.12);
            light.quad(center.subtract(edge).subtract(rise), center.add(edge).subtract(rise), center.add(edge).add(rise),
                    center.subtract(edge).add(rise), heat(.35 + warmth * .4), (float) Math.min(.8, warmth));
        }
    }

    /** Small square ember, in the scale of the game's own pixels. */
    void ember(Vec3 center, double size, double warmth, double alpha) {
        size *= near(center);
        if (alpha < .02 || size < .004) { return; }
        Vec3 view = eye.subtract(center).normalize(), u = perpendicular(view).scale(size), v = view.cross(u);
        Vec3 a = center.subtract(u).subtract(v), b = center.add(u).subtract(v), c = center.add(u).add(v), d = center.subtract(u).add(v);
        float strong = (float) Math.min(1, alpha);
        pigment.quad(a, b, c, d, heat(warmth), strong);
        light.quad(a, b, c, d, heat(warmth - .1), strong * .7F);
        int glow = heat(warmth - .2);
        for (int i = 0; i < 4; i++) {
            light.shaded(center, glow, strong * .5F, ArcaneMesh.radial(center, u, v, 3, i * TURN / 4), glow, 0,
                    ArcaneMesh.radial(center, u, v, 3, (i + 1) * TURN / 4), glow, 0, center, glow, strong * .5F);
        }
    }

    /** A cube of slag whose faces are split into basalt and molten cells. */
    void slag(Vec3 center, double size, int seed, double spin, double warmth) {
        size *= .4 + .6 * smooth((center.distanceTo(eye) - .5) / 1.7);
        if (size < .012) { return; }
        double yaw = spin + seed * 1.3, tilt = spin * .73 + seed * 2.1;
        Vec3 x = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3 y = new Vec3(-Math.sin(yaw) * Math.sin(tilt), Math.cos(tilt), Math.cos(yaw) * Math.sin(tilt));
        block(center, x, y, x.cross(y), size * .5, size * .5, size * .5, seed, warmth, 3);
    }

    /** Oriented block of slag; {@code cells} is the number of pixels along each face. */
    void block(Vec3 center, Vec3 x, Vec3 y, Vec3 z, double halfX, double halfY, double halfZ, int seed, double warmth, int cells) {
        Vec3 right = x.scale(halfX), up = y.scale(halfY), front = z.scale(halfZ);
        for (int face = 0; face < 6; face++) {
            int sign = face % 2 == 0 ? 1 : -1;
            Vec3 out = (face < 2 ? right : face < 4 ? up : front).scale(sign);
            if (out.dot(eye.subtract(center.add(out))) <= 0) { continue; }
            Vec3 u = face < 2 ? front : right, v = face == 2 || face == 3 ? front : up;
            double shade = face == 2 ? 1.2 : face == 3 ? .55 : face < 2 ? .78 : .95;
            Vec3 corner = center.add(out).subtract(u).subtract(v);
            Vec3 stepU = u.scale(2.0 / cells), stepV = v.scale(2.0 / cells);
            Vec3 lift = out.scale(.004 / out.length());
            for (int i = 0; i < cells; i++) {
                for (int j = 0; j < cells; j++) {
                    int id = seed * 97 + face * 31 + i * 7 + j * 13;
                    double molten = noise(id) - .38 - (1 - warmth) * .70;
                    Vec3 a = corner.add(stepU.scale(i)).add(stepV.scale(j)), b = a.add(stepU), c = b.add(stepV), d = a.add(stepV);
                    if (molten > 0) {
                        double glow = Math.min(.86, .27 + warmth * .34 + molten * .42);
                        solid.quad(a, b, c, d, heat(glow), 1);
                        light.quad(a.add(lift), b.add(lift), c.add(lift), d.add(lift), heat(glow - .12), .30F);
                    } else {
                        int stone = ROCK[(int) (noise(id + 3) * ROCK.length)];
                        solid.quad(a, b, c, d, VolumeMesh.blend(0x080606, stone, shade * .83), 1);
                    }
                }
            }
        }
    }

    /** Glowing fractures that open along a surface from {@code inner} to {@code outer}. */
    void cracks(Vec3 center, Vec3 u, Vec3 v, double inner, double outer, int count, int seed, double width,
                double warmth, double alpha) {
        if (alpha < .01 || outer - inner < .02) { return; }
        Vec3 normal = v.cross(u).normalize();
        for (int ray = 0; ray < count; ray++) {
            double angle = ray * TURN / count + signed(seed + ray) * .3;
            double reach = inner + (outer - inner) * (.62 + .38 * noise(seed + ray * 3));
            Vec3 last = ArcaneMesh.radial(center, u, v, inner, angle);
            for (int joint = 1; joint <= 5; joint++) {
                double t = joint / 5.0;
                Vec3 next = ArcaneMesh.radial(center, u, v, inner + (reach - inner) * t,
                        angle + signed(seed + ray * 11 + joint) * .22);
                fracture(last, next, normal, width * (1.12 - t), warmth * (1 - .4 * t), alpha);
                last = next;
            }
        }
    }

    /** One section of a glowing crack with a charred border. */
    void fracture(Vec3 from, Vec3 to, Vec3 normal, double width, double warmth, double alpha) {
        Vec3 lift = normal.scale(.005);
        pigment.line(from, to, normal, width * 2.1, 0x160C09, (float) alpha * .85F);
        pigment.line(from.add(lift), to.add(lift), normal, width, heat(warmth), (float) alpha);
        light.line(from.add(lift), to.add(lift), normal, width * 1.7, heat(warmth * .7), (float) alpha * .42F);
    }

    /** Irregular burn mark lying on a surface. */
    void scorch(Vec3 center, Vec3 u, Vec3 v, double radius, int seed, double alpha) {
        int sides = 16, soot = 0x120C0A;
        float strong = (float) alpha;
        for (int i = 0; i < sides; i++) {
            double a = i * TURN / sides, b = (i + 1) * TURN / sides;
            double ra = radius * (.74 + .3 * noise(seed + i)), rb = radius * (.74 + .3 * noise(seed + (i + 1) % sides));
            Vec3 innerA = ArcaneMesh.radial(center, u, v, ra * .55, a), innerB = ArcaneMesh.radial(center, u, v, rb * .55, b);
            pigment.shaded(center, soot, strong, innerA, soot, strong * .85F, innerB, soot, strong * .85F, center, soot, strong);
            pigment.shaded(innerA, soot, strong * .85F, ArcaneMesh.radial(center, u, v, ra, a), soot, 0,
                    ArcaneMesh.radial(center, u, v, rb, b), soot, 0, innerB, soot, strong * .85F);
        }
    }

    /** The grimoire's seal, readable against both a dark cave and a clear sky. */
    void seal(Vec3 center, Vec3 u, Vec3 v, double radius, double time, double alpha) {
        RunicSeal.solar(pigment, center, u, v, radius, time, (float) alpha);
        RunicSeal.incendiary(light, center, u, v, radius, time, (float) alpha * .62F);
    }

    /** Boiling sphere. {@code crust} covers it with ash plates: 1 is closed and 0 is a bare star. */
    void star(Vec3 center, double radius, double squash, double time, double crust, double warmth, double alpha, int detail) {
        int around = detail * 2, bands = detail;
        Vec3[][] grid = new Vec3[bands + 1][around + 1];
        int[][] tone = new int[bands + 1][around + 1];
        for (int row = 0; row <= bands; row++) {
            double latitude = -Math.PI / 2 + row * Math.PI / bands;
            for (int k = 0; k <= around; k++) {
                double theta = (k % around) * TURN / around;
                double boil = .5 + .20 * Math.sin(theta * 3 + latitude * 4 + time * .11)
                        + .16 * Math.sin(theta * 5 - latitude * 7 - time * .17)
                        + .14 * Math.sin(theta * 9 + 4 * Math.sin(latitude * 6 + time * .05)) * Math.sin(latitude * 13 - time * .13);
                double seam = Math.abs(Math.sin(theta * 4 + 1.7 * Math.sin(latitude * 5 + time * .012))
                        * Math.cos(latitude * 5 + Math.sin(theta * 3)));
                double plate = Mth.clamp((seam - (1 - crust) * 1.15) * 7, 0, 1);
                double swell = 1 + .035 * (boil - .5) + .03 * plate;
                Vec3 out = new Vec3(Math.cos(theta) * Math.cos(latitude), Math.sin(latitude) * squash,
                        Math.sin(theta) * Math.cos(latitude));
                grid[row][k] = center.add(out.scale(radius * swell));
                double facing = Math.abs(out.dot(eye.subtract(grid[row][k]).normalize()));
                int fire = heat(warmth * (.42 + .62 * boil) * (.72 + .28 * facing));
                tone[row][k] = VolumeMesh.blend(fire, VolumeMesh.blend(0x15100F, 0x4B403A, boil), plate * .96);
            }
        }
        ArcaneMesh skin = alpha > .985 ? solid : pigment;
        for (int row = 0; row < bands; row++) {
            for (int k = 0; k < around; k++) {
                Vec3 a = grid[row][k], b = grid[row][k + 1], c = grid[row + 1][k + 1], d = grid[row + 1][k];
                Vec3 middle = a.lerp(c, .5);
                Vec3 out = middle.subtract(center).multiply(1, 1 / (squash * squash), 1);
                if (out.dot(eye.subtract(middle)) < 0) { continue; }
                skin.coloredQuad(a, b, c, d, tone[row][k], tone[row][k + 1], tone[row + 1][k + 1], tone[row + 1][k], (float) alpha);
            }
        }
    }

    /** Flames standing on the silhouette of a sphere. */
    void corona(Vec3 center, double radius, double squash, int count, double height, double time, double warmth, double alpha) {
        Vec3 view = eye.subtract(center).normalize(), u = perpendicular(view), v = view.cross(u);
        for (int i = 0; i < count; i++) {
            double angle = i * TURN / count + time * .012 + .2 * signed(i + 60);
            Vec3 out = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            Vec3 drift = out.add(u.scale(-Math.sin(angle) * .5)).add(v.scale(Math.cos(angle) * .5));
            tongue(center.add(out.multiply(1, squash, 1).scale(radius * .93)), drift, height * (.55 + .75 * noise(i + 21)),
                    radius * 2.9 / count + height * .16, i * 5 + 2, time * .7, warmth, alpha);
        }
    }
}
