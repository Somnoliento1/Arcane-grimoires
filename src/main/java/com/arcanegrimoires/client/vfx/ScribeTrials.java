package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.DuelView.Ink;
import com.arcanegrimoires.client.vfx.DuelView.Mark;
import com.arcanegrimoires.duel.Guardian;
import com.arcanegrimoires.duel.ScribeEchoEntity;
import com.arcanegrimoires.duel.ScribeEntity;
import com.arcanegrimoires.duel.ScribeFeats;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;
import static com.arcanegrimoires.client.vfx.DuelView.*;
import static com.arcanegrimoires.client.vfx.VolumeMesh.blend;

/** What can be seen of the trials where one strikes back, lures, looks and carries. */
final class ScribeTrials {
    private static final int INK = 0x0B0414, GOLD = 0xFFD98A, STAR = 0xFFE9A8, FOAM = 0xF2FCFF, SEA = 0x1272B8, DEEP = 0x0A3F78, SHALLOW = 0x2C9AD8;
    private static final int BARK = 0x4A5A26, BARK_LIGHT = 0x86A83C, CHAR = 0x1C1614, EMBER = 0xFF7A2A, HORN = 0xD8D08A;
    private static final int TRAIL = 12;
    private static final Vec3 SUN = new Vec3(.38, .82, .43).normalize();

    private ScribeTrials() {}

    /** Where each ball has been. */
    private static final Map<Integer, Deque<Vec3>> TRAILS = new HashMap<>();

    static void forget() { TRAILS.clear(); }

    static void tick(LocalPlayer player) {
        TRAILS.keySet().removeIf(id -> world.getEntity(id) == null);
        for (Entity entity : world.entitiesForRendering()) {
            if (!(entity instanceof ScribeEchoEntity echo)) { continue; }
            if (echo.orb()) {
                var trail = TRAILS.computeIfAbsent(echo.getId(), id -> new ArrayDeque<>());
                trail.addFirst(echo.position().add(0, .55, 0));
                if (trail.size() > TRAIL) { trail.removeLast(); }
            } else if (echo.kind() == ScribeEchoEntity.HOLE && player != null) { drag(echo, player); }
        }
    }

    /** Only the client of a player moves them without stopping them, so the hole drags them from here. */
    private static void drag(ScribeEchoEntity hole, LocalPlayer player) {
        if (hole.tickCount < 16 || player.isCreative() || player.isSpectator() || !player.isAlive() || player.isPassenger() || Math.abs(player.getY() - hole.getY()) > 12) { return; }
        Vec3 way = hole.position().subtract(player.position()).multiply(1, 0, 1);
        double far = way.length();
        if (far < .8 || far > ScribeFeats.DRAG) { return; }
        // In the air nothing holds them back, and the same force would carry them much further.
        player.setDeltaMovement(player.getDeltaMovement().add(way.scale(ScribeFeats.drag(hole.state()) * (player.onGround() ? 1 : .3) * (1.25 - far / ScribeFeats.DRAG * .5) / far)));
    }

    static void draw(ScribeEchoEntity echo, ScribeEntity scribe, Vec3 at, float partial) {
        if (echo.orb()) { orb(echo, at, partial); }
        else if (echo.kind() == ScribeEchoEntity.ROOT) { root(echo, scribe, at, partial); }
        else if (echo.kind() == ScribeEchoEntity.STAR) { fallenStar(echo, at, partial); }
        else if (echo.kind() == ScribeEchoEntity.HOLE) { hole(echo, scribe, at, partial); }
    }

    // ---------- brushes ----------

    private static int shaded(int color, Vec3 normal) { return blend(0x0A0810, color, .48 + .52 * Math.max(0, normal.dot(SUN)) + .1 * normal.y); }

    /** A round branch between two points. */
    private static void limb(Vec3 a, Vec3 b, double from, double to, int low, int high) {
        Vec3 axis = b.subtract(a).normalize(), u = perpendicular(axis), v = axis.cross(u);
        for (int i = 0; i < 6; i++) {
            double p = TURN * i / 6, q = TURN * (i + 1) / 6;
            Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, (p + q) / 2);
            if (out.dot(eye.subtract(a)) < -.2) { continue; }
            solid.coloredQuad(ArcaneMesh.radial(a, u, v, from, p), ArcaneMesh.radial(a, u, v, from, q), ArcaneMesh.radial(b, u, v, to, q), ArcaneMesh.radial(b, u, v, to, p),
                    shaded(low, out), shaded(low, out), shaded(high, out), shaded(high, out), 1);
        }
    }

    private static void ball(Vec3 at, double radius, int rows, double spin, java.util.function.ToIntFunction<Vec3> tone, float alpha, ArcaneMesh mesh) {
        int sides = rows * 2;
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < sides; k++) {
                Vec3[] p = new Vec3[4];
                Vec3 out = Vec3.ZERO;
                for (int i = 0; i < 4; i++) {
                    double high = Math.PI * (row + (i > 1 ? 1 : 0)) / rows - Math.PI / 2, turn = TURN * (k + (i == 1 || i == 2 ? 1 : 0)) / sides + spin;
                    Vec3 way = new Vec3(Math.cos(high) * Math.cos(turn), Math.sin(high), Math.cos(high) * Math.sin(turn));
                    p[i] = at.add(way.scale(radius));
                    out = out.add(way);
                }
                if (out.dot(eye.subtract(p[0])) > 0) { mesh.quad(p[0], p[1], p[2], p[3], tone.applyAsInt(out.normalize()), alpha); }
            }
        }
    }

    // ---------- the ball that goes and comes back ----------

    private static void orb(ScribeEchoEntity echo, Vec3 feet, float partial) {
        int element = echo.kind() - ScribeEchoEntity.ORB, seed = echo.getId() * 13;
        Ink c = INKS[element];
        boolean held = echo.state() == ScribeEchoEntity.HELD, back = echo.state() == ScribeEchoEntity.LEAVING;
        double age = echo.tickCount + partial, born = held ? ease(Math.min(1, age / 12)) : 1, beat = .5 + .5 * Math.sin(age * .9), radius = .52 * born;
        Vec3 at = feet.add(0, .55, 0), look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u);
        int edge = back ? GOLD : c.main(), core = back ? WHITE : c.light();
        // Next to somebody's eyes so much light would hide the ball itself.
        float calm = (float) Math.clamp((at.distanceTo(eye) - 1) / 4, .12, 1);
        light.glowDisc(at, u, v, radius * 4.4, edge, .75F * calm);
        var trail = TRAILS.get(echo.getId());
        if (trail != null && !held) {
            Vec3 before = at;
            int i = 0;
            for (Vec3 step : trail) {
                if (i > 0) {
                    double k = 1 - i / (double) TRAIL;
                    Vec3 way = before.subtract(step), side = way.cross(look);
                    if (side.lengthSqr() > 1.0E-6) {
                        Vec3 wide = side.normalize().scale(radius * 1.15 * k), next = side.normalize().scale(radius * 1.15 * Math.max(0, k - 1.0 / TRAIL));
                        ink.quad(before.subtract(wide), before.add(wide), step.add(next), step.subtract(next), c.dark(), (float) (.55 * k * calm));
                        ink.quad(before.subtract(wide.scale(.7)), before.add(wide.scale(.7)), step.add(next.scale(.7)), step.subtract(next.scale(.7)), edge, (float) (.85 * k * calm));
                        light.quad(before.subtract(wide.scale(.35)), before.add(wide.scale(.35)), step.add(next.scale(.35)), step.subtract(next.scale(.35)), core, (float) k * calm);
                    }
                    if (element == 0) { tongue(step, UP.add(way.scale(-.6)), 1.1 * k, .6 * k, seed + i * 7, age, c.dark(), c.main(), c.light(), (float) (.8 * k)); }
                    else if (element == 1) { ink.ring(step, u, v, radius * (1.5 - .8 * k), age * .5 + i, 12, .05, core, (float) (.7 * k)); }
                    else if (i % 2 == 0) { rock(step.add(signed(seed + i) * .3, signed(seed + i * 3) * .3 - .05 * i, signed(seed + i * 5) * .3), .16 * k, age * .3 + i, 0x6A5140, c.main()); }
                }
                before = step;
                i++;
            }
        }
        switch (element) {
            case 0 -> {
                ball(at, radius, 7, age * .2, out -> blend(c.main(), 0xFFE08A, Math.clamp(.5 + .5 * Math.sin(out.x * 7 + age * .6) * Math.cos(out.y * 6 - age * .5), 0, 1)), 1, ink);
                for (int i = 0; i < 7; i++) { Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, TURN * i / 7 + age * .06); tongue(at.add(out.scale(radius * .6)), out.add(0, .7, 0), .75 * born, .5, seed + i * 5, age, c.dark(), c.main(), c.light(), .9F); }
            }
            case 1 -> {
                ball(at, radius * .8, 7, age * .3, out -> blend(c.main(), WHITE, .5 + .5 * Math.sin(out.y * 9 + Math.atan2(out.z, out.x) * 3 + age * .8)), .8F, ink);
                for (int i = 0; i < 4; i++) { Vec3 tilt = UP.zRot((float) (i * .8 + age * .05)).xRot((float) (age * .07 * (i % 2 == 0 ? 1 : -1))), s = perpendicular(tilt); ink.ring(at, s, tilt.cross(s), radius * (1.15 + .16 * i), age * (.5 - .08 * i), 20, .07, i % 2 == 0 ? WHITE : c.main(), .9F); }
            }
            default -> {
                for (int i = 0; i < 7; i++) { Vec3 off = i == 0 ? Vec3.ZERO : new Vec3(signed(seed + i), signed(seed + i * 3), signed(seed + i * 7)).normalize().scale(radius * .62); rock(at.add(off.yRot((float) (age * .12))), radius * (i == 0 ? .8 : .42), age * .12 + i, 0x7A6048, c.main()); }
                light.glowDisc(at, u, v, radius * 2, c.main(), .5F);
            }
        }
        // A page of hers is wrapped around it, whatever it is made of.
        for (int i = 0; i < 3; i++) {
            Vec3 tilt = UP.zRot((float) (.5 + i * 1.05)).yRot((float) (age * .09)), s = perpendicular(tilt), t = tilt.cross(s);
            ink.ring(at, s, t, radius * 1.55, age * .16 * (i % 2 == 0 ? 1 : -1), 26, .09, INK, .6F * (float) born);
            ink.ring(at, s, t, radius * 1.55, age * .16 * (i % 2 == 0 ? 1 : -1), 26, .045, core, (float) born);
        }
        if (held) {                                             // It gathers the light around it.
            for (int i = 0; i < 14; i++) { double k = (age * .07 + noise(seed + i)) % 1, turn = noise(seed + i * 3) * TURN + k * 2; Vec3 p = ArcaneMesh.radial(at, u, v, .4 + 2.2 * (1 - k), turn), q = ArcaneMesh.radial(at, u, v, .7 + 2.4 * (1 - k), turn - .12); streak(p, q, .1, c.light(), c.main(), (float) Math.sin(Math.PI * k)); }
            return;
        }
        star(at, radius * (1.9 + .5 * beat) * (.45 + .55 * calm), age * 2, core, .7F * calm);
        // Within reach of an arm two rings close on it: that is when it has to be struck.
        double far = at.distanceTo(eye);
        if (!back && far < 7) {
            float near = (float) Math.clamp((7 - far) / 2.5, 0, 1);
            double close = radius * (1.7 + 2.6 * Math.clamp((far - 3) / 4, 0, 1));
            int tone = far < 3.6 ? 0xB8FF7A : WHITE;
            ink.ring(at, u, v, close, 0, 30, .1, INK, .6F * near);
            ink.ring(at, u, v, close, 0, 30, .06, tone, near);
            for (int i = 0; i < 4; i++) { double a = TURN * i / 4 + .785; ink.line(ArcaneMesh.radial(at, u, v, close, a), ArcaneMesh.radial(at, u, v, close + .32, a), look, .09, tone, near); }
        }
    }

    // ---------- the dome, its roots and the lightning ----------

    private static Vec3 stem(Vec3 foot, int strand, double k, double age, double tall, double lean, int seed) {
        double turn = TURN * strand / 4 + k * 4.2 + .05 * Math.sin(age * .1 + strand), wide = .62 * Math.pow(1 - k, .8) + .12 + .22 * Math.sin(Math.PI * k);
        return foot.add(Math.cos(turn) * wide + lean * k * k, -.15 + tall * k, Math.sin(turn) * wide + lean * .6 * k * k * signed(seed));
    }

    private static void root(ScribeEchoEntity echo, ScribeEntity scribe, Vec3 foot, float partial) {
        int state = echo.state(), seed = echo.getId() * 17;
        boolean dead = state >= ScribeFeats.CHARRED;
        double age = echo.tickCount + partial, since = echo.since(partial), grown = ease(Math.min(1, age / 14)), hit = state > 0 ? Math.max(0, 1 - since / 10) : 0;
        double tall = 3.1 * grown * (dead ? 1 - .35 * smooth(Math.min(1, since / 12)) : 1), lean = (dead ? .9 * smooth(Math.min(1, since / 14)) : 0) + hit * .25 * Math.sin(since * 2.4);
        float burnt = state == 0 ? 0 : dead ? 1 : .55F;
        for (int strand = 0; strand < 4; strand++) {
            Vec3 before = stem(foot, strand, 0, age, tall, lean, seed);
            for (int i = 1; i <= 9; i++) {
                double k = i / 9.0, was = (i - 1) / 9.0;
                Vec3 next = stem(foot, strand, k, age, tall, lean, seed);
                boolean black = noise(seed + strand * 31 + i) < burnt;
                int low = black ? CHAR : blend(0x2E3A16, BARK, was), high = black ? CHAR : blend(BARK, BARK_LIGHT, k);
                limb(before, next, .21 * (1 - was * .72), .21 * (1 - k * .72), low, high);
                Vec3 out = next.subtract(foot.add(lean * k * k, next.y - foot.y, 0)).normalize();
                if (i % 2 == strand % 2 && i < 9 && !(dead && i > 6)) { limb(next, next.add(out.scale(.34)).add(0, .16, 0), .065, .004, black ? CHAR : BARK_LIGHT, black ? 0x3A2A24 : HORN); }
                if (black) { float glow = (float) (.35 + .35 * Math.sin(age * .2 + i * 2 + strand) + hit); light.cross(before, next, .09, EMBER, Math.min(1, glow)); }
                before = next;
            }
            // Roots that hold on to the floor.
            double turn = TURN * strand / 4 + .6;
            Vec3 a = foot.add(Math.cos(turn) * .45, .22, Math.sin(turn) * .45), b = foot.add(Math.cos(turn + .25) * 1.15 * grown, .1, Math.sin(turn + .25) * 1.15 * grown), d = foot.add(Math.cos(turn + .1) * 1.8 * grown, -.06, Math.sin(turn + .1) * 1.8 * grown);
            limb(a, b, .17, .11, dead ? CHAR : BARK, dead ? CHAR : BARK);
            limb(b, d, .11, .02, dead ? CHAR : BARK, dead ? CHAR : 0x2E3A16);
        }
        Vec3 top = foot.add(lean, tall + .1, lean * .6 * signed(seed));
        ink.glowDisc(foot.add(0, LIFT, 0), EAST, SOUTH, 2, INK, .55F);
        if (hit > 0) { VolumeMesh.arc(ink, top.add(0, .4, 0), foot.add(.6, .1, .2), seed + (int) since, .07, 0xF0203C, 0xFFE0E4, (float) hit); light.glowDisc(top, view(top), UP, 3, 0xFF5A6A, (float) hit); }
        if (dead) {
            for (int i = 0; i < 6; i++) { double k = (age * .018 + noise(seed + i)) % 1; puff(top.add(signed(seed + i * 3) * .3 + k * .5, k * 2.6, signed(seed + i * 5) * .3), .3 + .5 * k, 0x2A2224, .5F * (float) Math.sin(Math.PI * k)); }
            return;
        }
        // A flower full of water, which goes from there to the dome.
        Ink sea = INKS[Guardian.NEREA.ordinal()];
        for (int i = 0; i < 6; i++) {
            double turn = TURN * i / 6 + age * .01;
            Vec3 out = new Vec3(Math.cos(turn), .75 + .12 * Math.sin(age * .12), Math.sin(turn)).normalize(), side = new Vec3(-Math.sin(turn), 0, Math.cos(turn)).scale(.19 * grown), tip = top.add(out.scale(.72 * grown)), belly = top.add(out.scale(.36 * grown));
            solid.quad(top, belly.add(side), tip, belly.subtract(side), i % 2 == 0 ? 0xF58AC4 : 0xD85AA0, 1);
        }
        ball(top.add(0, .3, 0), .24 * grown, 5, age * .1, out -> out.y > .4 ? FOAM : blend(SEA, SHALLOW, .5 + .5 * out.x), .95F, ink);
        light.glowDisc(top.add(0, .3, 0), view(top), UP, 1.1, sea.main(), .5F);
        if (age < 12) { return; }
        Vec3 from = top.add(0, .35, 0), centre = scribe.getPosition(partial), way = from.subtract(centre).multiply(1, 0, 1).normalize(), to = centre.add(way.scale(ScribeFeats.DOME * .72)).add(0, ScribeFeats.DOME * .68, 0);
        int steps = 18;
        double reach = Math.min(1, (age - 12) / 12);
        Vec3 before = from;
        for (int i = 1; i <= steps * reach; i++) {
            double k = i / (double) steps, flow = .5 + .5 * Math.sin(k * 14 - age * .7);
            Vec3 next = from.lerp(to, k).add(0, 1.5 * Math.sin(Math.PI * k) + .06 * Math.sin(k * 9 - age * .5), 0);
            ink.cross(before, next, .2 + .08 * flow, DEEP, .75F);
            ink.cross(before, next, .12 + .07 * flow, flow > .7 ? FOAM : SHALLOW, .9F);
            before = next;
        }
        for (int i = 0; i < 7; i++) { double k = (age * .035 + i / 7.0) % 1; if (k < reach) { Vec3 p = from.lerp(to, k).add(0, 1.5 * Math.sin(Math.PI * k), 0); dot(p.add(signed(i) * .2, signed(i + 3) * .2, signed(i + 7) * .2), .07, FOAM, .9F); } }
    }

    private static void puff(Vec3 at, double size, int color, float alpha) { ink.glowDisc(at, view(at), UP, size, color, alpha); }

    /** The water that covers her. With fewer roots there is less of it. */
    static void dome(ScribeEntity scribe, Vec3 feet, float partial) {
        int living = 0, all = 0;
        double struck = 99;
        for (Entity entity : world.entitiesForRendering()) {
            if (!(entity instanceof ScribeEchoEntity echo) || echo.kind() != ScribeEchoEntity.ROOT || echo.owner() != scribe) { continue; }
            all++;
            if (echo.state() < ScribeFeats.CHARRED) { living++; }
            if (echo.state() > 0) { struck = Math.min(struck, echo.since(partial)); }
        }
        double age = scribe.tickCount + partial, open = ease(Math.min(1, scribe.actAge(partial) / 22)), radius = ScribeFeats.DOME * open, shake = struck < 14 ? (1 - struck / 14) * .22 : 0;
        float full = all == 0 ? 1 : .45F + .55F * living / ScribeFeats.ROOTS;
        int rows = 12, sides = 34;
        for (int row = 0; row < rows; row++) {
            for (int k = 0; k < sides; k++) {
                Vec3[] p = new Vec3[4];
                for (int i = 0; i < 4; i++) {
                    double high = Math.PI / 2 * (row + (i > 1 ? 1 : 0)) / rows, turn = TURN * (k + (i == 1 || i == 2 ? 1 : 0)) / sides;
                    double wave = 1 + .025 * Math.sin(turn * 5 + high * 7 - age * .25) + shake * Math.sin(turn * 7 + age * 1.9) * Math.cos(high * 5 + age);
                    p[i] = feet.add(Math.cos(high) * Math.cos(turn) * radius * wave, Math.sin(high) * radius * 1.08 * wave, Math.cos(high) * Math.sin(turn) * radius * wave);
                }
                boolean far = p[0].add(p[2]).scale(.5).subtract(feet).dot(eye.subtract(p[0])) < 0;
                int[] tone = new int[4];
                float[] deep = new float[4];
                for (int i = 0; i < 4; i++) {
                    double line = row + (i > 1 ? 1 : 0), turn = TURN * (k + (i == 1 || i == 2 ? 1 : 0)) / sides, swirl = .5 + .5 * Math.sin(turn * 4 + line * .8 - age * .2) * Math.cos(turn * 3 - line * .5 + age * .11);
                    double foam = Math.clamp((swirl - .72) * 3.2, 0, 1);
                    tone[i] = blend(blend(line < 2 ? DEEP : SEA, SHALLOW, swirl), FOAM, foam);
                    deep[i] = (float) ((.38 + .16 * (1 - line / rows) + .3 * foam) * full * (far ? .6 : 1) * open);
                }
                ink.shaded(p[0], tone[0], deep[0], p[1], tone[1], deep[1], p[2], tone[2], deep[2], p[3], tone[3], deep[3]);
            }
        }
        for (int i = 0; i < 40; i++) {                          // It is fed from above and breaks against the floor.
            double turn = TURN * i / 40 + age * .012, tall = (.35 + .35 * noise(i * 3 + (int) (age / 3))) * open;
            Vec3 a = feet.add(Math.cos(turn) * radius * 1.03, .03, Math.sin(turn) * radius * 1.03), b = feet.add(Math.cos(turn + TURN / 40) * radius * 1.03, .03, Math.sin(turn + TURN / 40) * radius * 1.03), out = new Vec3(Math.cos(turn), 0, Math.sin(turn)).scale(.35);
            ink.shaded(a, FOAM, .85F * full, b, FOAM, .85F * full, b.add(out).add(0, tall, 0), SHALLOW, 0, a.add(out).add(0, tall, 0), SHALLOW, 0);
        }
        Vec3 crown = feet.add(0, radius * 1.1, 0);
        ink.ring(crown, EAST, SOUTH, .5 + .1 * Math.sin(age * .2), age * .1, 20, .1, FOAM, .8F * full);
        light.glowDisc(feet.add(0, 1.6, 0), view(feet.add(0, 1.6, 0)), UP, radius * 1.5, SHALLOW, .28F * full);
    }

    /** The mark of her lightning, over somebody's head and around their feet until it stops following them. */
    static void track(Mark mark, double age, double full, float partial) {
        Entity foe = world.getEntity((int) Math.round(mark.cue.end().x));
        if (foe == null || full >= 1) { return; }
        Vec3 feet = foe.getPosition(partial), high = feet.add(0, 5.2, 0);
        double radius = mark.cue.radius() * (1.5 - .5 * smooth(Math.min(1, full * 1.3)));
        float open = (float) Math.min(1, age / 4);
        int tone = blend(mark.ink.main(), WHITE, .5 + .5 * Math.sin(age * (.5 + full)));
        for (int i = 0; i < 36; i++) {
            if (i % 3 == 2) { continue; }
            double a = TURN * i / 36 + age * .07, b = TURN * (i + 1) / 36 + age * .07;
            Vec3 p = mark.lay(feet.add(Math.cos(a) * radius, 0, Math.sin(a) * radius), LIFT + .02), q = mark.lay(feet.add(Math.cos(b) * radius, 0, Math.sin(b) * radius), LIFT + .02);
            ink.line(p, q, UP, .22, INK, .6F * open);
            ink.line(p, q, UP, .12, tone, open);
        }
        for (int i = 0; i < 4; i++) {
            double a = TURN * i / 4 - age * .05;
            Vec3 tip = feet.add(Math.cos(a) * radius * .62, 0, Math.sin(a) * radius * .62), back = feet.add(Math.cos(a) * radius * .95, 0, Math.sin(a) * radius * .95), side = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(.28);
            ink.quad(mark.lay(tip, LIFT + .02), mark.lay(back.add(side), LIFT + .02), mark.lay(back, LIFT + .02), mark.lay(back.subtract(side), LIFT + .02), tone, open);
        }
        for (int i = 0; i < 9; i++) { double turn = noise(mark.seed + i) * TURN + age * .03; puff(high.add(Math.cos(turn) * 1.1, signed(mark.seed + i * 3) * .25, Math.sin(turn) * 1.1), .8 + .3 * noise(mark.seed + i * 5), i % 3 == 0 ? 0x3A1420 : 0x160A14, .75F * open); }
        for (int i = 0; i < 3; i++) {
            int flicker = mark.seed + (int) (age / 2) * 31 + i * 17;
            if (noise(flicker) > .25 + full * .7) { continue; }
            double a = noise(flicker + 1) * TURN;
            VolumeMesh.arc(ink, high.add(Math.cos(a) * .7, 0, Math.sin(a) * .7), high.add(Math.cos(a + 1) * 1.1, -1 - 1.6 * full, Math.sin(a + 1) * 1.1), flicker, .05, mark.ink.main(), mark.ink.light(), .95F);
        }
    }

    // ---------- the stars and the hole ----------

    private static void fallenStar(ScribeEchoEntity echo, Vec3 feet, float partial) {
        double age = echo.tickCount + partial, since = echo.since(partial);
        int state = echo.state(), seed = echo.getId() * 7;
        if (state == ScribeEchoEntity.LOOSE && age < 12) {       // It is still falling.
            double left = 12 - age;
            Vec3 head = feet.add(left * .5, .7 + left * 1.5, left * .35);
            streak(head, head.add(1.6, 4.6, 1.1), .6, WHITE, STAR, 1);
            star(head, 1.1, age * 3, STAR, 1);
            ink.ring(feet.add(0, LIFT + .01, 0), EAST, SOUTH, .4 + left * .14, age * .2, 24, .09, STAR, (float) (age / 12));
            return;
        }
        boolean loose = state == ScribeEchoEntity.LOOSE;
        double beat = .5 + .5 * Math.sin(age * .25 + seed), size = state == ScribeEchoEntity.SWALLOWED ? .7 * (1 - since / 14) : loose ? .8 : .58;
        Vec3 at = feet.add(0, loose ? 1 + .14 * Math.sin(age * .11) : .15, 0), look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u);
        // Right in front of somebody's eyes it would hide everything else.
        float calm = (float) Math.clamp((at.distanceTo(eye) - 1) / 4, .12, 1);
        size *= .6 + .4 * calm;
        light.glowDisc(at, u, v, size * 3.6, 0xFFC85A, .65F * calm);
        ink.glowDisc(at, u, v, size * 1.3, 0xFFB43A, .75F * calm);
        star(at, size * (1.45 + .25 * beat), age, STAR, .25F + .75F * calm);
        star(at, size * (.95 + .2 * (1 - beat)), age + 26, WHITE, .25F + .75F * calm);
        for (int i = 0; i < 2; i++) { Vec3 tilt = UP.zRot((float) (.6 - 1.2 * i)).yRot((float) (age * .04)), s = perpendicular(tilt); ink.ring(at, s, tilt.cross(s), size * 1.5, age * .1, 24, .05, i == 0 ? STAR : 0xB9A4FF, .9F); }
        for (int i = 0; i < 8; i++) { double k = (age * .03 + noise(seed + i)) % 1, turn = noise(seed + i * 3) * TURN; dot(at.add(Math.cos(turn) * (.3 + k), 1.2 * k - .3, Math.sin(turn) * (.3 + k)), .05 * (1.2 - k), i % 2 == 0 ? STAR : 0xB9A4FF, (float) Math.sin(Math.PI * k)); }
        if (state == ScribeEchoEntity.SWALLOWED) { streak(at, feet.add(0, -1.6, 0), .5, WHITE, STAR, .9F); return; }
        if (!loose) { return; }
        // It can be seen from anywhere in the hall.
        streak(feet.add(0, .1, 0), feet.add(0, 9, 0), .55, STAR, 0xFFB43A, .55F * calm);
        Vec3 floor = feet.add(0, LIFT + .01, 0);
        ink.glowDisc(floor, EAST, SOUTH, 1.9, 0xFFB43A, .45F);
        ink.ring(floor.add(0, .01, 0), EAST, SOUTH, 1.5, age * .03, 5, .09, STAR, .95F);
        ink.ring(floor.add(0, .012, 0), EAST, SOUTH, 1.5, -age * .03, 5, .05, WHITE, .8F);
    }

    private static void hole(ScribeEchoEntity echo, ScribeEntity scribe, Vec3 at, float partial) {
        int fed = echo.state();
        double age = echo.tickCount + partial, since = echo.since(partial), born = ease(Math.min(1, age / 18)), gulp = fed > 0 && since < 12 ? Math.sin(Math.PI * since / 12) : 0;
        double part = Math.clamp(age / (ScribeFeats.CLOSES - 16), 0, 1), radius = (1.15 + .1 * fed + .03 * Math.sin(age * .3)) * born * (1 + .22 * gulp) * (1 + 1.1 * Math.clamp((age - ScribeFeats.CLOSES + 12) / 34, 0, 1));
        Ink c = INKS[Guardian.MAGNA.ordinal()];
        Vec3 look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u);
        for (int i = 0; i < 36; i++) {                          // Its light stays around it: nothing comes out of the middle.
            double a = TURN * i / 36, b = TURN * (i + 1) / 36;
            light.shaded(ArcaneMesh.radial(at, u, v, radius * 1.08, a), c.main(), .6F, ArcaneMesh.radial(at, u, v, radius * 1.08, b), c.main(), .6F, ArcaneMesh.radial(at, u, v, radius * 3.4, b), c.main(), 0, ArcaneMesh.radial(at, u, v, radius * 3.4, a), c.main(), 0);
        }
        // The disc of what it has torn apart: dark and bright bands that turn faster the closer they are.
        Vec3 axis = new Vec3(.34, .9, .22).normalize(), e = perpendicular(axis), f = axis.cross(e);
        int lanes = 7, sides = 48;
        for (int lane = 0; lane < lanes; lane++) {
            double near = radius * (1.25 + lane * .27), far = near + radius * .27, pace = age * (.20 - lane * .018);
            for (int k = 0; k < sides; k++) {
                double a = TURN * k / sides, b = TURN * (k + 1) / sides, swirl = .5 + .5 * Math.sin((a - pace) * 3 + lane * 1.1), grain = .5 + .5 * Math.sin((a - pace) * 11 + lane * 2.3);
                int tone = blend(blend(0x3A1250, c.main(), swirl), lane < 3 ? STAR : c.light(), swirl * grain * (lane < 3 ? .85 : .45));
                float alpha = (float) ((.9 - lane * .1) * (.35 + .65 * swirl) * born);
                ink.quad(ArcaneMesh.radial(at, e, f, near, a), ArcaneMesh.radial(at, e, f, near, b), ArcaneMesh.radial(at, e, f, far, b), ArcaneMesh.radial(at, e, f, far, a), tone, alpha);
            }
        }
        for (int i = 0; i < 28; i++) { ink.quad(at, ArcaneMesh.radial(at, u, v, radius, TURN * i / 28), ArcaneMesh.radial(at, u, v, radius, TURN * (i + .5) / 28), ArcaneMesh.radial(at, u, v, radius, TURN * (i + 1) / 28), 0x020106, 1); }
        ink.ring(at, u, v, radius * 1.05, age * .05, 44, .1, STAR, (float) born);
        ink.ring(at, u, v, radius * 1.16, -age * .04, 44, .05, c.light(), .8F * (float) born);
        // The half of the disc that passes in front of it.
        for (int lane = 0; lane < 3; lane++) {
            double near = radius * (1.25 + lane * .27), far = near + radius * .27, pace = age * (.20 - lane * .018);
            for (int k = 0; k < sides; k++) {
                double a = TURN * k / sides, b = TURN * (k + 1) / sides, swirl = .5 + .5 * Math.sin((a - pace) * 3 + lane * 1.1);
                Vec3 p = ArcaneMesh.radial(at, e, f, near, a);
                if (p.subtract(at).dot(look) < 0) { continue; }
                ink.quad(p, ArcaneMesh.radial(at, e, f, near, b), ArcaneMesh.radial(at, e, f, far, b), ArcaneMesh.radial(at, e, f, far, a), blend(c.main(), STAR, swirl), (float) ((.55 + .4 * swirl) * born));
            }
        }
        for (int i = 0; i < fed; i++) {                         // What it has eaten tears it from inside.
            double first = TURN * i / ScribeFeats.MEALS + .4;
            Vec3 before = ArcaneMesh.radial(at, u, v, .1, first);
            for (int step = 1; step <= 6; step++) { Vec3 next = ArcaneMesh.radial(at, u, v, radius * step / 6, first + signed(echo.getId() + i * 13 + step) * .5 / step).add(look.scale(.03)); ink.line(before, next, look, .15 - .015 * step, STAR, 1); ink.line(before, next, look, .07, WHITE, 1); before = next; }
            double turn = first + age * .05;
            star(at.add(Math.cos(turn) * radius * 2.9, .5 * Math.sin(turn * 2), Math.sin(turn) * radius * 2.9), .5, age + i * 9, STAR, 1);
        }
        for (int i = 0; i < 46; i++) {                          // Dust, pages and stones go up to it.
            double k = (age * (.012 + .008 * noise(i)) + noise(i * 7)) % 1, turn = noise(i * 3) * TURN + k * k * 5, far = (1 - k) * (5 + 7 * noise(i * 5)) + radius * .8;
            Vec3 floor = new Vec3(at.x, scribe.getY() + .1, at.z), p = new Vec3(at.x + Math.cos(turn) * far, Mth.lerp(k * k * (3 - 2 * k), floor.y, at.y), at.z + Math.sin(turn) * far);
            float alpha = (float) (Math.sin(Math.PI * Math.min(1, k * 1.05)) * born);
            if (i % 5 == 0) { rock(p, .16 * (1.1 - k), age * .1 + i, 0x5A4A58, c.main()); } else { double back = turn - .14 - k * .1; streak(p, new Vec3(at.x + Math.cos(back) * (far + .7), p.y - .5 * k, at.z + Math.sin(back) * (far + .7)), .1, i % 3 == 0 ? STAR : c.light(), c.main(), .9F * alpha); }
        }
        mouth(at, scribe.getY(), age, part, born, c);
    }

    /** The place where the stars have to be brought, with the time that is left around it. */
    private static void mouth(Vec3 at, double y, double age, double part, double born, Ink c) {
        Vec3 floor = new Vec3(at.x, y + LIFT + .03, at.z);
        double reach = ScribeFeats.MOUTH;
        int tone = part > .8 ? blend(0xFF5A6A, WHITE, .5 + .5 * Math.sin(age * .8)) : STAR;
        ink.glowDisc(floor, EAST, SOUTH, reach * 1.25, INK, .8F * (float) born);
        for (int i = 0; i < 60; i++) {
            double a = -Math.PI / 2 + TURN * i / 60, b = a + TURN / 60 * .86;
            boolean left = i / 60.0 >= part;
            Vec3 p = ArcaneMesh.radial(floor, EAST, SOUTH, reach, a), q = ArcaneMesh.radial(floor, EAST, SOUTH, reach, b);
            ink.line(p, q, UP, .3, INK, .7F * (float) born);
            ink.line(p.add(0, .01, 0), q.add(0, .01, 0), UP, left ? .18 : .07, left ? tone : c.dark(), (float) born);
        }
        for (int i = 0; i < 24; i++) {
            double k = (age * .03 + (i % 3) / 3.0) % 1, a = TURN * (i / 3) / 8 + k * .7, far = reach * (1 - k * .8);
            Vec3 tip = ArcaneMesh.radial(floor, EAST, SOUTH, far, a), side = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(.26), back = ArcaneMesh.radial(floor, EAST, SOUTH, far + .34, a);
            ink.line(back.add(side), tip, UP, .09, c.light(), (float) (Math.sin(Math.PI * k) * born));
            ink.line(back.subtract(side), tip, UP, .09, c.light(), (float) (Math.sin(Math.PI * k) * born));
        }
        for (int i = 0; i < 3; i++) { ink.ring(floor.add(0, (at.y - floor.y) * (.2 + .25 * i), 0), EAST, SOUTH, .75 - .12 * i, age * .2, 20, .05, c.main(), .5F * (float) born); }
    }

    /** In the dark what gives her away is the light on her sword and her eyes. */
    static void lurking(ScribeEntity scribe, Vec3 feet, float partial) {
        double age = scribe.actAge(partial);
        Vec3[] eyes = ScribeSword.eyes(scribe);
        float beat = (float) (.75 + .25 * Math.sin(scribe.tickCount * .5));
        light.glowDisc(feet.add(0, 1.3, 0), view(feet), UP, 2.6, 0x8FA8EE, .5F * beat);
        if (eyes != null) { for (Vec3 each : eyes) { star(eye.add(each), .2, 0, 0xF6F9FF, beat); } }
        if (scribe.pose() == com.arcanegrimoires.duel.ScribeMoves.Pose.LURK && age < 12) { star(feet.add(0, 1.5, 0), 2.2 * Math.sin(Math.PI * age / 12), age * 2, WHITE, 1); }
    }
}
