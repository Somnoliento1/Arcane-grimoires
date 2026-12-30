package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.CorruptedMageEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** The water of the drowned mage: his chain, his tentacles, his wave and the puddle he turns into. Times are in ticks. */
final class TideView {
    static final int WAVE_FADE = 8, TENTACLE_REST = 22, GEYSER_LIFE = 24;
    private static final int INK = 0x04111C, DEEP = 0x0A3350, SEA = 0x14759A, BRIGHT = 0x3FCFDC, FOAM = 0xE6FCFF;
    private static final int SKIN = 0x351A4C, FLESH = 0x8A4AA6, SUCKER = 0xF0B4EC, RUST = 0x6E4C3A;
    private static final int COLUMNS = 34;
    /** The section of the wave from its back to its foot, as distance to the front and height, and its colours. */
    private static final double[][] PROFILE = {{-2, 0}, {-1.4, .2}, {-.85, .55}, {-.4, .95}, {0, 1.18}, {.34, 1.16}, {.56, .96}, {.42, .74}, {.26, .5}, {.3, .2}, {.52, 0}};
    private static final int[] SHADES = {DEEP, SEA, SEA, 0x2AA3BE, BRIGHT, FOAM, FOAM, BRIGHT, SEA, DEEP, FOAM};

    private final AshFire mesh;
    private final ClientLevel world;
    private final double time;

    TideView(AshFire mesh, ClientLevel world, double time) {
        this.mesh = mesh;
        this.world = world;
        this.time = time;
    }

    // ---------- brushes ----------
    /** How lit a place is, for whatever is not water. */
    private double lit(Vec3 at) {
        var pos = BlockPos.containing(at);
        double sky = world.getBrightness(LightLayer.SKY, pos) / 15.0 * world.getSkyDarken(1), lamp = world.getBrightness(LightLayer.BLOCK, pos) / 15.0;
        return .3 + .7 * Math.max(sky, lamp);
    }

    /** A band of water that faces the viewer, with soft edges. */
    private void band(DoubleFunction<Vec3> path, int sections, DoubleUnaryOperator width, int edge, int core, DoubleUnaryOperator opacity) {
        Vec3 left = null, middle = null, right = null;
        float before = 0;
        for (int i = 0; i <= sections; i++) {
            double t = i / (double) sections;
            Vec3 at = path.apply(t), axis = path.apply(Math.min(1, t + .02)).subtract(path.apply(Math.max(0, t - .02)));
            Vec3 side = axis.scale(100).cross(mesh.eye.subtract(at)).normalize().scale(width.applyAsDouble(t) * .5);
            float alpha = (float) Mth.clamp(opacity.applyAsDouble(t), 0, 1);
            Vec3 a = at.subtract(side), b = at.add(side);
            if (middle != null && alpha + before > .01F) {
                mesh.pigment.shaded(left, edge, before * .25F, middle, core, before, at, core, alpha, a, edge, alpha * .25F);
                mesh.pigment.shaded(middle, core, before, right, edge, before * .25F, b, edge, alpha * .25F, at, core, alpha);
                mesh.light.shaded(left, edge, 0, middle, core, before * .3F, at, core, alpha * .3F, a, edge, 0);
                mesh.light.shaded(middle, core, before * .3F, right, edge, 0, b, edge, 0, at, core, alpha * .3F);
            }
            left = a;
            middle = at;
            right = b;
            before = alpha;
        }
    }

    /** A square drop, as big as the pixels of the game. */
    private void drop(Vec3 at, double size, int color, double alpha) {
        size *= mesh.near(at);
        if (size < .006 || alpha < .02) { return; }
        Vec3 view = mesh.eye.subtract(at).normalize(), u = perpendicular(view).scale(size), v = view.cross(u);
        mesh.pigment.quad(at.subtract(u).subtract(v), at.add(u).subtract(v), at.add(u).add(v), at.subtract(u).add(v), color, (float) Math.min(1, alpha));
        mesh.light.quad(at.subtract(u).subtract(v), at.add(u).subtract(v), at.add(u).add(v), at.subtract(u).add(v), color, (float) Math.min(1, alpha) * .2F);
    }

    /** Drops thrown out from a point. */
    private void splash(Vec3 from, int count, double out, double up, double age, int seed, double size) {
        for (int i = 0; i < count; i++) {
            double lift = up * (.6 + .6 * noise(seed + i * 3)), life = 2 * lift / .035;
            if (age > life) { continue; }
            Vec3 speed = ArcaneMesh.radial(new Vec3(0, lift, 0), EAST, SOUTH, out * (.4 + .8 * noise(seed + i * 5)), i * GOLDEN);
            drop(fall(from, speed, age, .0175), size * (.6 + .8 * noise(seed + i)) * (1 - .4 * age / life), i % 3 == 0 ? BRIGHT : FOAM, .95);
        }
    }

    private void foamRing(Vec3 center, double radius, double width, double alpha) {
        if (alpha < .01 || radius < .03) { return; }
        int sides = 28;
        float strong = (float) Math.min(1, alpha);
        for (int i = 0; i < sides; i++) {
            double a = i * TURN / sides, b = (i + 1) * TURN / sides;
            double ra = radius * (1 + .045 * Math.sin(a * 5 + time * .25)), rb = radius * (1 + .045 * Math.sin(b * 5 + time * .25));
            Vec3 crestA = ArcaneMesh.radial(center, EAST, SOUTH, ra, a), crestB = ArcaneMesh.radial(center, EAST, SOUTH, rb, b);
            mesh.pigment.shaded(ArcaneMesh.radial(center, EAST, SOUTH, Math.max(0, ra - width), a), SEA, 0, ArcaneMesh.radial(center, EAST, SOUTH, Math.max(0, rb - width), b), SEA, 0,
                    crestB, FOAM, strong, crestA, FOAM, strong);
            mesh.pigment.shaded(crestA, FOAM, strong, crestB, FOAM, strong,
                    ArcaneMesh.radial(center, EAST, SOUTH, rb + width * .3, b), BRIGHT, 0, ArcaneMesh.radial(center, EAST, SOUTH, ra + width * .3, a), BRIGHT, 0);
        }
    }

    /** Black water that has no bottom, with a lit shore. */
    private void puddle(Vec3 center, double radius, int seed, double alpha) {
        if (alpha < .01 || radius < .03) { return; }
        int sides = 26;
        float strong = (float) Math.min(1, alpha);
        Vec3[] shore = new Vec3[sides + 1], inner = new Vec3[sides + 1];
        for (int i = 0; i <= sides; i++) {
            double angle = i * TURN / sides;
            double far = radius * (1 + .09 * Math.sin(angle * 3 + seed + time * .11) + .05 * Math.sin(angle * 5 - time * .17));
            shore[i] = ArcaneMesh.radial(center, EAST, SOUTH, far, angle);
            inner[i] = ArcaneMesh.radial(center, EAST, SOUTH, far * .8, angle);
        }
        for (int i = 0; i < sides; i++) {
            mesh.pigment.shaded(center, INK, strong * .96F, inner[i], INK, strong * .93F, inner[i + 1], INK, strong * .93F, center, INK, strong * .96F);
            mesh.pigment.shaded(inner[i], INK, strong * .93F, shore[i], BRIGHT, strong * .85F, shore[i + 1], BRIGHT, strong * .85F, inner[i + 1], INK, strong * .93F);
        }
        for (int i = 0; i < 2; i++) {
            double wave = Mth.frac(time * .035 + i * .5);
            foamRing(center.add(0, .01, 0), radius * .85 * wave, .12, strong * .4 * (1 - wave));
        }
    }

    // ---------- the mage himself ----------
    /** Water keeps running off him, and small bubbles leave the jellyfish. */
    void soak(CorruptedMageEntity mage, Vec3 feet, Vec3 head, Vec3 palm, double casting) {
        int seed = mage.getId() * 11;
        boolean puddle = mage.casting() == CorruptedMageEntity.SINK && casting > 5 && casting < CorruptedMageEntity.RISE + 6;
        if (puddle) { sunk(feet, seed, casting); }
        if (mage.casting() == CorruptedMageEntity.SINK && casting > CorruptedMageEntity.MELTED - 2 && casting < CorruptedMageEntity.RISE) { return; }
        for (int i = 0; i < 6; i++) {
            double cycle = time * .03 + noise(seed + i), down = Mth.frac(cycle);
            int turn = seed + i + 31 * Mth.floor(cycle);
            Vec3 rim = ArcaneMesh.radial(head.add(0, -.1, 0), EAST, SOUTH, .36, noise(turn) * TURN);
            drop(rim.add(0, -down * down * 1.5, 0), .017, BRIGHT, .9 * (1 - down));
        }
        for (int i = 0; i < 5; i++) {
            double cycle = time * .014 + noise(seed + i + 50), up = Mth.frac(cycle);
            int turn = seed + i + 17 * Mth.floor(cycle);
            Vec3 at = head.add(.5 * signed(turn), -.5 + 1.5 * up, .5 * signed(turn + 5)).add(.06 * Math.sin(time * .2 + i), 0, .06 * Math.cos(time * .17 + i));
            bubble(at, .035 + .03 * noise(turn + 2), Math.sin(up * Math.PI) * .8);
        }
        if (mage.casting() < 0 || mage.casting() == CorruptedMageEntity.ANCHOR) { return; }
        // A thread of water turns around the hand that casts.
        for (int i = 0; i < 2; i++) {
            double start = time * .35 + i * Math.PI;
            band(t -> palm.add(Math.cos(start + t * 5) * (.18 + .22 * t), -.35 + .8 * t, Math.sin(start + t * 5) * (.18 + .22 * t)), 12, t -> .11 * Math.sin(t * Math.PI) + .01, SEA, BRIGHT, t -> .85 * Math.sin(t * Math.PI));
        }
    }

    private void bubble(Vec3 at, double size, double alpha) {
        size *= mesh.near(at);
        if (alpha < .03 || size < .01) { return; }
        Vec3 view = mesh.eye.subtract(at).normalize(), u = perpendicular(view), v = view.cross(u);
        for (int i = 0; i < 8; i++) {
            double a = i * TURN / 8, b = (i + 1) * TURN / 8;
            mesh.pigment.shaded(ArcaneMesh.radial(at, u, v, size * .7, a), BRIGHT, 0, ArcaneMesh.radial(at, u, v, size * .7, b), BRIGHT, 0,
                    ArcaneMesh.radial(at, u, v, size, b), FOAM, (float) alpha, ArcaneMesh.radial(at, u, v, size, a), FOAM, (float) alpha);
        }
        drop(at.add(u.scale(-size * .35)).add(v.scale(size * .35)), size * .16, FOAM, alpha);
    }

    private void sunk(Vec3 feet, int seed, double casting) {
        double grow = ease((casting - 5) / 5), shut = 1 - smooth((casting - CorruptedMageEntity.RISE - 1) / 5);
        Vec3 ground = feet.add(0, .045, 0);
        puddle(ground, 1.15 * grow * shut, seed, grow * shut);
        double left = CorruptedMageEntity.RISE - casting;
        if (left > 0 && left < CorruptedMageEntity.RISE - CorruptedMageEntity.SETTLED + 2) {
            // He is about to come out: the ring shows how far the water will reach.
            double near = 1 - left / (CorruptedMageEntity.RISE - CorruptedMageEntity.SETTLED + 2);
            foamRing(ground.add(0, .02, 0), CorruptedMageEntity.GEYSER_RADIUS, .3, .95);
            foamRing(ground.add(0, .02, 0), CorruptedMageEntity.GEYSER_RADIUS * near, .7, .7);
        }
        for (int i = 0; i < 9; i++) {
            double cycle = time * (left < 8 ? .12 : .06) + noise(seed + i), up = Mth.frac(cycle);
            int turn = seed + i + 13 * Mth.floor(cycle);
            bubble(ArcaneMesh.radial(ground, EAST, SOUTH, .85 * noise(turn), noise(turn + 1) * TURN).add(0, up * (left < 8 ? 1.1 : .45), 0), .05 + .05 * noise(turn + 2), (1 - up) * grow * shut);
        }
    }

    // ---------- the anchor ----------
    /** The strip it will fly over. It stays still, so it only has to be left. */
    void aim(Vec3 feet, Vec3 way, double age, double ticks) {
        Vec3 flat = way.multiply(1, 0, 1).normalize(), side = new Vec3(-flat.z, 0, flat.x);
        double fade = Math.min(1, age / 2) * (1 - smooth((age - ticks) / 5)), reach = CorruptedMageEntity.ANCHOR_RANGE * ease((age + 1) / 4);
        int parts = 24;
        for (int i = 0; i < parts; i++) {
            double from = reach * i / parts, to = reach * (i + 1) / parts;
            Vec3 a = floor(feet.add(flat.scale(from))), b = floor(feet.add(flat.scale(to)));
            if (a == null || b == null) { return; }
            float strong = (float) (fade * (1 - .5 * i / parts));
            mesh.pigment.shaded(a.subtract(side.scale(.42)), DEEP, strong * .6F, a.add(side.scale(.42)), DEEP, strong * .6F, b.add(side.scale(.42)), DEEP, strong * .6F, b.subtract(side.scale(.42)), DEEP, strong * .6F);
            for (int edge = -1; edge <= 1; edge += 2) {
                Vec3 out = side.scale(edge * .47), in = side.scale(edge * .38);
                mesh.pigment.quad(a.add(in), a.add(out), b.add(out), b.add(in), Mth.frac(i * .25 - time * .2) < .5 ? FOAM : BRIGHT, strong * .95F);
            }
        }
    }

    /** The floor near a point, or nothing if there is none. */
    private Vec3 floor(Vec3 near) {
        var hit = world.clip(new ClipContext(near.add(0, 1.4, 0), near.add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? null : hit.getLocation().add(0, .04, 0);
    }

    /** The links go from his hand to the ring, and hang when nothing pulls. */
    void chain(Vec3 hand, Vec3 ring, double slack) {
        double length = hand.distanceTo(ring);
        int links = Mth.clamp((int) (length / .23), 1, 100);
        Vec3 before = hand;
        double light = lit(hand.lerp(ring, .5));
        for (int i = 1; i <= links; i++) {
            double t = i / (double) links;
            Vec3 next = hand.lerp(ring, t).add(0, -slack * 4 * t * (1 - t), 0);
            Vec3 way = next.subtract(before).normalize(), u = perpendicular(way), v = way.cross(u);
            Vec3 wide = (i % 2 == 0 ? u : v).scale(.075), thin = (i % 2 == 0 ? v : u).scale(.028);
            Vec3 from = before.subtract(way.scale(.03)), to = next.add(way.scale(.03));
            for (int side = -1; side <= 1; side += 2) {
                Vec3 rail = wide.scale(side * .75);
                box(from.add(rail), to.add(rail), wide.scale(.3), thin, RUST, light * (side < 0 ? .8 : 1.05));
            }
            before = next;
        }
        for (int i = 0; i < links / 3; i++) {
            double cycle = time * .08 + noise(i), down = Mth.frac(cycle);
            Vec3 at = hand.lerp(ring, noise(i + 7 * Mth.floor(cycle)));
            drop(at.add(0, -slack - down * down * .9, 0), .022, BRIGHT, 1 - down);
        }
    }

    private void box(Vec3 from, Vec3 to, Vec3 u, Vec3 v, int color, double light) {
        int bright = VolumeMesh.blend(0, color, Math.min(1, light)), dark = VolumeMesh.blend(0, color, Math.min(1, light * .7));
        var skin = mesh.solid;
        skin.quad(from.subtract(u).add(v), from.add(u).add(v), to.add(u).add(v), to.subtract(u).add(v), bright, 1);
        skin.quad(from.add(u).subtract(v), from.subtract(u).subtract(v), to.subtract(u).subtract(v), to.add(u).subtract(v), dark, 1);
        skin.quad(from.add(u).add(v), from.add(u).subtract(v), to.add(u).subtract(v), to.add(u).add(v), dark, 1);
        skin.quad(from.subtract(u).subtract(v), from.subtract(u).add(v), to.subtract(u).add(v), to.subtract(u).subtract(v), dark, 1);
    }

    void trail(Vec3 at, Vec3 way, double age) {
        Vec3 u = perpendicular(way), v = way.cross(u);
        for (int i = 0; i < 3; i++) {
            double start = age * .9 + i * TURN / 3;
            band(t -> at.subtract(way.scale(2.6 * t)).add(ArcaneMesh.radial(Vec3.ZERO, u, v, .3 + .15 * t, start - t * 5)), 10, t -> .22 * (1 - t) + .02, SEA, BRIGHT, t -> .8 * (1 - t));
        }
        for (int i = 0; i < 10; i++) {
            Vec3 behind = at.subtract(way.scale(i * .28)).add(.25 * signed(i + (int) time * 3), -.03 * i, .25 * signed(i + 9 + (int) time * 3));
            drop(behind, .035 * (1 - i / 11.0), FOAM, .9);
        }
    }

    void caught(Vec3 at, double age, int seed) {
        if (age < 14) { splash(at, 16, .13, .16, age, seed, .05); }
    }

    // ---------- the tentacles ----------
    void tentacle(Vec3 root, Vec3 reach, double age, double slam, int seed) {
        Vec3 ground = root.add(0, .03, 0), along = reach.normalize(), side = new Vec3(-along.z, 0, along.x);
        double full = reach.length(), after = age - slam, gone = smooth((after - 9) / 10);
        double open = ease(age / 5) * (1 - smooth((after - 13) / 8));
        puddle(ground, .85 * open, seed, open);
        if (after < 0) { shadow(ground, along, side, full, age / slam, Math.min(1, age / 4)); }
        double length = (full + .25) * ease((age - 4) / 8) * (1 - gone);
        if (length > .1) {
            // Upright it leans back and curls its tip. Then all of it falls forwards at once.
            double fall = Math.pow(Mth.clamp((age - slam + 3.4) / 3.4, 0, 1), 2.4), wind = smooth((age - 11) / 6) * (1 - fall);
            int sections = 16, sides = 9;
            Vec3 at = ground.subtract(0, .15, 0);
            double light = lit(ground.add(0, 1, 0));
            Vec3[] before = null;
            for (int i = 0; i <= sections; i++) {
                double t = i / (double) sections, sway = .22 * Math.sin(time * .28 + seed - t * 3) * t * (1 - fall);
                double upright = -.42 * wind * (1 - t) + (1.9 - .7 * wind) * Math.pow(t, 2.2), flat = Math.PI / 2 * Math.min(1, t * 5 + .25) + .16 * Math.sin(t * 9 + after * .5) * Math.exp(-Math.max(0, after) * .3);
                double lean = upright + (flat - upright) * fall;
                Vec3 way = UP.scale(Math.cos(lean)).add(along.scale(Math.sin(lean))).add(side.scale(sway)).normalize();
                Vec3 out = way.cross(side).normalize(), wide = out.cross(way);
                double thick = (.36 * Math.pow(1 - t, .75) + .05) * Math.min(1, length / 2.5) * (1 + .1 * fall);
                Vec3 center = fall > .98 ? new Vec3(at.x, Math.max(at.y, ground.y + thick * .6), at.z) : at;
                Vec3[] ring = new Vec3[sides + 1];
                for (int k = 0; k <= sides; k++) { ring[k] = ArcaneMesh.radial(center, wide, out, thick, k * TURN / sides); }
                if (before != null) {
                    for (int k = 0; k < sides; k++) {
                        Vec3 normal = ring[k].add(ring[k + 1]).scale(.5).subtract(center).normalize();
                        double shade = (.62 + .28 * normal.y + .1 * Math.abs(normal.x)) * light;
                        boolean spot = noise(seed + i * 13 + k * 7) > .82;
                        // Its belly is paler: it is the side that comes down.
                        double belly = Mth.clamp(-normal.dot(out), 0, 1);
                        int color = VolumeMesh.blend(VolumeMesh.blend(SKIN, FLESH, .25 + .6 * t + (spot ? .3 : 0)), 0xC890CE, belly * .6);
                        mesh.solid.quad(before[k], before[k + 1], ring[k + 1], ring[k], VolumeMesh.blend(0, color, Math.min(1, shade * 1.25)), 1);
                    }
                    if (i > 1 && i < sections - 1) {
                        for (int hand = -1; hand <= 1; hand += 2) {
                            Vec3 cup = center.subtract(out.scale(thick * .93)).add(wide.scale(hand * thick * .42));
                            mesh.solid.quad(cup.subtract(wide.scale(thick * .24)).subtract(way.scale(thick * .24)), cup.add(wide.scale(thick * .24)).subtract(way.scale(thick * .24)),
                                    cup.add(wide.scale(thick * .24)).add(way.scale(thick * .24)), cup.subtract(wide.scale(thick * .24)).add(way.scale(thick * .24)), VolumeMesh.blend(0, SUCKER, Math.min(1, light)), 1);
                        }
                    }
                }
                before = ring;
                at = at.add(way.scale(length / sections));
            }
        }
        if (age > 4 && age < 20) { splash(ground, 14, .1, .17, age - 4, seed, .045); }
        if (after >= 0 && after < 16) {
            for (int i = 0; i < 6; i++) { splash(ground.add(along.scale(full * (i + .5) / 6)), 7, .13, .14, after, seed + i * 41, .055); }
            double spread = ease(after / 6), fade = 1 - smooth(after / 11);
            for (int hand = -1; hand <= 1; hand += 2) {
                Vec3 out = side.scale(hand * (.35 + .9 * spread));
                Vec3 a = ground.add(out), b = a.add(along.scale(full)), in = side.scale(-hand * .5);
                mesh.pigment.shaded(a.add(in), SEA, 0, b.add(in), SEA, 0, b, FOAM, (float) fade, a, FOAM, (float) fade * .6F);
            }
        }
    }

    /** Where it will fall. The mark fills up from its root, and it comes down when the end is reached. */
    private void shadow(Vec3 ground, Vec3 along, Vec3 side, double full, double done, double alpha) {
        double width = .62;
        float strong = (float) alpha;
        Vec3 up = new Vec3(0, .015, 0), near = ground.add(along.scale(.5)).add(up), far = ground.add(along.scale(full)).add(up), now = near.lerp(far, done);
        mesh.pigment.quad(near.subtract(side.scale(width)), near.add(side.scale(width)), far.add(side.scale(width)), far.subtract(side.scale(width)), INK, strong * .42F);
        mesh.pigment.shaded(near.subtract(side.scale(width)), FLESH, strong * .3F, near.add(side.scale(width)), FLESH, strong * .3F, now.add(side.scale(width)), SUCKER, strong * .75F, now.subtract(side.scale(width)), SUCKER, strong * .75F);
        for (int edge = -1; edge <= 1; edge += 2) {
            Vec3 out = side.scale(edge * width), in = side.scale(edge * (width - .08));
            mesh.pigment.quad(near.add(in), near.add(out), far.add(out), far.add(in), SUCKER, strong);
        }
        mesh.pigment.quad(far.subtract(side.scale(width)), far.add(side.scale(width)), far.add(side.scale(width)).subtract(along.scale(.08)), far.subtract(side.scale(width)).subtract(along.scale(.08)), SUCKER, strong);
    }

    // ---------- the wave ----------
    /** A piece of its surface: two corners of the lower side and two of the upper one. */
    private record Patch(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int low, int high, float alphaA, float alphaB, float alphaC, float alphaD, double far) {}

    void wave(Vec3 start, Vec3 speed, double age, double ticks, int seed) {
        Vec3 ahead = speed.normalize(), side = new Vec3(-ahead.z, 0, ahead.x);
        double grown = ease((age + 1) / 4), left = smooth((age - ticks) / WAVE_FADE), tall = grown * (1 - left);
        Vec3 front = start.add(speed.scale(Math.min(age, ticks)));
        Vec3[] before = null;
        float edgeBefore = 0;
        Vec3 lastFoot = start;
        var patches = new ArrayList<Patch>();
        // Where each drop is, and its size and how opaque it is.
        var drops = new ArrayList<Vec3[]>();
        for (int c = 0; c <= COLUMNS; c++) {
            double across = c / (double) COLUMNS * 2 - 1, end = Math.pow(1 - Math.pow(Math.abs(across), 4), .7);
            Vec3 line = front.add(side.scale(across * CorruptedMageEntity.WAVE_WIDTH / 2)).add(ahead.scale(-.7 * across * across + .12 * Math.sin(across * 7 + time * .3)));
            Vec3 foot = floor(new Vec3(line.x, lastFoot.y, line.z));
            if (foot == null) { foot = new Vec3(line.x, lastFoot.y, line.z); }
            lastFoot = foot;
            double height = tall * (.35 + .65 * end) * (1 + .1 * Math.sin(across * 9 - time * .45 + seed));
            Vec3[] ring = new Vec3[PROFILE.length];
            for (int p = 0; p < ring.length; p++) {
                double churn = p > 0 && p < ring.length - 1 ? .05 * Math.sin(time * .6 + p * 1.7 + c * .7) : 0;
                ring[p] = foot.add(ahead.scale(PROFILE[p][0] * (.6 + .4 * grown) + churn - .8 * left * PROFILE[p][1])).add(0, PROFILE[p][1] * height + churn * .5, 0);
            }
            float edge = (float) ((c == 0 || c == COLUMNS ? 0 : .92) * (1 - left * left));
            if (before != null) {
                for (int p = 0; p + 1 < ring.length; p++) {
                    float lowA = p == 0 ? 0 : 1, streak = p > 1 && noise(c * 7 + p * 3 + seed + 5 * Mth.floor(time * .3)) > .74 ? .3F : 0;
                    int from = VolumeMesh.blend(SHADES[p], FOAM, streak), to = VolumeMesh.blend(SHADES[p + 1], FOAM, streak);
                    patches.add(new Patch(before[p], ring[p], ring[p + 1], before[p + 1], from, to, edgeBefore * lowA, edge * lowA, edge, edgeBefore,
                            before[p].add(ring[p + 1]).scale(.5).distanceToSqr(mesh.eye)));
                }
                mesh.light.shaded(before[3], SEA, 0, ring[3], SEA, 0, ring[5], BRIGHT, edge * .35F, before[5], BRIGHT, edgeBefore * .35F);
            }
            for (int k = 0; k < 2; k++) {
                int id = seed + c * 19 + k;
                double cycle = time * .09 + noise(id), old = Mth.frac(cycle);
                Vec3 off = ring[5].add(ahead.scale(.1 + .7 * old)).add(side.scale(.2 * signed(id + Mth.floor(cycle)))).add(0, .55 * old - 1.5 * old * old, 0);
                drops.add(new Vec3[]{off, new Vec3(.045 * (1 - .5 * old), edge * (1 - old), 0)});
            }
            drops.add(new Vec3[]{ring[10].add(ahead.scale(.22 * noise(c + (int) time))).add(side.scale(.12 * signed(c * 3 + (int) time))), new Vec3(.035 + .035 * noise(c * 5), edge * .8, 0)});
            before = ring;
            edgeBefore = edge;
        }
        // It folds over itself and the water lets see through: the farthest part has to be painted first.
        patches.sort(Comparator.comparingDouble(patch -> -patch.far));
        for (var patch : patches) { mesh.pigment.shaded(patch.a, patch.low, patch.alphaA, patch.b, patch.low, patch.alphaB, patch.c, patch.high, patch.alphaC, patch.d, patch.high, patch.alphaD); }
        for (var one : drops) { drop(one[0], one[1].x, FOAM, one[1].y); }
    }

    // ---------- the geyser ----------
    void geyser(Vec3 at, double age, int seed) {
        Vec3 ground = at.add(0, .05, 0);
        double up = ease(age / 4), fade = 1 - smooth((age - 5) / 10), height = 3.4 * up * (.35 + .65 * fade);
        if (fade > .01) {
            for (int i = 0; i < 9; i++) {
                double angle = i * TURN / 9 + age * .1;
                Vec3 out = ArcaneMesh.radial(Vec3.ZERO, EAST, SOUTH, 1, angle);
                band(t -> ground.add(out.scale(.45 + .15 * t + 1.1 * t * t * up)).add(0, height * (1.25 * t - .42 * t * t * t), 0), 9, t -> .62 * (1 - .55 * t), i % 2 == 0 ? SEA : DEEP, i % 3 == 0 ? FOAM : BRIGHT, t -> .85 * fade * Math.min(1, (1.05 - t) * 4));
            }
        }
        foamRing(ground, .5 + (CorruptedMageEntity.GEYSER_RADIUS - .2) * ease(age / 7), .7, 1 - smooth(age / 12));
        splash(ground.add(0, .3, 0), 34, .17, .3, age, seed, .07);
    }
}
