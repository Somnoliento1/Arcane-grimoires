package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.client.vfx.DuelView.Ink;
import com.arcanegrimoires.client.vfx.DuelView.Mark;
import com.arcanegrimoires.duel.DuelCue;
import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.DuelMagic;
import com.arcanegrimoires.duel.Guardian;
import com.arcanegrimoires.duel.ScribeEntity;
import com.arcanegrimoires.duel.ScribeMoves;
import com.arcanegrimoires.duel.ScribeTrial;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

import static com.arcanegrimoires.client.vfx.AshFire.*;
import static com.arcanegrimoires.client.vfx.DuelView.*;
import static com.arcanegrimoires.client.vfx.VolumeMesh.blend;

/** What the corrupted scribe does with the three legendary grimoires, and the clock that strikes twelve. */
final class ScribeLegends {
    private static final int NIGHT = 0x0A0620, GOLD = 0xE6A82C, CREAM = 0xFFF0B0, BRONZE = 0x7A5214, STAR = 0xFFE9A8, VOID = 0x7C5CFF, HAZE = 0x9FD8FF, BACK = 0x66B8FF, STONE = 0x6A5A66, PALE = 0x8D7A86, CORE = 0xD070FF;

    private ScribeLegends() {}

    // ---------- brushes ----------

    /** A slice of floor between two angles. */
    private static void slice(Mark mark, double first, double last, double inner, double outer, int color, float from, float to) {
        if (outer - inner < .02 || last - first < .002) { return; }
        int sides = Math.clamp((int) ((last - first) * outer * 1.3), 2, 60), steps = Math.max(1, (int) Math.ceil((outer - inner) / 1.1));
        for (int step = 0; step < steps; step++) {
            double near = Mth.lerp(step / (double) steps, inner, outer), far = Mth.lerp((step + 1.0) / steps, inner, outer);
            float alphaA = Mth.lerp(step / (float) steps, from, to), alphaB = Mth.lerp((step + 1F) / steps, from, to);
            for (int i = 0; i < sides; i++) {
                double u = Mth.lerp(i / (double) sides, first, last), v = Mth.lerp((i + 1.0) / sides, first, last);
                ink.shaded(mark.polar(near, u, LIFT), color, alphaA, mark.polar(near, v, LIFT), color, alphaA, mark.polar(far, v, LIFT), color, alphaB, mark.polar(far, u, LIFT), color, alphaB);
            }
        }
    }

    private static void arc(Mark mark, double first, double last, double radius, double wide, int color, float alpha) {
        int sides = Math.max(2, (int) (Math.abs(last - first) * radius * 1.6));
        for (int i = 0; i < sides; i++) { ink.line(mark.polar(radius, Mth.lerp(i / (double) sides, first, last), LIFT + .012), mark.polar(radius, Mth.lerp((i + 1.0) / sides, first, last), LIFT + .012), UP, wide, color, alpha); }
    }

    private static void spoke(Mark mark, double angle, double from, double to, double wide, int color, float alpha) {
        int steps = Math.max(1, (int) Math.ceil((to - from) / 1.2));
        for (int i = 0; i < steps; i++) { ink.line(mark.polar(Mth.lerp(i / (double) steps, from, to), angle, LIFT + .013), mark.polar(Mth.lerp((i + 1.0) / steps, from, to), angle, LIFT + .013), UP, wide, color, alpha); }
    }

    private static final String[] NUMERALS = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};

    /** A Roman number that stands on the floor with its feet towards the middle of the dial. */
    private static void numeral(Mark mark, int hour, double angle, double radius, double size, int color, float alpha) {
        String text = NUMERALS[Math.floorMod(hour, 12)];
        double wide = 0, reach = size * .5;
        for (char c : text.toCharArray()) { wide += c == 'I' ? .34 : .66; }
        double at = -wide / 2;
        for (char c : text.toCharArray()) {
            double own = c == 'I' ? .34 : .66, a = at + own * .5 - .2, b = at + own * .5 + .2, m = at + own * .5;
            if (c == 'I') { letter(mark, angle, radius, m, -1, m, 1, size, reach, color, alpha); }
            else if (c == 'V') { letter(mark, angle, radius, a, 1, m, -1, size, reach, color, alpha); letter(mark, angle, radius, b, 1, m, -1, size, reach, color, alpha); }
            else { letter(mark, angle, radius, a, 1, b, -1, size, reach, color, alpha); letter(mark, angle, radius, b, 1, a, -1, size, reach, color, alpha); }
            at += own;
        }
    }

    private static void letter(Mark mark, double angle, double radius, double x, double y, double x2, double y2, double size, double reach, int color, float alpha) {
        Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), side = new Vec3(-out.z, 0, out.x), root = mark.cue.at().add(out.scale(radius));
        Vec3 a = mark.lay(root.add(side.scale(x * size)).add(out.scale(y * reach)), LIFT + .018), b = mark.lay(root.add(side.scale(x2 * size)).add(out.scale(y2 * reach)), LIFT + .018);
        ink.line(a, b, UP, size * .24, NIGHT, .6F * alpha);
        ink.line(a.add(0, .003, 0), b.add(0, .003, 0), UP, size * .12, color, alpha);
    }

    /** The hand of a clock, with a body: a long blade with a ring near its point and a tail. */
    private static void hand(Vec3 hub, Vec3 out, Vec3 up, double length, double wide, int main, int edge, float alpha) {
        Vec3 across = out.cross(up).normalize();
        double[][] shape = {{-.16, .5}, {-.02, .28}, {.10, 1}, {.62, .55}, {.66, 1.25}, {.74, 1.25}, {.79, .5}, {1, 0}};
        for (int i = 0; i < shape.length - 1; i++) {
            Vec3 a = hub.add(out.scale(shape[i][0] * length)), b = hub.add(out.scale(shape[i + 1][0] * length)), ridgeA = a.add(up.scale(wide * .5 * Math.min(1, shape[i][1]))), ridgeB = b.add(up.scale(wide * .5 * Math.min(1, shape[i + 1][1])));
            for (int side = -1; side <= 1; side += 2) {
                Vec3 p = a.add(across.scale(side * shape[i][1] * wide)), q = b.add(across.scale(side * shape[i + 1][1] * wide));
                ink.quad(p, q, ridgeB, ridgeA, side > 0 ? main : blend(main, BRONZE, .55), alpha);
                ink.line(p, q, up, wide * .16, edge, alpha);
            }
        }
        light.line(hub, hub.add(out.scale(length)).add(up.scale(wide * .3)), up, wide * .3, edge, .5F * alpha);
    }

    /** A ball of stone with burning cracks, lit from above. */
    private static void ball(Vec3 at, double radius, double spin, int seed, int low, int high, int vein, double heat, int rows) {
        int sides = rows * 2;
        double tilt = .5;
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < sides; k++) {
                Vec3[] p = new Vec3[4];
                Vec3 out = Vec3.ZERO;
                for (int i = 0; i < 4; i++) {
                    int r = row + (i > 1 ? 1 : 0), s = (k + (i == 1 || i == 2 ? 1 : 0)) % sides;
                    double lat = Math.PI * r / rows - Math.PI / 2, turn = TURN * s / sides + spin, lump = 1 + .10 * signed(seed + r * 37 + (r == 0 || r == rows ? 0 : s) * 11);
                    Vec3 way = new Vec3(Math.cos(lat) * Math.cos(turn), Math.sin(lat), Math.cos(lat) * Math.sin(turn)).zRot((float) tilt);
                    p[i] = at.add(way.scale(radius * lump));
                    out = out.add(way);
                }
                if (out.dot(eye.subtract(p[0])) <= 0) { continue; }
                int own = seed + row * 53 + k * 7;
                double patch = .5 + .5 * Math.sin(k * 1.3 + row * .9 + seed) * Math.cos(row * 1.7 - k * .6);
                int tone = blend(low, high, patch * .7 + noise(own) * .3);
                tone = blend(tone, 0x0C0812, Math.clamp(.40 - out.y * .12, 0, .75));
                // The side that falls burns, and the rest is torn by cracks.
                tone = blend(tone, vein, heat * Math.clamp(.30 - out.y * .17 + .25 * patch, 0, .85));
                solid.quad(p[0], p[1], p[2], p[3], tone, 1);
                Vec3 normal = out.normalize(), lift = normal.scale(radius * .012);
                for (int i = 0; i < 2; i++) {
                    if (noise(own + 3 + i * 5) < .24 + heat * .22) { ink.line(p[1].add(lift), p[i * 2].add(lift), normal, radius * (.02 + .035 * noise(own + 9)), blend(vein, 0xFFD890, .25 * heat), 1); }
                }
            }
        }
    }

    /** A line of light that goes from one place to another, with stars that turn around it. */
    private static void lance(Vec3 a, Vec3 b, double half, double age, Ink c, float power) {
        if (power < .02F) { return; }
        Vec3 way = b.subtract(a), axis = way.normalize(), u = perpendicular(axis), v = axis.cross(u), side = axis.cross(eye.subtract(a.lerp(b, .5))).normalize();
        double[] wide = {1.5, .95, .42};
        int[] tone = {c.dark(), c.main(), STAR};
        for (int i = 0; i < 3; i++) { Vec3 s = side.scale(half * wide[i]); ink.quad(a.subtract(s), a.add(s), b.add(s), b.subtract(s), tone[i], (i == 0 ? .5F : .95F) * power); }
        Vec3 glow = side.scale(half * 2.2);
        light.shaded(a, c.main(), .6F * power, b, c.main(), .6F * power, b.add(glow), c.main(), 0, a.add(glow), c.main(), 0);
        light.shaded(a, c.main(), .6F * power, b, c.main(), .6F * power, b.subtract(glow), c.main(), 0, a.subtract(glow), c.main(), 0);
        int steps = Math.clamp((int) (way.length() * 1.4), 6, 40);
        for (int lane = 0; lane < 2; lane++) {
            Vec3 before = null;
            for (int i = 0; i <= steps; i++) {
                double k = i / (double) steps, turn = k * way.length() * 1.1 - age * 1.1 + lane * Math.PI;
                Vec3 p = a.add(way.scale(k)).add(u.scale(Math.cos(turn) * half * 1.7)).add(v.scale(Math.sin(turn) * half * 1.7));
                if (before != null) { ink.cross(before, p, .07, lane == 0 ? STAR : c.main(), .9F * power); }
                before = p;
            }
        }
        for (int i = 0; i < steps / 2; i++) { star(a.add(way.scale(noise((int) age * 31 + i))).add(signed(i * 3 + (int) age) * half * 2, signed(i * 5 + (int) age) * half * 2, signed(i * 7 + (int) age) * half * 2), .34, i + age, i % 2 == 0 ? STAR : WHITE, power); }
    }

    // ---------- Stellar Void ----------

    /** Her beam between two doors. */
    static void beam(Mark mark, double since) {
        Vec3 a = mark.lay(mark.cue.at(), 1), b = mark.lay(mark.cue.end(), 1);
        double run = Math.min(1, (since + .6) / 2.2);
        lance(a, a.lerp(b, run), mark.cue.radius() * .62 * (1 - .55 * since / 11), since, mark.ink, (float) (1 - smooth((since - 5) / 6)));
        if (since < 9) {
            float fade = (float) (1 - since / 9);
            star(a, 1.5 * fade + .3, since * 2, STAR, fade);
            if (run >= 1) { star(b, 1.9 * fade + .3, -since * 2, WHITE, fade); light.glowDisc(b, view(b), UP, 2.2, VOID, .7F * fade); }
        }
    }

    /** A rock that a star drags down. */
    static void fallen(Mark mark, double left) {
        if (left > 16) { return; }
        Vec3 head = mark.cue.at().add(left * .5, left * 1.5 + .8, left * .3), back = new Vec3(.31, .93, .19);
        for (int i = 0; i < 4; i++) { Vec3 off = new Vec3(signed(mark.seed + i), signed(mark.seed + i + 7), signed(mark.seed + i + 15)).scale(.55); streak(head.add(off), head.add(off).add(back.scale(4 + 3 * noise(mark.seed + i))), .5, STAR, mark.ink.main(), .9F); }
        boulder(head, 1, mark.seed, left * .12);
        light.glowDisc(head, view(head), UP, 3, mark.ink.main(), .7F);
        star(head, 1.6, left, STAR, .9F);
    }

    private static void boulder(Vec3 at, double size, int seed, double turn) {
        for (int i = 0; i < 6; i++) {
            Vec3 off = new Vec3(signed(seed + i * 3) * .62, signed(seed + i * 5) * .8, signed(seed + i * 7) * .62).scale(size);
            rock(at.add(off), size * (.58 + .3 * noise(seed + i * 11)), turn + i * 1.3, 0x3A3350, i % 2 == 0 ? VOID : 0x2A2440);
        }
    }

    /** The rocks, their shadows, and the star over her that is about to burst. */
    static void nova(Mark mark, double age, double since, double full) {
        DuelCue cue = mark.cue;
        Vec3 at = cue.at(), high = at.add(0, 6.2, 0);
        double first = cue.end().x, away = cue.end().y, reach = cue.radius(), half = cue.inner();
        int count = (int) Math.round(cue.end().z);
        float open = (float) Math.min(1, age / 5), urge = (float) smooth((full - .7) / .3), pulse = (float) (.5 + .5 * Math.sin(age * (.35 + full))), gone = (float) (1 - smooth((since - 8) / 16));
        if (since < 0) {
            floor(mark, 0, reach, mark.ink.main(), .34F * open, .20F * open);
            double front = reach * full;
            floor(mark, Math.max(0, front - 3), front, mark.ink.light(), 0, .34F * open);
            rim(mark, reach, .25, blend(mark.ink.main(), STAR, urge * pulse), open);
            rim(mark, front, .12, STAR, .9F * open);
            for (int i = 0; i < 24; i++) {                       // The light reaches for everything except the shadows.
                double angle = TURN * i / 24 + age * .01, from = (age * .22 + 7 * noise(mark.seed + i)) % (reach - 3) + 1;
                Vec3 a = ArcaneMesh.radial(at, EAST, SOUTH, from, angle);
                if (from < 12 && !sheltered(mark, a)) { ink.line(mark.polar(from, angle, LIFT + .02), mark.polar(from + 1.6, angle, LIFT + .02), UP, .09, STAR, .6F * open); }
            }
        } else {
            scar(mark, 0, reach, since, Math.clamp(since / 26, 0, 1));
            double front = Math.min(reach, since * 3.4 + 2);
            float fade = (float) (1 - smooth((since - 1) / 9));
            for (int i = 0; i < 72 && fade > .02F; i++) {        // A wall of light that the rocks open.
                double a = TURN * i / 72, b = TURN * (i + 1) / 72;
                if (front > away && sheltered(mark, ArcaneMesh.radial(at, EAST, SOUTH, front, (a + b) / 2))) { continue; }
                Vec3 p = mark.polar(front, a, .03), q = mark.polar(front, b, .03), r = mark.polar(Math.max(0, front - 3.5), b, .03), s = mark.polar(Math.max(0, front - 3.5), a, .03);
                double tall = 3.2 + 1.4 * noise(mark.seed + i);
                ink.shaded(p, STAR, .9F * fade, q, STAR, .9F * fade, q.add(0, tall, 0), mark.ink.main(), 0, p.add(0, tall, 0), mark.ink.main(), 0);
                ink.shaded(p, mark.ink.main(), .8F * fade, q, mark.ink.main(), .8F * fade, r.add(0, tall * .4, 0), mark.ink.dark(), 0, s.add(0, tall * .4, 0), mark.ink.dark(), 0);
            }
            for (int i = 0; i < 46; i++) {
                double turn = noise(mark.seed + i) * TURN, rise = signed(mark.seed + i * 3) * .5, pace = .5 + .8 * noise(mark.seed + i * 7);
                Vec3 way = new Vec3(Math.cos(turn), rise, Math.sin(turn)).normalize(), spark = high.add(way.scale(pace * since * 1.4));
                streak(spark, spark.subtract(way.scale(2.4)), .22, i % 3 == 0 ? WHITE : STAR, mark.ink.main(), fade);
            }
        }
        for (int i = 0; i < count; i++) {
            double angle = first + TURN * i / count;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), side = new Vec3(-out.z, 0, out.x), foot = DuelMagic.shelter(at, first, away, count, i);
            // Its shadow is the only dark thing left.
            float deep = (since < 0 ? open : gone);
            for (double r = away; r < reach - .5; r += 1.5) {
                double next = Math.min(reach - .4, r + 1.5);
                Vec3 a = mark.lay(at.add(out.scale(r)).add(side.scale(-half)), LIFT + .006), b = mark.lay(at.add(out.scale(r)).add(side.scale(half)), LIFT + .006), c = mark.lay(at.add(out.scale(next)).add(side.scale(half)), LIFT + .006), d = mark.lay(at.add(out.scale(next)).add(side.scale(-half)), LIFT + .006);
                float fall = (float) (1 - .6 * (r - away) / (reach - away));
                ink.quad(a, b, c, d, 0x060312, .86F * deep * fall);
                ink.line(a.add(0, .01, 0), d.add(0, .01, 0), UP, .13, HAZE, deep * fall * (.7F + .3F * pulse));
                ink.line(b.add(0, .01, 0), c.add(0, .01, 0), UP, .13, HAZE, deep * fall * (.7F + .3F * pulse));
                if (since < 0 && r < 15) {
                    Vec3 tip = at.add(out.scale(r + 1.1 - (age * .05) % 1));
                    for (int s = -1; s <= 1; s += 2) { ink.line(mark.lay(tip, LIFT + .02), mark.lay(tip.add(out.scale(.45)).add(side.scale(s * .5)), LIFT + .02), UP, .09, HAZE, .7F * deep * fall); }
                }
            }
            double sink = since < 12 ? 0 : (since - 12) * .22;
            for (int k = 0; k < 7; k++) {
                int seed = mark.seed + i * 91 + k * 13;
                double tall = k < 3 ? .45 : k < 5 ? 1.35 : 2.15, wide = k < 3 ? .85 : k < 5 ? .6 : .3;
                Vec3 p = foot.add(signed(seed) * wide, tall - sink, signed(seed + 1) * wide);
                if (p.y > foot.y - .8) { rock(p, .62 + .3 * noise(seed + 2), seed, since > 0 && since < 10 ? blend(0x3A3350, STAR, .5 * (1 - since / 10)) : 0x3A3350, k % 2 == 0 ? VOID : 0x2A2440); }
            }
            if (since < 0) { Vec3 top = foot.add(0, 2.6, 0); streak(top, high, .16 + .2 * urge, mark.ink.light(), mark.ink.main(), .6F * open); }
        }
        // The star eats the light around it, and then gives it all back.
        double size = since < 0 ? .25 + 1.15 * full * full + .12 * urge * pulse : Math.max(0, 1.5 - since * .35);
        if (size < .05) { return; }
        float glow = since < 0 ? open : (float) Math.max(0, 1 - since / 5);
        Vec3 look = eye.subtract(high).normalize(), u = perpendicular(look), v = look.cross(u);
        light.glowDisc(high, u, v, size * 4.2, mark.ink.main(), .75F * glow);
        light.glowDisc(high, u, v, size * 2.2, STAR, .6F * glow);
        for (int i = 0; i < 18; i++) {
            double turn = TURN * i / 18 + age * (i % 2 == 0 ? .05 : -.04), far = size * (1.9 + 1.2 * noise(mark.seed + i + (int) (age / 3)));
            streak(ArcaneMesh.radial(high, u, v, size * .6, turn), ArcaneMesh.radial(high, u, v, far, turn + .1), .3 * size, STAR, mark.ink.main(), glow);
        }
        for (int i = 0; i < 20 && since < 0; i++) {
            double cycle = (age * .035 + noise(mark.seed + i * 3)) % 1, turn = noise(mark.seed + i * 5) * TURN, far = (1 - cycle) * (3 + 6 * full) + size;
            Vec3 p = ArcaneMesh.radial(high, u, v, far, turn + cycle * 2);
            streak(p, ArcaneMesh.radial(high, u, v, far + .9, turn + cycle * 2 - .12), .13, WHITE, mark.ink.main(), (float) Math.sin(Math.PI * cycle));
        }
        for (int i = 0; i < 20; i++) { ink.quad(high, ArcaneMesh.radial(high, u, v, size, TURN * i / 20), ArcaneMesh.radial(high, u, v, size, TURN * (i + .5) / 20), ArcaneMesh.radial(high, u, v, size, TURN * (i + 1) / 20), i % 2 == 0 ? STAR : WHITE, glow); }
        ink.ring(high, u, new Vec3(v.x * .3, v.y * .3, v.z * .3), size * 2.1, age * .1, 30, .14, mark.ink.main(), glow);
        ink.ring(high, u.add(v).normalize(), v.subtract(u).scale(.25), size * 2.5, -age * .08, 30, .09, STAR, .8F * glow);
    }

    private static boolean sheltered(Mark mark, Vec3 at) {
        Vec3 how = mark.cue.end();
        return DuelMagic.sheltered(mark.cue.at(), how.x, how.y, (int) Math.round(how.z), mark.cue.inner(), at);
    }

    // ---------- Eternal Clock ----------

    private static double angle(Vec3 way) { return Math.atan2(way.z, way.x); }

    static void warnWedge(Mark mark, double full, double age) {
        double middle = angle(mark.cue.end()), half = mark.cue.inner(), reach = mark.cue.radius();
        float open = (float) Math.min(1, age / 3), urge = (float) smooth((full - .7) / .3), pulse = (float) (.5 + .5 * Math.sin(age * (.5 + full)));
        slice(mark, middle - half, middle + half, 0, reach, mark.ink.main(), .16F * open, .24F * open);
        slice(mark, middle - half, middle + half, 0, reach * full, mark.ink.main(), .14F * open, (.30F + .34F * urge) * open);
        for (int side = -1; side <= 1; side += 2) {
            spoke(mark, middle + side * half, .5, reach, .16, mark.ink.dark(), .6F * open);
            spoke(mark, middle + side * half, .5, reach, .07, mark.ink.light(), .9F * open);
        }
        arc(mark, middle - half, middle + half, reach * full, .1, mark.ink.light(), .9F * open);
        if (urge > 0) { arc(mark, middle - half, middle + half, reach, .2, blend(mark.ink.main(), WHITE, pulse), urge); }
        double left = mark.cue.delay() - age;
        if (left < 7) {                                          // The hand comes down.
            double high = smooth(left / 7) * 1.35;
            Vec3 out = new Vec3(Math.cos(middle) * Math.cos(high), Math.sin(high), Math.sin(middle) * Math.cos(high)), up = new Vec3(-Math.cos(middle) * Math.sin(high), Math.cos(high), -Math.sin(middle) * Math.sin(high));
            hand(mark.cue.at().add(0, .25, 0), out, up, reach, .42, GOLD, CREAM, (float) (1 - left / 7));
        }
    }

    static void wedge(Mark mark, double since) {
        double middle = angle(mark.cue.end()), half = mark.cue.inner(), reach = mark.cue.radius();
        float fade = (float) (1 - smooth(since / mark.brief())), flash = (float) Math.max(0, 1 - since / 4), after = (float) (1 - smooth(since / mark.cue.life()));
        slice(mark, middle - half, middle + half, 0, reach, NIGHT, .5F * after, .25F * after);
        slice(mark, middle - half, middle + half, 0, reach, mark.ink.light(), .75F * flash, .6F * flash);
        for (int k = 0; k < 3; k++) {                           // Cracks that leave the middle.
            double turn = middle + (k - 1) * half * .6;
            Vec3 before = mark.polar(.4, turn, LIFT + .014);
            for (int i = 1; i <= 8; i++) {
                turn += signed(mark.seed + k * 31 + i) * .28 / i;
                Vec3 next = mark.polar(.4 + (reach - .6) * i / 8, Math.clamp(turn, middle - half, middle + half), LIFT + .014);
                ink.line(before, next, UP, .2, NIGHT, .7F * after);
                ink.line(before, next, UP, .08, GOLD, after);
                before = next;
            }
        }
        if (fade < .02F) { return; }
        Vec3 out = new Vec3(Math.cos(middle), 0, Math.sin(middle));
        if (since < 8) { hand(mark.cue.at().add(0, .25, 0), out, UP, reach, .42, GOLD, CREAM, (float) (1 - smooth((since - 3) / 5))); }
        double front = reach * Math.min(1, .3 + since * .2);
        for (int i = 0; i < 10; i++) {
            double a = middle - half + 2 * half * i / 10, b = middle - half + 2 * half * (i + 1) / 10, tall = (1.4 + .8 * noise(mark.seed + i)) * fade;
            Vec3 p = mark.polar(front, a, .03), q = mark.polar(front, b, .03);
            ink.shaded(p, CREAM, .9F * fade, q, CREAM, .9F * fade, q.add(0, tall, 0), GOLD, 0, p.add(0, tall, 0), GOLD, 0);
        }
        for (int i = 0; i < 9; i++) {
            double turn = middle + signed(mark.seed + i * 3) * half * .85, far = 1.5 + (reach - 2) * noise(mark.seed + i * 5);
            Vec3 at = fall(mark.polar(far, turn, .3), new Vec3(Math.cos(turn) * .05, .2 + .16 * noise(mark.seed + i), Math.sin(turn) * .05), since, .022);
            Vec3 u = new Vec3(Math.cos(i + since * .2), 0, Math.sin(i + since * .2));
            gear(at, u, UP, .22 + .3 * noise(mark.seed + i * 7), since * .3 * (i % 2 == 0 ? 1 : -1), mark.ink, fade);
        }
    }

    /** The face of the clock, and the hand that says where the next blow will be. */
    static void dial(Mark mark, double age) {
        DuelCue cue = mark.cue;
        boolean back = cue.end().z > 0;
        double reach = cue.radius(), lead = cue.inner(), part = Math.clamp((age - lead) / cue.delay(), 0, 1), last = lead + cue.delay();
        float open = (float) (Math.min(1, age / 5) * (1 - smooth((age - last - 4) / 8)));
        if (open < .02F) { return; }
        int main = back ? BACK : GOLD, lit = back ? 0xE4F6FF : CREAM;
        double twist = (1 - ease(Math.min(1, age / 9))) * (back ? 3 : -3);
        rim(mark, reach + .18, .5, NIGHT, .7F * open);
        rim(mark, reach + .3, .12, main, open);
        rim(mark, reach + .06, .07, lit, open);
        rim(mark, reach * .55, .05, main, .6F * open);
        for (int i = 0; i < 60; i++) { double a = TURN * i / 60 + cue.end().x + twist; spoke(mark, a, reach - (i % 5 == 0 ? .5 : .22), reach, i % 5 == 0 ? .13 : .06, lit, .8F * open); }
        for (int i = 0; i < 12; i++) { numeral(mark, i, cue.end().x + twist + TURN * i / 12, reach - 1.1, .85, lit, .9F * open); }
        Ink own = back ? new Ink(0x16324E, BACK, 0xE4F6FF) : mark.ink;
        hub(cue.at(), 1.15, (back ? -1 : 1) * age * .12, own, open);
        double angle = Mth.lerp(part, cue.end().x, cue.end().y) + (age < lead ? .04 * Math.sin(age * 1.6) : 0), sign = Math.signum(cue.end().y - cue.end().x);
        Vec3 hub = cue.at().add(0, .55, 0);
        for (int i = back ? 4 : 2; i > 0; i--) {                 // Where it has just been.
            double was = angle - sign * i * .13 * (part > 0 && part < 1 ? 1 : 0);
            hand(hub, new Vec3(Math.cos(was), 0, Math.sin(was)), UP, reach * .92, .26, main, lit, .16F * open * (5 - i) / 3);
        }
        hand(hub, new Vec3(Math.cos(angle), 0, Math.sin(angle)), UP, reach * .92, .3, main, lit, open);
        slice(mark, Math.min(angle, angle - sign * .5), Math.max(angle, angle - sign * .5), .5, reach, main, .22F * open, .22F * open);
    }

    /** A step that was written down: a small clock that runs backwards until it is that moment again. */
    static void watch(Mark mark, double full, double age) {
        double reach = mark.cue.radius();
        float open = (float) Math.min(1, age / 3), urge = (float) smooth((full - .75) / .25);
        int lit = blend(CREAM, 0xE4F6FF, .6);
        for (int i = 0; i < 12; i++) { spoke(mark, TURN * i / 12, reach - (i % 3 == 0 ? .5 : .28), reach - .1, i % 3 == 0 ? .12 : .07, lit, .9F * open); }
        rim(mark, reach * .3, .06, GOLD, .8F * open);
        double turn = -Math.PI / 2 - full * full * TURN * 3, slow = -Math.PI / 2 - full * TURN;
        slice(mark, slow, -Math.PI / 2, .1, reach - .55, BACK, .34F * open, .34F * open);
        spoke(mark, turn, 0, reach - .35, .13, lit, open);
        spoke(mark, slow, 0, reach * .55, .17, GOLD, open);
        // The shape of whoever stood there.
        Vec3 foot = mark.lay(mark.cue.at(), 0);
        float ghost = open * (.20F + .5F * urge);
        for (int i = 0; i < 3; i++) { streak(foot.add(signed(mark.seed + i) * .2, 1.7, signed(mark.seed + i + 5) * .2), foot.add(0, .05, 0), .5, 0xE4F6FF, BACK, ghost * .6F); }
        if (urge > 0) { ink.ring(foot.add(0, .05 + 1.9 * (1 - urge), 0), EAST, SOUTH, reach * .6, -age * .3, 24, .1, lit, urge); }
    }

    static void chime(Mark mark, double since) {
        Vec3 at = mark.cue.at();
        double reach = mark.cue.radius();
        float fade = (float) (1 - smooth(since / mark.brief()));
        if (fade < .02F) { return; }
        for (int i = 0; i < 12; i++) {                          // A column of hours that goes up.
            double a = TURN * i / 12 + since * .12, b = a + TURN / 12;
            Vec3 p = at.add(Math.cos(a) * reach * .8, .03, Math.sin(a) * reach * .8), q = at.add(Math.cos(b) * reach * .8, .03, Math.sin(b) * reach * .8);
            double tall = 3.4 * ease(Math.min(1, since / 4));
            ink.shaded(p, CREAM, .75F * fade, q, CREAM, .75F * fade, q.add(0, tall, 0), i % 2 == 0 ? GOLD : BACK, 0, p.add(0, tall, 0), i % 2 == 0 ? GOLD : BACK, 0);
        }
        for (int i = 0; i < 3; i++) { gear(at.add(0, .3 + (i + 1) * .16 * since, 0), EAST, SOUTH, reach * (.62 - i * .14), since * .25 * (i % 2 == 0 ? 1 : -1), mark.ink, fade); }
        star(at.add(0, 1.2, 0), reach * 1.1 * fade, since * 2, CREAM, fade);
    }

    // ---------- Sovereign Gravity ----------

    /** Moons that go round, with the way that they still have to go. */
    static void orbit(Mark mark, double since, double full) {
        DuelCue cue = mark.cue;
        double life = cue.life(), first = cue.end().x, turn = cue.end().y, go = Math.max(0, since);
        int count = (int) Math.round(cue.end().z);
        float open = (float) (Math.min(1, full * 1.6) * Math.min(1, (life - go) / 7));
        double away = DuelMagic.orbit(cue.inner(), cue.radius(), go / life);
        rim(mark, away, .06, mark.ink.main(), .55F * open);
        for (int moon = 0; moon < count; moon++) {
            double angle = first + turn * go + TURN * moon / count;
            for (int i = 0; i < 9; i++) {
                double a = go + i * 2, b = go + (i + 1) * 2;
                if (b > life) { break; }
                double near = DuelMagic.orbit(cue.inner(), cue.radius(), a / life), far = DuelMagic.orbit(cue.inner(), cue.radius(), b / life), u = first + turn * a + TURN * moon / count, v = first + turn * b + TURN * moon / count;
                float alpha = .42F * open * (1 - i / 9F);
                double wide = DuelMagic.MOON;
                ink.quad(mark.polar(Math.max(0, near - wide), u, LIFT + .004), mark.polar(near + wide, u, LIFT + .004), mark.polar(far + wide, v, LIFT + .004), mark.polar(Math.max(0, far - wide), v, LIFT + .004), mark.ink.main(), alpha);
                if (i % 2 == 0) { ink.line(mark.polar(near, u, LIFT + .016), mark.polar(far, v, LIFT + .016), UP, .12, mark.ink.light(), alpha * 2); }
            }
            Vec3 foot = mark.polar(away, angle, 0), at = foot.add(0, Mth.lerp(ease(full), -1, 1.12) + .08 * Math.sin(go * .3 + moon), 0);
            ink.glowDisc(foot.add(0, LIFT + .02, 0), EAST, SOUTH, 1.5, 0x08040E, .8F * open);
            double size = .92 * (since < 0 ? ease(full) : Math.min(1, (life - go) / 6));
            light.glowDisc(at, view(at), UP, size * 2.1, mark.ink.main(), .55F * open);
            ball(at, size, go * turn * 3 + moon, mark.seed + moon * 17, STONE, PALE, CORE, .2, 7);
            Vec3 tilt = new Vec3(Math.sin(moon) * .3, .28, .9).normalize();
            ink.ring(at, EAST, tilt, size * 1.5, go * .2, 22, .1, mark.ink.light(), .85F * open);
            Vec3 before = null;
            for (int i = 0; i < 10 && since > 0; i++) {          // Dust that it leaves behind.
                double was = go - i * 1.1;
                if (was < 0) { break; }
                Vec3 p = mark.polar(DuelMagic.orbit(cue.inner(), cue.radius(), was / life), first + turn * was + TURN * moon / count, 1.1);
                if (before != null) { ink.cross(before, p, .5 * (1 - i / 10.0), i % 2 == 0 ? mark.ink.main() : 0x3A2450, .5F * open * (1 - i / 10F)); }
                before = p;
            }
            for (int i = 0; i < 3; i++) { double a = go * .22 + i * TURN / 3 + moon; rock(at.add(Math.cos(a) * size * 1.55, signed(moon + i) * .4, Math.sin(a) * size * 1.55), .12 * size, a, PALE, CORE); }
        }
    }

    private static final double PLANET = 3.5;

    /** A planet that grows over their heads until there is no sky. */
    /** A circle of gravity wider than this is the black hole that falls, not a planet. */
    static final double WHOLE = 6;

    static void planet(Mark mark, double left) {
        double late = Math.max(0, left), born = ease(Math.clamp((mark.cue.delay() - left) / 14, 0, 1)), high = 2.2 + .9 * late + .016 * late * late;
        Vec3 at = mark.cue.at().add(0, high, 0);
        double size = PLANET * born, heat = Math.clamp(1 - late / 20, 0, 1);
        light.glowDisc(at, view(at), UP, size * 1.9, heat > .5 ? 0xFF8A4A : mark.ink.main(), .5F);
        ball(at, size, late * .03, mark.seed, STONE, 0x9A8088, heat > .3 ? 0xFF8A3A : CORE, heat, 13);
        Vec3 tilt = new Vec3(.1, .34, .93).normalize();
        for (int i = 0; i < 3; i++) { ink.ring(at, new Vec3(.96, .24, 0), tilt, size * (1.38 + i * .17), late * .05, 44, .26, i == 1 ? mark.ink.light() : mark.ink.main(), .75F); }
        for (int i = 0; i < 16; i++) { double a = TURN * i / 16 + late * .04; rock(at.add(new Vec3(.96, .24, 0).scale(Math.cos(a) * size * 1.6)).add(tilt.scale(Math.sin(a) * size * 1.6)), .12 + .2 * noise(mark.seed + i), a, PALE, CORE); }
        for (int i = 0; i < 14 && heat > 0; i++) {
            double a = TURN * i / 14;
            tongue(at.add(Math.cos(a) * size * .86, -size * .35, Math.sin(a) * size * .86), UP.add(Math.cos(a) * .25, 0, Math.sin(a) * .25), 4.5 * heat, 1.7, mark.seed + i, -late * 1.4, 0x3A0D20, 0xFF6A3A, 0xFFE0A0, (float) heat * .8F);
        }
        for (int i = 0; i < 22; i++) {                          // The floor goes up to meet it.
            double cycle = (-late * .04 + 50 + noise(mark.seed + i * 3)) % 1, a = noise(mark.seed + i * 7) * TURN, r = mark.cue.radius() * (.3 + .8 * noise(mark.seed + i * 11));
            rock(mark.polar(r * (1 - cycle * .4), a, cycle * 4.5), .1 + .16 * noise(mark.seed + i), cycle * 5 + i, 0x6E5548, CORE);
            if (i % 2 == 0) { Vec3 p = mark.polar(r, a, .1); streak(p.add(0, 2.4 * (1 - cycle), 0), p.add(0, 2.4 * (1 - cycle) + 1.8, 0), .1, mark.ink.light(), mark.ink.main(), .6F * (float) Math.sin(Math.PI * cycle)); }
        }
    }

    static void impact(Mark mark, double since) {
        Vec3 at = mark.cue.at();
        double reach = mark.cue.radius();
        float fade = (float) (1 - smooth(since / mark.brief()));
        boolean planet = reach > 4;
        if (since < 6 && planet && reach < WHOLE) { ball(at.add(0, 2.2 - since * .5, 0), PLANET * (1 - since * .05), 0, mark.seed, STONE, 0x9A8088, 0xFF8A3A, 1, 13); }
        if (fade < .02F) { return; }
        int count = planet ? 46 : 16;
        for (int i = 0; i < count; i++) {
            int seed = mark.seed + i * 17;
            double a = noise(seed) * TURN, pace = (planet ? .12 : .05) + (planet ? .34 : .10) * noise(seed + 1), size = (planet ? .22 + .55 * noise(seed + 2) : .12 + .14 * noise(seed + 2)) * fade;
            Vec3 p = fall(at.add(Math.cos(a) * reach * .3, planet ? 1 : .2, Math.sin(a) * reach * .3), new Vec3(Math.cos(a) * pace, .28 + (planet ? .5 : .15) * noise(seed + 3), Math.sin(a) * pace), since, .042);
            if (p.y < at.y + size * .7) { p = new Vec3(p.x, at.y + size * .7, p.z); }
            // Whoever was under it has to see where the wave comes from.
            if (p.distanceToSqr(eye) < 4) { continue; }
            rock(p, size, since * .25 + i, i % 3 == 0 ? PALE : STONE, i % 4 == 0 ? 0xFF8A3A : CORE);
        }
        for (int i = 0; i < 20; i++) {                          // All that weight, straight down.
            double a = TURN * i / 20 + mark.seed, r = reach * Math.sqrt((i + .5) / 20);
            Vec3 p = mark.polar(r, a * 7, .05);
            streak(p, p.add(0, (planet ? 9 : 4.5) * fade, 0), .26, mark.ink.light(), mark.ink.main(), .8F * fade);
        }
        for (int k = 0; k < 2; k++) { rim(mark, reach * (.4 + .3 * k) * (1 + since * .06), .22 * fade, mark.ink.light(), fade); }
    }

    // ---------- midnight ----------

    private static final Map<Integer, Mark> DIALS = new HashMap<>();

    static void forget() { DIALS.clear(); }

    private static Ink inkOf(int hour) {
        var guardian = Guardian.of(Grimoires.get(ScribeTrial.TWELVE.get(hour)));
        return INKS[guardian == null ? DuelCue.STEEL : guardian.ordinal()];
    }

    /** The dial around her: an hour for each grimoire that there is, and the hand that chooses one. */
    static void midnight(ScribeEntity scribe, Vec3 feet, float partial) {
        Mark floor = DIALS.get(scribe.getId());
        if (floor == null || floor.cue.at().distanceToSqr(feet) > .04) {
            floor = new Mark(new DuelCue(Shape.DIAL, scribe.getId(), Guardian.EON.ordinal(), feet, feet, 9, 0, 1, 1), tick, 5);
            DIALS.put(scribe.getId(), floor);
        }
        double age = scribe.tickCount + partial, sign = scribe.signAge(partial), born = scribe.struck() > 0 || scribe.pointed() >= 0 ? 1 : ease(Math.min(1, scribe.actAge(partial) / 26));
        float open = (float) born;
        int pointed = scribe.pointed(), struck = scribe.struck();
        double wide = ScribeTrial.HOUR_WIDE, away = ScribeTrial.HOUR_AWAY, edge = (away + wide + .5) * born, part = pointed < 0 ? 0 : Math.clamp(sign / ScribeTrial.interval(struck), 0, 1);
        floor(floor, 0, edge, NIGHT, .55F * open, .75F * open);
        rim(floor, edge, .26, GOLD, open);
        rim(floor, edge - .28, .08, CREAM, .9F * open);
        rim(floor, 3.95 * born, .07, GOLD, .8F * open);
        rim(floor, 2.2 * born, .12, GOLD, open);
        for (int i = 0; i < 60; i++) { spoke(floor, TURN * i / 60, edge - (i % 5 == 0 ? .75 : .5), edge - .3, i % 5 == 0 ? .12 : .05, CREAM, .8F * open); }
        hub(feet, 1.6 * born, age * .02, INKS[Guardian.EON.ordinal()], open);
        for (int hour = 0; hour < 12; hour++) {
            double angle = ScribeTrial.hourAngle(hour);
            Ink c = inkOf(hour);
            boolean closed = scribe.closed(hour), missed = scribe.missed(hour), now = hour == pointed;
            Vec3 place = ArcaneMesh.radial(feet, EAST, SOUTH, away * born, angle);
            numeral(floor, hour, angle, 3.1 * born, .95, now ? WHITE : closed ? 0x6A6078 : missed ? 0xC070FF : CREAM, (now ? 1 : .75F) * open);
            around(floor, place, wide, .1, closed ? 0x5A5470 : now ? CREAM : c.main(), (now ? 1 : closed ? .5F : .7F) * open, 1);
            if (closed) {                                       // Crossed out.
                for (int s = -1; s <= 1; s += 2) { ink.line(floor.lay(place.add(-.8, 0, -.8 * s), LIFT + .02), floor.lay(place.add(.8, 0, .8 * s), LIFT + .02), UP, .12, 0x8A82A0, .6F * open); }
            } else if (missed) {
                disc(floor, place, wide, c.main(), .26F + .1F * (float) Math.sin(age * .2 + hour));
                for (int i = 0; i < 5; i++) { double a = i * GOLDEN + hour; tongue(floor.lay(place.add(Math.cos(a) * 1.1, 0, Math.sin(a) * 1.1), 0), UP, 1.1 + .7 * noise(hour * 7 + i), .7, hour + i, age, c.dark(), c.main(), c.light(), .75F); }
            } else if (now) {
                float urge = (float) smooth((part - .6) / .4), beat = (float) (.5 + .5 * Math.sin(age * (.3 + part)));
                disc(floor, place, wide, c.main(), .45F);
                disc(floor, place, wide * part, c.light(), .25F + .35F * urge);
                around(floor, place, wide + .22, .2, blend(c.main(), WHITE, urge * beat), 1, 1 - part);
                Vec3 foot = floor.lay(place, 0);
                float veil = eye.subtract(foot).horizontalDistance() < wide ? .18F : .55F;
                for (int i = 0; i < 14; i++) {                   // It can be seen from behind her too.
                    double a = TURN * i / 14, b = TURN * (i + 1) / 14;
                    Vec3 p = foot.add(Math.cos(a) * wide, 0, Math.sin(a) * wide), q = foot.add(Math.cos(b) * wide, 0, Math.sin(b) * wide);
                    ink.shaded(p, c.light(), veil, q, c.light(), veil, q.add(0, 2.6, 0), c.main(), 0, p.add(0, 2.6, 0), c.main(), 0);
                }
                Vec3 sky = foot.add(0, 9, 0);
                streak(foot.add(0, 3, 0), sky, .8, c.light(), c.main(), .7F);
                for (int i = 0; i < 3; i++) { double y = 3.3 + .35 * i + .18 * Math.sin(age * .25); chevron(foot.add(0, y, 0), .42 - .06 * i, c.light()); }
            }
        }
        if (pointed < 0 && struck == 0) { clockHands(feet, -Math.PI / 2, age * .15, open); return; }
        if (pointed < 0) { return; }
        double to = ScribeTrial.hourAngle(pointed), from = scribe.pointedBefore() < 0 ? -Math.PI / 2 : ScribeTrial.hourAngle(scribe.pointedBefore()), k = Math.min(1, sign / 7), swing = 1 + Math.exp(-5 * k) * Math.cos(k * 9) * -1;
        double turn = Mth.positiveModulo(to - from + Math.PI, TURN) - Math.PI;
        clockHands(feet, from + turn * (k >= 1 ? 1 : swing), -Math.PI / 2 + TURN * part, open);
    }

    private static void clockHands(Vec3 feet, double hour, double minute, float open) {
        hand(feet.add(0, .62, 0), new Vec3(Math.cos(hour), 0, Math.sin(hour)), UP, 4.7, .42, GOLD, CREAM, open);
        hand(feet.add(0, .42, 0), new Vec3(Math.cos(minute), 0, Math.sin(minute)), UP, 7.6, .16, 0xB9C4E8, WHITE, .8F * open);
    }

    /** The wheels in the middle of a dial: a dark one below and a bright one that turns against it. */
    private static void hub(Vec3 at, double radius, double turn, Ink c, float alpha) {
        ink.glowDisc(at.add(0, .05, 0), EAST, SOUTH, radius * 1.5, NIGHT, alpha);
        gear(at.add(0, .08, 0), EAST, SOUTH, radius, turn, new Ink(NIGHT, blend(c.dark(), c.main(), .35), c.main()), alpha);
        gear(at.add(0, .2, 0), EAST, SOUTH, radius * .5, -turn * 2, c, alpha);
    }

    private static void chevron(Vec3 at, double size, int color) {
        Vec3 side = view(at).scale(size);
        for (int s = -1; s <= 1; s += 2) { ink.line(at, at.add(side.scale(s)).add(0, size * .8, 0), eye.subtract(at).normalize(), .13, color, 1); }
    }

    private static void disc(Mark floor, Vec3 at, double radius, int color, float alpha) {
        if (radius < .05) { return; }
        Vec3 middle = floor.lay(at, LIFT + .004);
        for (int i = 0; i < 12; i++) {
            double a = TURN * i / 12;
            ink.quad(middle, floor.lay(at.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), LIFT + .004), floor.lay(at.add(Math.cos(a + TURN / 24) * radius, 0, Math.sin(a + TURN / 24) * radius), LIFT + .004), floor.lay(at.add(Math.cos(a + TURN / 12) * radius, 0, Math.sin(a + TURN / 12) * radius), LIFT + .004), color, alpha);
        }
    }

    private static void around(Mark floor, Vec3 at, double radius, double thick, int color, float alpha, double part) {
        for (int i = 0; i < 28 * part; i++) {
            double a = -Math.PI / 2 + TURN * i / 28, b = -Math.PI / 2 + TURN * Math.min(part, (i + 1) / 28.0);
            ink.line(floor.lay(at.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), LIFT + .016), floor.lay(at.add(Math.cos(b) * radius, 0, Math.sin(b) * radius), LIFT + .016), UP, thick, color, alpha);
        }
    }

    /** The night of the clock: no black sun, but stars that turn, and the dial seen from inside. */
    static void night(Mark mark, double age) {
        DuelCue cue = mark.cue;
        float open = cue.inner() > 0 ? (float) (1 - smooth(age / cue.life())) : (float) ease(Math.min(1, age / cue.delay()));
        if (open < .02F) { return; }
        Vec3 middle = cue.at();
        double radius = cue.radius();
        int rows = 9, sides = 32;
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < sides; k++) {
                Vec3[] p = new Vec3[4];
                int[] tone = new int[4];
                for (int i = 0; i < 4; i++) {
                    double high = Math.PI / 2 * (row + (i > 1 ? 1 : 0)) / rows, turn = TURN * (k + (i == 1 || i == 2 ? 1 : 0)) / sides;
                    p[i] = middle.add(Math.cos(high) * Math.cos(turn) * radius, Math.sin(high) * radius * .8, Math.cos(high) * Math.sin(turn) * radius);
                    tone[i] = blend(0x0B0A2A, 0x1B2458, .5 + .5 * Math.sin(turn * 2 + high * 5 + age * .03));
                }
                // From outside one looks through the near side.
                if (p[0].subtract(middle).dot(eye.subtract(p[0])) > 0) { continue; }
                float alpha = (row == 0 ? .78F : .9F) * open;
                ink.shaded(p[0], tone[0], alpha, p[1], tone[1], alpha, p[2], tone[2], alpha, p[3], tone[3], alpha);
            }
        }
        for (int i = 0; i < 90; i++) {
            double high = Math.PI / 2 * (.08 + .88 * noise(i * 3)), turn = noise(i * 7) * TURN + age * .004, in = radius * .97;
            Vec3 at = middle.add(Math.cos(high) * Math.cos(turn) * in, Math.sin(high) * in * .8, Math.cos(high) * Math.sin(turn) * in);
            float blink = (float) (.55 + .45 * Math.sin(age * .15 + i * 2.3));
            if (i % 6 == 0) { star(at, .5 + .3 * noise(i), i, i % 12 == 0 ? CREAM : 0xCFE2FF, open * blink); } else { dot(at, .05 + .05 * noise(i), i % 3 == 0 ? CREAM : 0xCFE2FF, open * blink); }
        }
        Vec3 top = middle.add(0, 9.4, 0);
        for (int i = 0; i < 3; i++) { ink.ring(top.add(0, i * .2, 0), EAST, SOUTH, 5.4 - i * 1.5, age * .01 * (i % 2 == 0 ? 1 : -1), 48, .16 - .03 * i, i == 1 ? CREAM : GOLD, .85F * open); }
        Ink eon = INKS[Guardian.EON.ordinal()];
        for (int i = 0; i < 5; i++) { double a = TURN * i / 5 + age * .006; gear(top.add(Math.cos(a) * 6.4, -.5 - .6 * noise(i), Math.sin(a) * 6.4), EAST, SOUTH, 1.3 + .7 * noise(i * 5), age * .03 * (i % 2 == 0 ? 1 : -1), eon, .55F * open); }
        floor(mark, 0, radius, NIGHT, .30F * open, .6F * open);
        rim(mark, radius - .1, .18, GOLD, .8F * open);
    }

    static boolean striking(ScribeEntity scribe) { return scribe.phase() == 4 && (scribe.pose() == ScribeMoves.Pose.MIDNIGHT || scribe.pointed() >= 0 || scribe.struck() > 0); }
}
