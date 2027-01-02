package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.DuelView.Ink;
import com.arcanegrimoires.client.vfx.DuelView.Mark;
import com.arcanegrimoires.duel.DuelCue;
import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.duel.Guardian;
import com.arcanegrimoires.duel.ScribeEchoEntity;
import com.arcanegrimoires.duel.ScribeEntity;
import com.arcanegrimoires.duel.ScribeMoves;
import com.arcanegrimoires.magic.Pillars;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import static com.arcanegrimoires.client.vfx.AshFire.*;
import static com.arcanegrimoires.client.vfx.DuelView.*;

/**
 * What only the strokes of the corrupted scribe have: her warnings are written on the floor, her blows shake it and leave it
 * marked, and each grimoire has a body of its own. It also draws her trials.
 */
final class ScribeStrokes {
    private static final int INK = 0x0B0414, VIOLET = 0x9938FF, PALE = 0xE9CCFF, HOT = 0xFFF2C0, SMOKE = 0x2A1512, FOAM = 0xF2FCFF, SEA = 0x1272B8, DEEP = 0x0A3F78;
    /** How many props of stone one stroke can have. */
    private static final int STONES = 30;

    private ScribeStrokes() {}

    // ---------- writing ----------

    /** Letters of a hand that nobody can read: strokes over a grid of 2 by 3. */
    private static final int[][] GLYPHS = {
            {0, 0, 0, 3, 0, 3, 2, 2, 2, 2, 0, 1}, {1, 0, 1, 3, 0, 2, 2, 3, 0, 0, 2, 1}, {0, 3, 1, 0, 1, 0, 2, 3, 0, 1, 2, 1}, {0, 0, 2, 0, 1, 0, 1, 3, 0, 2, 2, 2},
            {0, 3, 2, 3, 2, 3, 0, 0, 0, 0, 2, 0}, {0, 0, 0, 2, 0, 2, 2, 3, 2, 3, 2, 1}, {1, 3, 0, 1, 0, 1, 2, 1, 2, 1, 1, 0}, {0, 0, 2, 3, 2, 0, 0, 3, 1, 2, 1, 3}};

    private static void glyph(Mark floor, Vec3 middle, Vec3 u, Vec3 v, Vec3 normal, double size, int which, double written, int color, float alpha) {
        int[] strokes = GLYPHS[Math.floorMod(which, GLYPHS.length)];
        int count = strokes.length / 4;
        for (int i = 0; i < count; i++) {
            double part = Math.clamp(written * count - i, 0, 1);
            if (part <= 0) { return; }
            Vec3 a = middle.add(u.scale((strokes[i * 4] - 1) * .36 * size)).add(v.scale((strokes[i * 4 + 1] - 1.5) * .34 * size));
            Vec3 b = middle.add(u.scale((strokes[i * 4 + 2] - 1) * .36 * size)).add(v.scale((strokes[i * 4 + 3] - 1.5) * .34 * size));
            b = a.lerp(b, part);
            if (floor != null) { a = floor.lay(a, LIFT + .016); b = floor.lay(b, LIFT + .016); }
            ink.line(a, b, normal, size * .30, INK, .55F * alpha);
            ink.line(a, b, normal, size * .15, color, alpha);
        }
    }

    /** The point of the pen, where the ink is still burning. */
    private static void nib(Vec3 at, Ink c, double age, float alpha) {
        star(at.add(0, .12, 0), .42, age, c.light(), alpha);
        streak(at.add(0, .1, 0), at.add(.35, 1.5, .2), .16, c.light(), c.main(), .8F * alpha);
    }

    /** How many corners the figure of each grimoire has, and how many it skips. */
    private static int[] figure(Mark mark) {
        if (mark.steel) { return new int[]{4, 1}; }
        if (mark.style == null) { return new int[]{6, 2}; }
        return switch (mark.style) { case IGNAR -> new int[]{3, 1}; case CEFIRA -> new int[]{5, 2}; case TECTUS -> new int[]{4, 1}; case NEREA -> new int[]{7, 3}; case VOLKAR -> new int[]{7, 2}; case HIELA -> new int[]{6, 2}; case ASTRAEL -> new int[]{5, 2}; case EON -> new int[]{12, 5}; case MAGNA -> new int[]{8, 3}; default -> new int[]{9, 4}; };
    }

    static void writeRing(Mark mark, double inner, double full, double age) {
        if (mark.style == Guardian.EON) { ScribeLegends.watch(mark, full, age); return; }
        double outer = mark.cue.radius(), written = Math.min(1, full * 1.45), first = mark.seed * .7;
        float open = (float) Math.min(1, age / 3), urge = (float) smooth((full - .7) / .3);
        int count = Math.clamp((int) (outer * 4.6), 9, 46);
        for (int i = 0; i < count; i++) {
            double own = written * count - i;
            if (own <= 0) { break; }
            letter(mark, outer - .36, first + TURN * i / count, outer > 2 ? .5 : .4, mark.seed + i * 5, own, open);
        }
        if (inner > 0) {
            int near = Math.clamp((int) (inner * 4), 7, 20);
            for (int i = 0; i < near; i++) { if (written * near > i) { letter(mark, inner + .4, first - TURN * i / near, .42, mark.seed + i * 3, written * near - i, open); } }
        } else if (outer > 1.5) {
            int[] figure = figure(mark);
            double reach = outer - .78, turn = first + age * .012;
            for (int i = 0; i < figure[0]; i++) {
                double own = Math.clamp(written * figure[0] - i, 0, 1);
                if (own <= 0) { break; }
                Vec3 a = mark.polar(reach, turn + TURN * i / figure[0], LIFT + .014), b = mark.polar(reach, turn + TURN * (i + figure[1]) / figure[0], LIFT + .014);
                ink.line(a, a.lerp(b, own), UP, .13, INK, .4F * open);
                ink.line(a, a.lerp(b, own), UP, .06, VolumeMesh.blend(mark.ink.main(), mark.ink.light(), .5 + .5 * urge), .85F * open);
            }
            rim(mark, reach * .42, .05, mark.ink.light(), .6F * open * (float) written);
        }
        if (written < 1) { nib(mark.polar(outer - .3, first + TURN * written, LIFT), mark.ink, age, open); }
    }

    private static void letter(Mark mark, double reach, double angle, double size, int which, double written, float alpha) {
        Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        glyph(mark, mark.cue.at().add(out.scale(reach)), new Vec3(-out.z, 0, out.x), out, UP, size, which, written, mark.ink.light(), alpha);
    }

    static void writeLine(Mark mark, double full, double age) {
        Vec3 from = mark.cue.at(), way = mark.cue.end().subtract(from).multiply(1, 0, 1), axis = way.normalize(), across = new Vec3(-axis.z, 0, axis.x);
        double length = way.length(), written = Math.min(1, full * 1.6), step = .95, size = Math.min(.8, mark.cue.radius() * .62);
        float open = (float) Math.min(1, age / 3);
        for (double at = .6; at < length; at += step) {
            double own = (written * length - at) / step;
            if (own <= 0) { break; }
            glyph(mark, from.add(axis.scale(at)), across, axis, UP, size, mark.seed + (int) (at * 7), own, mark.ink.light(), .85F * open);
        }
        if (written < 1) { nib(mark.lay(from.add(axis.scale(length * written)), LIFT), mark.ink, age, open); }
        if (mark.style == Guardian.VOLKAR) {                    // It already crackles before it comes.
            for (int i = 0; i < 5; i++) {
                int flicker = mark.seed + (int) (age / 2) * 31 + i * 17;
                if (noise(flicker) > .25 + full * .7) { continue; }
                double at = length * noise(flicker + 1);
                Vec3 a = mark.lay(from.add(axis.scale(at)).add(across.scale(signed(flicker + 2) * mark.cue.radius())), .05), b = mark.lay(from.add(axis.scale(Math.min(length, at + 1.6))).add(across.scale(signed(flicker + 3) * mark.cue.radius())), .05);
                VolumeMesh.arc(ink, a, b.add(0, .7 * noise(flicker + 4) * full, 0), flicker, .05, mark.ink.main(), mark.ink.light(), .9F);
            }
        }
    }

    // ---------- blows ----------

    /** A wall of pressure that opens from the middle. */
    private static void shock(Vec3 at, double radius, double since, double high, int main, int edge) {
        if (since < 0 || since > 8) { return; }
        double reach = radius * (.35 + .95 * ease(since / 8)), tall = high * (1 - since / 8);
        float fade = (float) (1 - since / 8);
        for (int i = 0; i < 40; i++) {
            Vec3 a = ArcaneMesh.radial(at, EAST, SOUTH, reach, TURN * i / 40), b = ArcaneMesh.radial(at, EAST, SOUTH, reach, TURN * (i + 1) / 40);
            Vec3 upA = ArcaneMesh.radial(at, EAST, SOUTH, reach * 1.12, TURN * i / 40).add(0, tall, 0), upB = ArcaneMesh.radial(at, EAST, SOUTH, reach * 1.12, TURN * (i + 1) / 40).add(0, tall, 0);
            ink.shaded(a, edge, .8F * fade, b, edge, .8F * fade, upB, main, 0, upA, main, 0);
        }
    }

    /** A ball of fire that swells, goes up and turns into smoke. */
    private static void fireball(Vec3 at, double radius, double age, int seed, float alpha) {
        if (radius < .05 || alpha < .02F) { return; }
        int rows = 8, sides = 14;
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < sides; k++) {
                Vec3[] p = new Vec3[4];
                int[] tone = new int[4];
                for (int i = 0; i < 4; i++) {
                    int r = row + (i > 1 ? 1 : 0), s = (k + (i == 1 || i == 2 ? 1 : 0)) % sides;
                    double lump = noise(seed + r * 37 + (r == 0 || r == rows ? 0 : s) * 11), high = Math.PI * r / rows, turn = TURN * s / sides + age * .04;
                    double reach = radius * (.82 + .34 * lump);
                    p[i] = at.add(Math.sin(high) * Math.cos(turn) * reach, Math.cos(high) * reach * 1.08, Math.sin(high) * Math.sin(turn) * reach);
                    double cool = Math.clamp(age / 7.5 + lump * .6 - .35 + .25 * Math.cos(high), 0, 1);
                    tone[i] = cool < .5 ? VolumeMesh.blend(HOT, 0xFF6A14, cool * 2) : VolumeMesh.blend(0xFF6A14, SMOKE, cool * 2 - 1);
                }
                ink.shaded(p[0], tone[0], alpha, p[1], tone[1], alpha, p[2], tone[2], alpha, p[3], tone[3], alpha);
            }
        }
        light.glowDisc(at, view(at), UP, radius * 2.1, 0xFF7A1E, .5F * alpha * (float) Math.max(0, 1 - age / 9));
    }

    /** What comes down before an ember lands. */
    static void meteor(Mark mark, double left) {
        if (left > 13) { return; }
        Vec3 head = mark.cue.at().add(left * .42, left * 1.15 + .25, -left * .25), back = new Vec3(.34, .93, -.2).normalize();
        double size = .34 + mark.cue.radius() * .09;
        for (int i = 0; i < 5; i++) {
            Vec3 off = new Vec3(signed(mark.seed + i), signed(mark.seed + i + 9), signed(mark.seed + i + 20)).scale(size * .5);
            rock(head.add(off), size * (.45 + .35 * noise(mark.seed + i * 3)), left * .25 + i, 0x3A1A12, 0xFF7A1E);
        }
        light.glowDisc(head, view(head), UP, size * 3.2, 0xFF7A1E, .8F);
        for (int i = 0; i < 7; i++) {
            Vec3 root = head.add(signed(mark.seed + i * 5) * size * .5, signed(mark.seed + i * 7) * size * .4, signed(mark.seed + i * 11) * size * .5);
            tongue(root, back.add(signed(mark.seed + i) * .12, 0, signed(mark.seed + i + 3) * .12), 2.2 + 1.6 * noise(mark.seed + i), size * 1.3, mark.seed + i, -left * 1.6, 0x5A1206, 0xFF5A12, HOT, .9F);
        }
    }

    /** A whirlwind standing on the floor. */
    private static void tornado(Vec3 at, double radius, double tall, double since, double life, Ink c) {
        float fade = (float) (1 - smooth((since - life * .45) / (life * .55)));
        double grow = ease(Math.min(1, since / 4));
        if (fade < .02F) { return; }
        for (int lane = 0; lane < 6; lane++) {
            Vec3 before = null, beforeIn = null;
            for (int i = 0; i <= 26; i++) {
                double k = i / 26.0, angle = lane * TURN / 6 + k * 7.5 + since * .75, reach = radius * (.28 + .72 * Math.pow(k, 1.3)) * (.6 + .4 * grow) + .12 * Math.sin(since * .6 + k * 9);
                Vec3 p = at.add(Math.cos(angle) * reach, .08 + tall * k * grow, Math.sin(angle) * reach), in = at.add(Math.cos(angle - .5) * reach * .93, .08 + tall * k * grow + .22, Math.sin(angle - .5) * reach * .93);
                if (before != null) {
                    float alpha = fade * (float) (.25 + .7 * Math.sin(Math.PI * Math.min(1, k + .12)));
                    ink.shaded(before, c.light(), alpha, p, c.light(), alpha, in, c.main(), 0, beforeIn, c.main(), 0);
                    ink.cross(before, p, .07, lane % 2 == 0 ? WHITE : c.light(), alpha);
                }
                before = p;
                beforeIn = in;
            }
        }
    }

    private static BlockState under(Vec3 at) {
        var state = world.getBlockState(BlockPos.containing(at.x, at.y - .3, at.z));
        return state.isAir() ? Blocks.STONE.defaultBlockState() : state;
    }

    /** A piece of the floor itself. */
    private static void stone(Mark mark, int which, StoneProp.Shape shape, Vec3 at, float yaw, float lean, double wide, double tall, double since, double sinks) {
        if (since <= 0 || which >= STONES) { return; }
        if (mark.stones == null) { mark.stones = new StoneProp[STONES]; }
        StoneProp prop = mark.stones[which];
        if (prop == null) {
            BlockPos foot = BlockPos.containing(at.x, at.y - .3, at.z);
            prop = mark.stones[which] = shape == StoneProp.Shape.SPIKE ? new StoneProp(shape, StoneProp.tint(under(at))) : StoneProp.ground(shape, Pillars.column(world, foot, shape == StoneProp.Shape.WAVE ? 2 : Pillars.HEIGHT), foot);
        }
        switch (shape) { case SPIKE -> prop.play("erupt", false, 0); case WAVE -> prop.play("surge", false, 0); default -> prop.play(since > sinks ? "sink" : "rise", false, 0); }
        poses.pushPose();
        poses.translate(at.x, at.y - .04, at.z);
        poses.mulPose(Axis.YP.rotation(yaw));
        if (lean != 0) { poses.mulPose(Axis.XP.rotationDegrees(lean)); }
        poses.scale((float) wide, (float) tall, (float) wide);
        prop.render(poses, props, (float) since, lit(at));
        poses.popPose();
    }

    private static float outwards(double angle) { return (float) Math.atan2(Math.cos(angle), Math.sin(angle)); }

    /** True when nothing else has to be drawn for it. */
    static boolean circle(Mark mark, double since, double t) {
        Vec3 at = mark.cue.at();
        double radius = mark.cue.radius();
        linger(mark, 0, radius, since);
        if (mark.steel) { shock(at.add(0, .05, 0), radius * 1.15, since, 1.1, mark.ink.main(), WHITE); glint(at, since); return false; }
        if (mark.style == null || mark.briar()) { return false; }
        switch (mark.style) {
            case IGNAR -> {
                scar(mark, 0, radius, since, t);
                shock(at.add(0, .05, 0), radius * 1.3, since, .9, 0xFF5A12, HOT);
                fireball(at.add(0, .45 + .13 * since, 0), radius * .78 * ease(Math.min(1, since / 4)), since, mark.seed, (float) (1 - smooth((since - 5) / 8)));
                flames(mark, radius, since, 16, 1.35);
                return true;
            }
            case CEFIRA -> {
                scar(mark, 0, radius, since, t);
                shock(at.add(0, .05, 0), radius * 1.2, since, 1, mark.ink.main(), WHITE);
                tornado(at, radius * 1.02, 4.4, since, mark.brief(), mark.ink);
                return true;
            }
            case TECTUS -> {
                scar(mark, 0, radius, since, t);
                shock(at.add(0, .05, 0), radius * 1.25, since, .7, 0x8D7A62, 0xD8C6A0);
                if (radius > 2) {
                    // Around her own feet it leaves her room.
                    boolean hers = world.getEntity(mark.cue.caster()) instanceof ScribeEntity scribe && scribe.distanceToSqr(at) < 4;
                    if (!hers) { stone(mark, 0, StoneProp.Shape.PILLAR, at, mark.seed, 0, .62 * radius, .30 * radius, since, mark.cue.life() - 11); }
                    for (int i = 0; i < 7; i++) {
                        double angle = TURN * i / 7 + mark.seed;
                        stone(mark, 1 + i, StoneProp.Shape.SPIKE, mark.polar(radius * .74, angle, 0), outwards(angle), 20, .6, .55 + .25 * noise(mark.seed + i), since - .4, 0);
                    }
                } else { stone(mark, 0, StoneProp.Shape.SPIKE, at, mark.seed, 0, radius * .95, .95 + .2 * noise(mark.seed), since, 0); }
                rubble(mark, at, radius, since, 8);
                return true;
            }
            case NEREA -> {
                scar(mark, 0, radius, since, t);
                shock(at.add(0, .05, 0), radius * 1.35, since, 1.5, SEA, FOAM);
                spout(at, radius, since, mark.brief(), mark.seed);
                return true;
            }
            case VOLKAR -> shock(at.add(0, .05, 0), radius * 1.3, since, .9, mark.ink.main(), mark.ink.light());
            case HIELA -> { shock(at.add(0, .05, 0), radius * 1.3, since, 1.3, mark.ink.main(), WHITE); mist(mark, 0, radius, since); }
            case ASTRAEL -> shock(at.add(0, .05, 0), radius * 1.6, since, 1.6, mark.ink.main(), mark.ink.light());
            case EON -> { scar(mark, 0, radius, since, t); shock(at.add(0, .05, 0), radius * 1.3, since, .9, 0xE6A82C, 0xFFF0B0); ScribeLegends.chime(mark, since); return true; }
            case MAGNA -> { scar(mark, 0, radius, since, t); shock(at.add(0, .05, 0), radius * 1.5, since, radius > 4 ? 3.2 : 1.2, mark.ink.main(), mark.ink.light()); ScribeLegends.impact(mark, since); return true; }
            default -> shock(at.add(0, .05, 0), radius * 1.25, since, 1, 0x1C0C30, mark.ink.main());
        }
        return false;
    }

    private static void flames(Mark mark, double radius, double since, int count, double size) {
        for (int i = 0; i < count; i++) {
            double angle = i * GOLDEN + mark.seed, reach = radius * Math.sqrt((i + .5) / count);
            Vec3 at = mark.polar(reach, angle, 0), out = at.subtract(mark.cue.at()).multiply(1, 0, 1).normalize();
            double age = since - noise(mark.seed + i) * 2, k = age / mark.brief();
            if (age <= 0 || k >= 1) { continue; }
            tongue(at, out.scale(.45).add(UP), size * (1 + .8 * noise(mark.seed + i * 3)) * ease(age / 3) * (1 - smooth((k - .3) / .7)), size * .6, mark.seed + i, age, 0x3A0D06, 0xFF5A12, HOT, (float) (1 - smooth((k - .55) / .45)));
        }
        for (int i = 0; i < count; i++) {                       // Embers that fly out with smoke behind them.
            double angle = noise(mark.seed + i * 13) * TURN, pace = .10 + .16 * noise(mark.seed + i * 17);
            Vec3 speed = new Vec3(Math.cos(angle) * pace, .25 + .25 * noise(mark.seed + i * 19), Math.sin(angle) * pace), at = fall(mark.cue.at().add(0, .3, 0), speed, since, .022), tail = fall(mark.cue.at().add(0, .3, 0), speed, Math.max(0, since - 2), .022);
            streak(at, tail, .13, HOT, 0xFF7A1E, (float) Math.max(0, 1 - since / 14));
        }
    }

    private static void rubble(Mark mark, Vec3 from, double radius, double since, int count) {
        int tone = StoneProp.tint(under(from)) & 0xFFFFFF;
        for (int i = 0; i < count; i++) {
            int seed = mark.seed + i * 41;
            double angle = noise(seed) * TURN, pace = .06 + .12 * noise(seed + 1), left = 1 - smooth((since - 14) / 8);
            Vec3 at = fall(from.add(Math.cos(angle) * radius * .5, .2, Math.sin(angle) * radius * .5), new Vec3(Math.cos(angle) * pace, .28 + .2 * noise(seed + 2), Math.sin(angle) * pace), since, .028);
            if (at.y < from.y + .08) { at = new Vec3(at.x, from.y + .08, at.z); }
            if (left > .02) { rock(at, (.06 + .10 * noise(seed + 3)) * left, Math.min(since, 14) * .3 + seed, tone, VolumeMesh.blend(tone, INK, .5)); }
        }
    }

    private static void cube(Vec3 at, double half, int color, float alpha) {
        int low = VolumeMesh.blend(color, DEEP, .28);
        for (int side = 0; side < 6; side++) {
            Vec3 out = side < 2 ? EAST : side < 4 ? UP : SOUTH, u = side < 2 ? UP : EAST, v = side < 4 ? SOUTH : UP;
            if (side >= 2 && side < 4) { u = EAST; }
            out = out.scale(side % 2 == 0 ? half : -half);
            Vec3 middle = at.add(out);
            if (out.dot(eye.subtract(middle)) <= 0) { continue; }
            u = u.scale(half);
            v = v.scale(half);
            ink.quad(middle.subtract(u).subtract(v), middle.add(u).subtract(v), middle.add(u).add(v), middle.subtract(u).add(v), side == 2 ? color : low, alpha);
        }
    }

    /** A column of water that breaks in a crown. */
    private static void spout(Vec3 at, double radius, double since, double life, int seed) {
        float fade = (float) (1 - smooth((since - life * .5) / (life * .5)));
        double tall = 6.5 * ease(Math.min(1, since / 4)) * (1 - .55 * smooth((since - 6) / (life - 6)));
        if (fade < .02F) { return; }
        int rows = 9, sides = 14;
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < sides; k++) {
                Vec3[] p = new Vec3[4];
                for (int i = 0; i < 4; i++) {
                    double h = (row + (i > 1 ? 1 : 0)) / (double) rows, angle = TURN * (k + (i == 1 || i == 2 ? 1 : 0)) / sides + h * 1.6 + since * .25;
                    double reach = radius * (.62 - .42 * Math.sin(Math.PI * Math.min(1, h * .8 + .1)) + .5 * h * h) * (1 + .05 * Math.sin(k * 3.1 + since));
                    p[i] = at.add(Math.cos(angle) * reach, tall * h, Math.sin(angle) * reach);
                }
                int low = k % 3 == 0 ? FOAM : k % 2 == 0 ? SEA : 0x2C9AD8, high = row > rows - 3 ? FOAM : low;
                ink.shaded(p[0], low, .78F * fade, p[1], low, .78F * fade, p[2], high, .78F * fade, p[3], high, .78F * fade);
            }
        }
        for (int i = 0; i < 30; i++) {
            double angle = noise(seed + i * 7) * TURN, pace = .08 + .17 * noise(seed + i * 11);
            Vec3 drop = fall(at.add(0, tall * (.3 + .7 * noise(seed + i)), 0), new Vec3(Math.cos(angle) * pace, .15 + .2 * noise(seed + i * 3), Math.sin(angle) * pace), since, .03);
            if (drop.y > at.y) { cube(drop, .07 + .09 * noise(seed + i * 5), i % 3 == 0 ? FOAM : 0x5CC4F0, fade); }
        }
    }

    /** The water turns faster and higher the closer to its edge, and there is a hole in the middle. */
    static void whirlpool(Mark mark, double since, double left) {
        double radius = mark.cue.radius() * .92;
        float open = (float) (Math.min(1, since / 8) * Math.min(1, left / 5));
        int rows = 9, sides = 34;
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < sides; k++) {
                Vec3[] p = new Vec3[4];
                for (int i = 0; i < 4; i++) {
                    double r = (row + (i > 1 ? 1 : 0)) / (double) rows, angle = TURN * (k + (i == 1 || i == 2 ? 1 : 0)) / sides, wave = .10 * Math.sin(angle * 5 + since * .5 + r * 6);
                    p[i] = mark.polar(.35 + radius * r, angle, .06 + open * (1.25 * r * r * (1 - Math.max(0, r - .78) * 3.6) + wave * r));
                }
                double swirl = Math.sin(k * TURN / sides * 3 + row * .8 + since * .42);
                int color = swirl > .72 ? FOAM : swirl > .1 ? 0x2C9AD8 : row < 2 ? DEEP : SEA;
                ink.quad(p[0], p[1], p[2], p[3], color, .74F * open);
            }
        }
        for (int i = 0; i < 26; i++) {
            double cycle = (since * .03 + noise(mark.seed + i)) % 1, angle = noise(mark.seed + i * 7) * TURN + cycle * 9, reach = radius * (1 - cycle) + .3, r = reach / radius;
            cube(mark.polar(reach, angle, .14 + open * 1.1 * r * r * (r > .8 ? .6 : 1)), .07 + .07 * noise(mark.seed + i * 3), i % 2 == 0 ? FOAM : 0x8ADCF8, open);
        }
    }

    /** Behind the front and above the floor: the back of the wave, its crest, and the hollow under it. */
    private static final double[][] WAVE = {{3.4, .02}, {2.5, .35}, {1.6, .95}, {.95, 1.6}, {.35, 2.0}, {-.25, 2.02}, {-.7, 1.7}, {-.72, 1.35}, {-.3, 1.42}, {.05, 1.1}, {.16, .5}, {.05, .02}};
    private static final int[] WATER = {DEEP, SEA, SEA, 0x2C9AD8, 0x8ADCF8, FOAM, FOAM, FOAM, 0x8ADCF8, SEA, DEEP, DEEP};

    private static void breaker(Mark mark, Vec3 from, Vec3 axis, Vec3 across, double length, double since) {
        double half = mark.cue.radius() * .98, front = length * ease(Math.min(1, (since + .6) / 7)), tall = 1.1 * ease(Math.min(1, (since + 1) / 2.5)) * (1 - smooth((since - 6) / 6));
        float fade = (float) (1 - smooth((since - 9) / 4));
        // What runs behind it over the floor.
        strip(mark, 0, front, -half, half, SEA, .5F * (float) (1 - smooth((since - 5) / 5)));
        if (tall < .04) { return; }
        int lanes = 4;
        for (int lane = 0; lane < lanes; lane++) {
            double left = Mth.lerp(lane / (double) lanes, -half, half), right = Mth.lerp((lane + 1.0) / lanes, -half, half), a = front + .3 * signed(mark.seed + lane), b = front + .3 * signed(mark.seed + lane + 1);
            for (int i = 0; i < WAVE.length - 1; i++) {
                Vec3 p = water(mark, from, axis, across, a, left, i, tall), q = water(mark, from, axis, across, b, right, i, tall), r = water(mark, from, axis, across, b, right, i + 1, tall), s = water(mark, from, axis, across, a, left, i + 1, tall);
                int low = (lane + i) % 3 == 0 ? VolumeMesh.blend(WATER[i], FOAM, .22) : WATER[i], high = WATER[i + 1];
                ink.shaded(p, low, .88F * fade, q, low, .88F * fade, r, high, .88F * fade, s, high, .88F * fade);
            }
        }
        for (int side = 0; side < 2; side++) {
            double at = side == 0 ? -half : half, place = front + .3 * signed(mark.seed + (side == 0 ? 0 : lanes));
            for (int i = 0; i < 5; i++) {
                Vec3 p = water(mark, from, axis, across, place, at, i, tall), q = water(mark, from, axis, across, place, at, i + 1, tall);
                ink.shaded(p, WATER[i], .8F * fade, q, WATER[i + 1], .8F * fade, mark.lay(q, .02), DEEP, .8F * fade, mark.lay(p, .02), DEEP, .8F * fade);
            }
        }
        for (int i = 0; i < 9; i++) {
            int seed = mark.seed + i * 23 + (int) (since / 2) * 7;
            Vec3 at = water(mark, from, axis, across, front - .2 + signed(seed) * .5, signed(seed + 1) * half, 5, tall).add(0, .15 * noise(seed + 2), 0);
            cube(at, .09 + .1 * noise(seed + 3), FOAM, fade);
        }
    }

    private static Vec3 water(Mark mark, Vec3 from, Vec3 axis, Vec3 across, double front, double side, int point, double tall) {
        double along = Math.max(0, front - WAVE[point][0]);
        return mark.lay(from.add(axis.scale(along)).add(across.scale(side)), .03 + WAVE[point][1] * tall);
    }

    static boolean line(Mark mark, double since, double t) {
        Vec3 from = mark.cue.at(), way = mark.cue.end().subtract(from).multiply(1, 0, 1), axis = way.normalize(), across = new Vec3(-axis.z, 0, axis.x);
        double length = way.length(), half = mark.cue.radius();
        float fade = (float) (1 - smooth(t)), after = after(mark, since);
        if (mark.style != Guardian.NEREA) { strip(mark, 0, length, -half * .9, half * .9, INK, .34F * after); }
        if (mark.steel || mark.style == null) { if (mark.steel && mark.cue.inner() == 0) { slash(mark, from, axis, across, length, half * .2, after); } return false; }
        switch (mark.style) {
            case IGNAR -> {
                double front = length * Math.min(1, (since + .8) / 5);
                veins(mark, from, axis, across, front, half, after, HOT, 0xFF5A12);
                strip(mark, 0, front, -half * fade, half * fade, HOT, .8F * (float) Math.max(0, 1 - since / 5));
                int steps = (int) (length / .8);
                for (int i = 0; i < steps; i++) {
                    int seed = mark.seed + i * 17;
                    double at = length * (i + .5) / steps, age = since + .8 - 5 * at / length, k = age / 13;
                    if (age <= 0 || k >= 1) { continue; }
                    Vec3 root = mark.lay(from.add(axis.scale(at)).add(across.scale(signed(seed) * half * .6)), 0);
                    double tall = (2.1 + 1.5 * noise(seed + 2)) * ease(age / 2.5) * (1 - smooth((k - .25) / .75));
                    tongue(root, UP.add(axis.scale(.35)).add(across.scale(signed(seed + 1) * .3)), tall, 1.05 + half * .35, seed, age, 0x3A0D06, 0xFF5A12, HOT, (float) (1 - smooth((k - .5) / .5)));
                    if (i % 3 == 0) { fireball(root.add(0, .5 + .16 * age, 0), (.55 + .4 * noise(seed + 5)) * ease(Math.min(1, age / 3)), age, seed, .85F * (float) (1 - smooth((age - 4) / 7))); }
                }
                return true;
            }
            case CEFIRA -> { gust(mark, from, axis, length, since, fade); slash(mark, from, axis, across, length, half * .25, after); return true; }
            case NEREA -> { breaker(mark, from, axis, across, length, since); return true; }
            case VOLKAR -> {
                slash(mark, from, axis, across, length, half * .3, after);
                if (since < 10) {
                    // The sky comes down where the line crosses whoever it was for.
                    Vec3 middle = mark.lay(from.add(axis.scale(length * .5)), 0);
                    int flicker = mark.seed + (int) (since / 2) * 37;
                    float power = (float) (1 - since / 11);
                    bolt(middle.add(signed(mark.seed) * 4, 20, signed(mark.seed + 1) * 4), middle, flicker, .17, mark.ink, power);
                    light.glowDisc(middle.add(0, .06, 0), EAST, SOUTH, 3.4, mark.ink.main(), .8F * power);
                    shock(middle.add(0, .05, 0), 2.6, since, .8, mark.ink.main(), mark.ink.light());
                    for (int i = 0; i < 6; i++) {
                        Vec3 a = mark.lay(from.add(axis.scale(length * (i + noise(flicker + i)) / 6)), .05);
                        VolumeMesh.arc(ink, a, a.add(signed(flicker + i * 3) * 1.2, .8 + 1.6 * noise(flicker + i * 5), signed(flicker + i * 7) * 1.2), flicker + i, .06, mark.ink.main(), mark.ink.light(), power);
                    }
                }
            }
            case HIELA -> { mist(mark, from, axis, across, length, half, since); frost(mark, from, axis, across, length, half, after); }
            case UMBRA -> { for (int i = -1; i <= 1; i++) { slash(mark, from.add(across.scale(i * half * .55)), axis, across, length, half * .2, after); } }
            case ASTRAEL -> { slash(mark, from, axis, across, length, half * .2, after); ScribeLegends.beam(mark, since); return true; }
            default -> {}
        }
        return false;
    }

    static void donut(Mark mark, double since) {
        double inner = mark.cue.inner(), outer = mark.cue.radius();
        linger(mark, inner, outer, since);
        if (mark.style == Guardian.TECTUS) {
            for (int i = 0; i < 9; i++) {
                double angle = TURN * i / 9 + mark.seed;
                stone(mark, i, StoneProp.Shape.PILLAR, mark.polar((inner + outer) * .5, angle, 0), outwards(angle), 9, 1.35, .62 + .16 * noise(mark.seed + i), since - .5 * (i % 3), mark.cue.life() - 11);
            }
            for (int i = 0; i < 14; i++) {
                double angle = TURN * i / 14 + mark.seed * 2;
                stone(mark, 9 + i, StoneProp.Shape.SPIKE, mark.polar(i % 2 == 0 ? outer - .45 : inner + .5, angle, 0), outwards(angle) + (i % 2 == 0 ? 0 : (float) Math.PI), 16, .62, .55 + .3 * noise(mark.seed + i * 3), since - .6, 0);
            }
            shock(mark.cue.at().add(0, .05, 0), outer * 1.1, since, .9, 0x8D7A62, 0xD8C6A0);
            rubble(mark, mark.cue.at(), outer * 1.4, since, 14);
        } else if (mark.style == Guardian.HIELA) { mist(mark, inner, outer, since); }
    }

    /** The wave of stone is the floor itself, rolled up. */
    static boolean wave(Mark mark, double since) {
        if (mark.style != Guardian.TECTUS) { return false; }
        double front = Math.min(mark.cue.radius(), (since + 1) * .55), left = mark.cue.life() - since;
        int sectors = Math.clamp((int) (front * 2.6), 8, STONES - 2);
        for (int i = 0; i < sectors; i++) {
            double angle = TURN * i / sectors, wide = front * TURN / sectors;
            stoneWave(mark, i, mark.polar(front, angle, 0), (float) Math.atan2(-Math.cos(angle), -Math.sin(angle)), wide * .62, (.52 + .1 * noise(mark.seed + i)) * Math.min(1, left / 5), since);
        }
        rim(mark, front + .2, .22, 0xD8C6A0, .7F);
        floor(mark, Math.max(0, front - 2.4), front, INK, 0, .4F);
        return true;
    }

    private static void stoneWave(Mark mark, int which, Vec3 at, float yaw, double wide, double tall, double since) {
        if (mark.stones == null) { mark.stones = new StoneProp[STONES]; }
        StoneProp prop = mark.stones[which];
        if (prop == null) {
            BlockPos foot = BlockPos.containing(at.x, at.y - .3, at.z);
            prop = mark.stones[which] = StoneProp.ground(StoneProp.Shape.WAVE, Pillars.column(world, foot, 2), foot).play("surge", false, 0);
        }
        poses.pushPose();
        poses.translate(at.x, at.y - .02, at.z);
        poses.mulPose(Axis.YP.rotation(yaw));
        poses.scale((float) wide, (float) tall, .6F);
        // It goes on for longer than its clip, so it never gets to the part where it falls apart.
        prop.render(poses, props, (float) Math.min(since, 14), lit(at));
        poses.popPose();
    }

    // ---------- what stays ----------

    /** From 1 to 0 while the mark of a blow goes away. */
    private static float after(Mark mark, double since) { return (float) (Math.min(1, since / 2) * (1 - smooth((since - mark.brief() * .5) / (mark.cue.life() - mark.brief() * .5)))); }

    private static void linger(Mark mark, double inner, double outer, double since) {
        float after = after(mark, since);
        if (after < .02F) { return; }
        floor(mark, inner, outer, INK, .55F * after, .12F * after);
        int main = mark.steel || mark.style == null ? mark.ink.main() : switch (mark.style) { case TECTUS -> 0x2B2018; case NEREA -> 0x5CC4F0; default -> mark.ink.main(); };
        int count = Math.clamp((int) (outer * 2.6), 5, 22);
        for (int i = 0; i < count; i++) {
            double angle = TURN * (i + .6 * noise(mark.seed + i)) / count, reach = inner + .15, step = (outer - inner) / 5;
            Vec3 before = mark.polar(reach, angle, LIFT + .01);
            for (int k = 0; k < 5; k++) {
                angle += signed(mark.seed + i * 13 + k) * .35 / Math.max(1, reach);
                reach += step * (.7 + .5 * noise(mark.seed + i * 7 + k));
                if (reach > outer * 1.04) { break; }
                Vec3 next = mark.polar(reach, angle, LIFT + .01);
                ink.line(before, next, UP, .15 * (1 - k * .15), INK, .7F * after);
                ink.line(before, next, UP, .06 * (1 - k * .15), main, .9F * after);
                before = next;
            }
        }
    }

    /** A cut that goes on glowing. */
    private static void slash(Mark mark, Vec3 from, Vec3 axis, Vec3 across, double length, double wide, float after) {
        if (after < .02F) { return; }
        Vec3 before = mark.lay(from, LIFT + .012);
        int steps = Math.max(4, (int) (length / .9));
        for (int i = 1; i <= steps; i++) {
            Vec3 next = mark.lay(from.add(axis.scale(length * i / steps)).add(across.scale(i == steps ? 0 : signed(mark.seed + i * 7) * wide)), LIFT + .012);
            double thick = Math.sin(Math.PI * Math.min(1, .12 + .88 * i / steps));
            ink.line(before, next, UP, .05 + .32 * thick, INK, .8F * after);
            ink.line(before, next, UP, .03 + .11 * thick, VolumeMesh.blend(mark.ink.main(), mark.ink.light(), after * .6), after);
            before = next;
        }
    }

    private static void veins(Mark mark, Vec3 from, Vec3 axis, Vec3 across, double length, double half, float after, int hot, int main) {
        for (int lane = 0; lane < 4; lane++) {
            Vec3 before = null;
            for (double at = 0; at < length; at += .8) {
                Vec3 next = mark.lay(from.add(axis.scale(at)).add(across.scale((lane - 1.5) * half * .5 + signed(mark.seed + lane * 31 + (int) (at * 10)) * .35)), LIFT + .012);
                if (before != null) { ink.line(before, next, UP, .16, main, .7F * after); ink.line(before, next, UP, .06, hot, after); }
                before = next;
            }
        }
    }

    private static void flake(Mark mark, Vec3 at, double size, double turn, float alpha) {
        for (int arm = 0; arm < 6; arm++) {
            double angle = turn + TURN * arm / 6;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), side = new Vec3(-out.z, 0, out.x), root = mark.lay(at, LIFT + .012), mid = mark.lay(at.add(out.scale(size * .55)), LIFT + .012);
            ink.line(root, mark.lay(at.add(out.scale(size)), LIFT + .012), UP, .05, WHITE, .8F * alpha);
            for (int s = -1; s <= 1; s += 2) { ink.line(mid, mark.lay(at.add(out.scale(size * .82)).add(side.scale(s * size * .26)), LIFT + .012), UP, .04, 0xBFE8FF, .8F * alpha); }
        }
    }

    private static void frost(Mark mark, Vec3 from, Vec3 axis, Vec3 across, double length, double half, float after) {
        if (after < .02F) { return; }
        strip(mark, 0, length, -half * 1.1, half * 1.1, 0xCDEBFF, .42F * after);
        for (int i = 0; i * 1.3 < length; i++) { flake(mark, from.add(axis.scale(.6 + i * 1.3)).add(across.scale(signed(mark.seed + i) * half * .6)), .55 + .35 * noise(mark.seed + i * 3), mark.seed + i, after); }
    }

    private static void puff(Vec3 at, double size, int color, float alpha) { ink.glowDisc(at, view(at), UP, size, color, alpha); }

    private static void mist(Mark mark, Vec3 from, Vec3 axis, Vec3 across, double length, double half, double since) {
        float fade = (float) (1 - smooth((since - 4) / 16));
        if (fade < .02F) { return; }
        for (int i = 0; i < 9; i++) {
            int seed = mark.seed + i * 19;
            puff(mark.lay(from.add(axis.scale(length * (i + noise(seed)) / 9)).add(across.scale(signed(seed + 1) * half * (1 + since * .06))), .3 + .03 * since), .9 + .07 * since, 0xE6F6FF, .34F * fade);
        }
    }

    private static void mist(Mark mark, double inner, double outer, double since) {
        float fade = (float) (1 - smooth((since - 4) / 16));
        if (fade < .02F) { return; }
        int count = outer > 8 ? 34 : 12;
        for (int i = 0; i < count; i++) {
            double reach = Math.sqrt(Mth.lerp((i + .5) / count, inner * inner, outer * outer));
            puff(mark.polar(reach + .05 * since, i * GOLDEN + mark.seed, .3 + .03 * since), 1.1 + .07 * since, 0xE6F6FF, .32F * fade);
            if (i % 2 == 0) { flake(mark, mark.polar(reach, i * GOLDEN + mark.seed, 0), .6 + .4 * noise(mark.seed + i), mark.seed + i, after(mark, since)); }
        }
    }

    private static void glint(Vec3 at, double since) {
        if (since > 7) { return; }
        float fade = (float) (1 - since / 7);
        Vec3 middle = at.add(0, 1.1, 0), side = view(middle);
        for (int s = -1; s <= 1; s += 2) { ink.shaded(middle.add(0, .09, 0), WHITE, fade, middle.add(side.scale(s * (2 + since * .5))), WHITE, 0, middle.add(side.scale(s * (2 + since * .5))), WHITE, 0, middle.subtract(0, .09, 0), WHITE, fade); }
        streak(middle, middle.add(0, 5, 0), .34 * fade, WHITE, 0x8FA8EE, fade);
    }

    /** The crescent that flies: two blades, one inside the other, and the air that they leave open. */
    static void blade(Vec3 at, Vec3 axis, double size, double age, int seed) {
        Ink c = INKS[Guardian.CEFIRA.ordinal()];
        Vec3 side = axis.cross(UP).normalize();
        double roll = .35 * Math.sin(age * .5 + seed), born = Math.min(1, age / 3);
        Vec3 wing = side.scale(Math.cos(roll)).add(0, Math.sin(roll), 0);
        for (int layer = 0; layer < 3; layer++) {
            double wide = size * (1.5 - layer * .3) * born, back = layer * size * .55, deep = size * (.75 - layer * .15);
            float alpha = 1 - layer * .28F;
            for (int i = -6; i < 6; i++) {
                double a = i / 6.0, b = (i + 1) / 6.0;
                double thin = .2 * size * (1 - a * a), next = .2 * size * (1 - b * b);
                Vec3 pa = at.add(wing.scale(a * wide)).subtract(axis.scale(back + a * a * size * 1.35)), pb = at.add(wing.scale(b * wide)).subtract(axis.scale(back + b * b * size * 1.35));
                Vec3 qa = pa.subtract(axis.scale(deep * (1 - a * a))), qb = pb.subtract(axis.scale(deep * (1 - b * b)));
                ink.shaded(pa, WHITE, alpha, pb, WHITE, alpha, qb, c.main(), .15F * alpha, qa, c.main(), .15F * alpha);
                ink.shaded(pa.add(0, thin, 0), c.light(), 0, pb.add(0, next, 0), c.light(), 0, pb, WHITE, alpha, pa, WHITE, alpha);
                ink.shaded(pa, WHITE, alpha, pb, WHITE, alpha, pb.subtract(0, next, 0), c.light(), 0, pa.subtract(0, thin, 0), c.light(), 0);
            }
        }
        for (int s = -1; s <= 1; s += 2) {
            Vec3 tip = at.add(wing.scale(s * size * 1.45 * born)).subtract(axis.scale(size * 1.3)), before = tip;
            for (int i = 1; i <= 9; i++) {
                Vec3 next = tip.subtract(axis.scale(i * .42)).add(0, .12 * Math.sin(i * 1.1 - age), 0).add(wing.scale(.10 * Math.cos(i * 1.1 - age)));
                ink.cross(before, next, .09 * (1 - i / 10.0), i % 3 == 0 ? WHITE : c.main(), .8F * (1 - i / 10F));
                before = next;
            }
        }
    }

    /** The air that a thorn cuts, full of pollen. */
    static void wake(Vec3 at, Vec3 axis, double age, int seed) {
        Vec3 side = axis.cross(UP).normalize();
        for (int lane = 0; lane < 3; lane++) {
            Vec3 before = at;
            for (int i = 1; i <= 8; i++) {
                double turn = lane * TURN / 3 + i * .7 - age * .9, open = .05 + .035 * i;
                Vec3 next = at.subtract(axis.scale(i * .34)).add(side.scale(Math.cos(turn) * open)).add(0, Math.sin(turn) * open, 0);
                ink.cross(before, next, .07 * (1 - i / 9.0), lane == 0 ? 0xE2FF9A : lane == 1 ? 0x74C832 : 0xF58AC4, .75F * (1 - i / 9F));
                before = next;
            }
        }
        light.glowDisc(at, view(at), UP, .5, 0x74C832, .35F);
    }

    // ---------- what everyone feels ----------

    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1, .15F, .25F), 1.1F), DARK = new DustParticleOptions(new Vector3f(.09F, .03F, .16F), 1.6F), PURPLE = new DustParticleOptions(new Vector3f(.6F, .25F, 1), 1);

    /** What the game itself throws into the air when a stroke lands. */
    static void land(ClientLevel level, Mark mark) {
        DuelCue cue = mark.cue;
        Vec3 from = cue.at(), way = cue.end().subtract(from).multiply(1, 0, 1);
        boolean line = cue.shape() == Shape.LINE;
        if (!line && cue.shape() != Shape.CIRCLE && cue.shape() != Shape.DONUT && cue.shape() != Shape.HALF && cue.shape() != Shape.WEDGE) { return; }
        double length = way.length(), radius = cue.radius();
        int count = Math.clamp((int) (line ? length * (1 + radius) * 1.2 : radius * radius * 2.4), 10, 54);
        Vec3 across = line ? new Vec3(-way.z / length, 0, way.x / length) : Vec3.ZERO;
        for (int i = 0; i < count; i++) {
            Vec3 at;
            if (line) { at = from.add(way.scale(noise(mark.seed + i))).add(across.scale(signed(mark.seed + i * 3) * radius)); }
            else {
                double reach = Math.sqrt(Mth.lerp(noise(mark.seed + i), cue.inner() * cue.inner(), radius * radius)), angle = noise(mark.seed + i * 7) * TURN;
                at = from.add(Math.cos(angle) * reach, 0, Math.sin(angle) * reach);
                if (cue.shape() == Shape.HALF && at.subtract(from).dot(cue.end()) < 0) { continue; }
                if (cue.shape() == Shape.WEDGE) { angle = Math.atan2(cue.end().z, cue.end().x) + cue.inner() * signed(mark.seed + i * 7); reach = radius * Math.sqrt(noise(mark.seed + i)); at = from.add(Math.cos(angle) * reach, 0, Math.sin(angle) * reach); }
            }
            at = mark.lay(at, .1);
            Vec3 out = at.subtract(from).multiply(1, 0, 1).normalize();
            double up = .12 + .3 * noise(mark.seed + i * 11);
            if (i % (mark.style == Guardian.TECTUS || mark.briar() ? 1 : 3) == 0) { level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under(at)), at.x, at.y, at.z, out.x * .2, up, out.z * .2); }
            ParticleOptions matter = matter(mark, i);
            if (matter != null) { level.addParticle(matter, at.x, at.y + .2 * noise(i), at.z, out.x * .06, up * .5, out.z * .06); }
        }
    }

    private static ParticleOptions matter(Mark mark, int i) {
        if (mark.steel) { return i % 2 == 0 ? ParticleTypes.CRIT : ParticleTypes.ENCHANTED_HIT; }
        if (mark.style == null) { return i % 2 == 0 ? DARK : PURPLE; }
        return switch (mark.style) {
            case IGNAR -> i % 7 == 0 ? ParticleTypes.LAVA : i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME;
            case CEFIRA -> i % 6 == 0 ? ParticleTypes.SMALL_GUST : ParticleTypes.CLOUD;
            case TECTUS -> i % 5 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : null;
            case NEREA -> i % 4 == 0 ? ParticleTypes.BUBBLE_POP : ParticleTypes.SPLASH;
            case VOLKAR -> i % 3 == 0 ? RED : ParticleTypes.ELECTRIC_SPARK;
            case SYLVARA -> i % 2 == 0 ? new BlockParticleOption(ParticleTypes.BLOCK, Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()) : ParticleTypes.CHERRY_LEAVES;
            case HIELA -> i % 4 == 0 ? new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()) : ParticleTypes.SNOWFLAKE;
            case UMBRA -> i % 3 == 0 ? ParticleTypes.SCULK_SOUL : DARK;
            case ASTRAEL -> i % 3 == 0 ? ParticleTypes.WITCH : ParticleTypes.REVERSE_PORTAL;
            case EON -> i % 2 == 0 ? ParticleTypes.WAX_ON : ParticleTypes.ELECTRIC_SPARK;
            case MAGNA -> i % 3 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.WITCH;
            default -> null;
        };
    }

    /** What goes on rising from it meanwhile. */
    static void breathe(ClientLevel level, Mark mark, int since) {
        DuelCue cue = mark.cue;
        if (since < 0 && mark.style == Guardian.IGNAR && cue.shape() == Shape.CIRCLE && since > -13) {
            Vec3 at = cue.at().add(-since * .42, -since * 1.15 + .6, since * .25);
            level.addParticle(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 0, .02, 0);
            level.addParticle(ParticleTypes.FLAME, at.x, at.y, at.z, 0, .03, 0);
        }
        if (since < 0) { return; }
        if (cue.shape() == Shape.WAVE && since % 2 == 0) {
            double front = (since + 1) * .55;
            for (int i = 0; i < 14; i++) {
                Vec3 at = mark.polar(front, TURN * (i + noise(mark.seed + since + i)) / 14, .1);
                level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, under(at)), at.x, at.y, at.z, 0, .2, 0);
            }
        }
        if (cue.shape() == Shape.HANDS && mark.shadow()) {
            int count = Math.max(1, (int) Math.round(cue.end().z));
            for (int hand = 0; hand < count; hand++) {
                Vec3 at = mark.polar(1 + (cue.radius() - 1) * noise(mark.seed + since * 7 + hand), cue.end().x + cue.end().y * since + TURN * hand / count, .3);
                level.addParticle(since % 3 == 0 ? ParticleTypes.SCULK_SOUL : DARK, at.x, at.y, at.z, 0, .05, 0);
            }
        }
        if (cue.shape() == Shape.PULL || cue.shape() == Shape.ZONE && since % 2 == 0) {
            double angle = noise(mark.seed + since * 3) * TURN, reach = cue.radius() * Math.sqrt(noise(mark.seed + since * 5));
            Vec3 at = mark.polar(reach, angle, .2);
            ParticleOptions matter = matter(mark, since);
            if (matter != null) { level.addParticle(matter, at.x, at.y + (cue.shape() == Shape.PULL ? .8 : 0), at.z, 0, .05, 0); }
        }
    }

    private static double weight(Mark mark) {
        if (mark.steel) { return .9; }
        if (mark.style == null) { return .8; }
        return switch (mark.style) { case TECTUS, MAGNA -> 1.5; case IGNAR, VOLKAR, ASTRAEL -> 1.1; case NEREA -> 1; case CEFIRA -> .55; default -> .75; };
    }

    /** Degrees that the head of whoever is close moves when something lands. */
    static Vec3 shake(Vec3 viewer, float partial) {
        Vec3 total = Vec3.ZERO;
        for (Mark mark : MARKS) {
            DuelCue cue = mark.cue;
            double since = tick - mark.start + partial - cue.delay();
            if (!mark.scribe || since < 0 || since > 9) { continue; }
            switch (cue.shape()) { case CIRCLE, LINE, DONUT, HALF, SHATTER, WAVE, WEDGE, NOVA -> {} default -> { continue; } }
            double away = Math.max(0, viewer.distanceTo(cue.shape() == Shape.LINE ? cue.at().lerp(cue.end(), .5) : cue.at()) - cue.radius());
            double power = weight(mark) * Math.min(1.5, .55 + cue.radius() * .12) * Mth.square(1 - since / 9) * Math.max(0, 1 - away / 15);
            total = total.add(Math.sin(since * 3.1 + mark.seed) * power, Math.cos(since * 2.7 + mark.seed) * power, 0);
        }
        double most = 2.2;
        return total.lengthSqr() > most * most ? total.normalize().scale(most) : total;
    }

    // ---------- her trials ----------

    private static Ink inkOf(ScribeEntity scribe, int book) {
        var guardian = Guardian.of(com.arcanegrimoires.book.Grimoires.get(ScribeMoves.books(scribe.phase()).get(Math.min(2, book))));
        return INKS[guardian == null ? DuelCue.STEEL : guardian.ordinal()];
    }

    /** Each loose grimoire holds a third of the shell around her. */
    static void shell(ScribeEntity scribe, Vec3 feet, float partial) {
        double age = scribe.tickCount + partial, radius = 2.15 + .04 * Math.sin(age * .2);
        Vec3 middle = feet.add(0, 2.1, 0);
        int rows = 7, sides = 18;
        for (int k = 0; k < sides; k++) {
            int book = k / (sides / 3);
            if (!scribe.apart(book)) { continue; }
            Ink c = inkOf(scribe, book);
            for (int row = 1; row < rows; row++) {
                float beat = (float) (.5 + .5 * Math.sin(age * .17 - row * .9 + k * 1.3));
                Vec3[] p = new Vec3[4];
                for (int i = 0; i < 4; i++) {
                    double high = Math.PI * (row + (i > 1 ? .94 : .06)) / (rows + .5), turn = TURN * (k + (i == 1 || i == 2 ? .94 : .06)) / sides + age * .02;
                    p[i] = middle.add(Math.sin(high) * Math.cos(turn) * radius, Math.cos(high) * radius, Math.sin(high) * Math.sin(turn) * radius);
                }
                ink.quad(p[0], p[1], p[2], p[3], c.main(), .13F + .16F * beat);
                for (int i = 0; i < 4; i++) { ink.line(p[i], p[(i + 1) % 4], p[i].subtract(middle).normalize(), .035, c.light(), .35F + .4F * beat); }
            }
        }
    }

    /** What ties a loose grimoire to her, and how much it has left. */
    static void echo(ScribeEchoEntity echo, float partial) {
        ScribeEntity scribe = echo.owner();
        if (scribe == null) { return; }
        Vec3 at = echo.getPosition(partial);
        if (at.distanceToSqr(eye) > FAR) { return; }
        double age = echo.tickCount + partial;
        if (echo.kind() == ScribeEchoEntity.SHADE) { return; }
        if (!echo.loose() && !echo.image()) { ScribeTrials.draw(echo, scribe, at, partial); return; }
        if (echo.image()) { ScribeBooks.as(echo, scribe, partial, () -> ScribeBooks.threads(scribe, partial, ink, light)); return; }
        Ink c = inkOf(scribe, echo.kind());
        Vec3 heart = at.add(0, 1, 0), her = scribe.getPosition(partial).add(0, 2.1, 0), before = heart, way = her.subtract(heart), side = way.cross(UP).normalize();
        for (int i = 1; i <= 16; i++) {
            double k = i / 16.0, swell = Math.sin(Math.PI * k) * .35, beat = Math.max(0, Math.sin(k * 11 + age * .35));
            Vec3 next = heart.add(way.scale(k)).add(side.scale(swell * Math.sin(k * 7 + age * .11))).add(0, swell * Math.cos(k * 5 - age * .09) * .7, 0);
            ink.cross(before, next, .07, INK, .7F);
            ink.cross(before, next, .03 + .05 * beat, c.main(), (float) (.35 + .6 * beat));
            before = next;
        }
        float left = echo.getHealth() / echo.getMaxHealth();
        Vec3 look = eye.subtract(heart).normalize(), u = perpendicular(look), v = look.cross(u);
        light.glowDisc(heart, u, v, 1.5, c.main(), .45F);
        for (int i = 0; i < 40; i++) {                          // It runs out like a clock.
            boolean full = i < left * 40;
            double a = Math.PI / 2 + TURN * i / 40, b = Math.PI / 2 + TURN * (i + .86) / 40;
            Vec3 p = ArcaneMesh.radial(heart, u, v, 1.18, a), q = ArcaneMesh.radial(heart, u, v, 1.18, b);
            ink.line(p, q, look, .15, INK, .7F);
            ink.line(p, q, look, .09, full ? c.light() : c.dark(), full ? 1 : .5F);
        }
        Vec3 floor = new Vec3(at.x, scribe.getY() + LIFT, at.z);
        ink.glowDisc(floor, EAST, SOUTH, 1.5, INK, .7F);
        ink.ring(floor.add(0, .01, 0), EAST, SOUTH, 1.1, age * .05, 6, .07, c.main(), .9F);
        ink.ring(floor.add(0, .012, 0), EAST, SOUTH, 1.1, -age * .05, 6, .05, c.light(), .8F);
        streak(floor, heart, .3, c.light(), c.main(), .45F);
    }

    static boolean sealing(ScribeEntity scribe) { return scribe.phase() == 2 && (scribe.pose() == ScribeMoves.Pose.SEAL || scribe.apart(0) && scribe.apart(1) && scribe.apart(2)); }

    /** The seal stands behind her: one ring for each grimoire, written from the outside in. */
    static void seal(ScribeEntity scribe, Vec3 feet, float partial) {
        double yaw = Math.toRadians(scribe.getPreciseBodyRotation(partial)), age = scribe.tickCount + partial, sign = scribe.signAge(partial);
        Vec3 look = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), u = new Vec3(look.z, 0, -look.x), middle = feet.add(0, 3.1, 0).subtract(look.scale(.95));
        boolean whole = scribe.apart(0) && scribe.apart(1) && scribe.apart(2);
        double open = whole ? 1 + .35 * ease(Math.min(1, sign / 20)) : ease(Math.min(1, scribe.actAge(partial) / 16));
        float fade = whole ? (float) (1 - smooth((sign - 20) / 16)) : (float) open;
        if (fade < .02F) { return; }
        ink.glowDisc(middle.subtract(look.scale(.04)), u, UP, 3.7 * open, INK, .8F * fade);
        for (int ring = 0; ring < 3; ring++) {
            Ink c = inkOf(scribe, ring);
            double outer = (3.35 - ring * .92) * open, inner = outer - .66 * open, turn = age * (ring % 2 == 0 ? .008 : -.008) * (whole ? 6 : 1);
            if (scribe.broken(ring)) {                          // Crossed out: its pieces fall, and only a scratch is left.
                if (sign < 16 && scribe.breaking(ring)) {
                    for (int i = 0; i < 22; i++) {
                        double angle = TURN * i / 22;
                        Vec3 piece = ArcaneMesh.radial(middle, u, UP, outer - .3, angle).add(ArcaneMesh.radial(Vec3.ZERO, u, UP, sign * .07, angle)).add(look.scale(sign * .1 * noise(i))).add(0, -.012 * sign * sign, 0);
                        glyph(null, piece, u, UP, look, .5, i, 1, c.light(), fade * (float) (1 - sign / 16));
                    }
                }
                circleOf(middle, u, outer, 40, .03, 0x4A4060, .6F * fade, 1);
                continue;
            }
            boolean writing = scribe.writing() == ring;
            double written = scribe.apart(ring) ? 1 : writing ? Math.min(1, sign / 40) : 0;
            circleOf(middle, u, outer, 48, .05, VolumeMesh.blend(c.dark(), c.main(), .5), .55F * fade, 1);
            if (written <= 0) { continue; }
            circleOf(middle, u, outer, 60, .13, c.main(), fade, written);
            circleOf(middle, u, inner, 48, .07, c.light(), fade, written);
            int count = 20 - ring * 5;
            for (int i = 0; i < count; i++) {
                double own = written * count - i, angle = Math.PI / 2 - TURN * (i + .5) / count + (writing ? 0 : turn);
                if (own <= 0) { break; }
                Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, UP, 1, angle), side = look.cross(out);
                glyph(null, middle.add(out.scale((outer + inner) * .5)).add(look.scale(.02)), side, out, look, .62 * open, ring * 11 + i * 3, own, c.light(), fade);
            }
            if (written < 1) {
                Vec3 tip = ArcaneMesh.radial(middle, u, UP, outer, Math.PI / 2 - TURN * written).add(look.scale(.05));
                star(tip, .6, age, c.light(), 1);
                Vec3 hand = feet.add(0, 2.5, 0).add(look.scale(.5)).subtract(u.scale(.35));
                streak(tip, hand, .16, c.light(), c.main(), .9F);
            }
        }
        // The eye that reads it.
        double lid = .42 * open * (.55 + .45 * Math.min(1, 1.6 * Math.abs(Math.sin(age * .045))));
        for (int i = 0; i < 10; i++) {
            double a = -1 + .2 * i, b = a + .2;
            Vec3 pa = middle.add(u.scale(a * .62 * open)), pb = middle.add(u.scale(b * .62 * open));
            ink.quad(pa.add(0, lid * (1 - a * a), 0), pb.add(0, lid * (1 - b * b), 0), pb.subtract(0, lid * (1 - b * b), 0), pa.subtract(0, lid * (1 - a * a), 0), VIOLET, .85F * fade);
        }
        ink.quad(middle.add(look.scale(.03)).add(0, lid, 0), middle.add(look.scale(.03)).add(u.scale(.09)), middle.add(look.scale(.03)).subtract(0, lid, 0), middle.add(look.scale(.03)).subtract(u.scale(.09)), INK, fade);
    }

    /** Starts at the top and goes round like a clock. */
    private static void circleOf(Vec3 middle, Vec3 u, double radius, int sides, double wide, int color, float alpha, double part) {
        Vec3 normal = u.cross(UP);
        for (int i = 0; i < sides * part; i++) { ink.line(ArcaneMesh.radial(middle, u, UP, radius, Math.PI / 2 - TURN * i / sides), ArcaneMesh.radial(middle, u, UP, radius, Math.PI / 2 - TURN * Math.min(part, (i + 1.0) / sides)), normal, wide, color, alpha); }
    }

    /** Night closes over the place, with the black sun on top. */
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
                float[] deep = new float[4];
                for (int i = 0; i < 4; i++) {
                    double high = Math.PI / 2 * (row + (i > 1 ? 1 : 0)) / rows, turn = TURN * (k + (i == 1 || i == 2 ? 1 : 0)) / sides;
                    p[i] = middle.add(Math.cos(high) * Math.cos(turn) * radius, Math.sin(high) * radius * .8, Math.cos(high) * Math.sin(turn) * radius);
                    deep[i] = (.80F + .12F * (float) Math.sin(turn * 3 + high * 4 + age * .05)) * open;
                }
                if (p[0].subtract(middle).dot(eye.subtract(p[0])) > 0) { continue; }
                ink.shaded(p[0], INK, deep[0], p[1], INK, deep[1], p[2], 0x160828, deep[2], p[3], 0x160828, deep[3]);
            }
        }
        for (int i = 0; i < 26; i++) {
            double angle = TURN * i / 26, rise = ((age * .01 + noise(i * 3)) % 1);
            Vec3 at = middle.add(Math.cos(angle) * (radius - .4), 0, Math.sin(angle) * (radius - .4));
            tongue(at.add(0, .05, 0), UP, 2 + 2.2 * noise(i), 1.5, i * 7, age * .6, 0x05020A, 0x1C0C30, 0x8238DC, .8F * open);
            Vec3 mote = ArcaneMesh.radial(middle, EAST, SOUTH, radius * noise(i * 11), noise(i * 7) * TURN).add(0, 7 * rise, 0);
            dot(mote, .05, 0xB070F0, open * (float) Math.sin(Math.PI * rise));
        }
        floor(mark, 0, radius, INK, .34F * open, .6F * open);
        rim(mark, radius - .1, .16, 0x8238DC, .8F * open);
        sun(middle.add(0, 9.5, 0), 16 * open);
    }
}
