package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.MalakorRenderer;
import com.arcanegrimoires.client.vfx.DuelView.Ink;
import com.arcanegrimoires.duel.Guardian;
import com.arcanegrimoires.duel.ScribeClash;
import com.arcanegrimoires.duel.ScribeEchoEntity;
import com.arcanegrimoires.duel.ScribeEntity;
import com.arcanegrimoires.duel.ScribeFeats;
import com.arcanegrimoires.duel.ScribeMoves;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AshFire.*;
import static com.arcanegrimoires.client.vfx.DuelView.*;
import static com.arcanegrimoires.client.vfx.VolumeMesh.blend;

/** Her clashes as whoever is in them sees them: the camera that puts both of them in the picture, and what there is between them. */
public final class ScribeClashView {
    private static final int INK = 0x0B0414, GOLD = 0xFFD98A, STAR = 0xFFE9A8, FOAM = 0xF2FCFF, SEA = 0x1272B8, DEEP = 0x0A3F78, SHALLOW = 0x2C9AD8, MINT = 0x69FFBE, RED = 0xFF4A56;
    private static final int BARK = 0x4A5A26, BARK_LIGHT = 0x86A83C, CHAR = 0x1C1614, HORN = 0xD8D08A, STONE = 0x6A5A66, PALE = 0x9A8088;
    private static final Vec3 SUN = new Vec3(.38, .82, .43).normalize();
    /** The camera comes in and goes out in this many ticks. */
    private static final int COMES = 5, GOES = 9;

    private ScribeClashView() {}

    /** What the client remembers of each clash: who poses in it, and where the beams meet. */
    private static final class Scene {
        AbstractClientPlayer actor;
        SpellPose pose;
        double balance, before, goal;
        int pulse = -100, hurt = -100;
    }

    private static final Map<Integer, Scene> SCENES = new HashMap<>();
    private static ScribeEchoEntity mine;
    private static float weight, weightBefore;
    private static double side = 1;
    private static Vec3 lens, focus;

    static void forget() {
        SCENES.clear();
        mine = null;
        weight = weightBefore = 0;
    }

    /** Whether one of her clashes is holding them. */
    public static boolean held(Entity player) { return mine != null && !mine.isRemoved() && player != null && mine.mate() == player; }
    public static boolean filming() { return weight > .35F; }
    /** The kind of clash that the player is in, or -1. */
    static int kind() { return mine == null || mine.isRemoved() ? -1 : mine.kind(); }

    static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        ScribeEchoEntity found = null;
        for (Entity entity : world.entitiesForRendering()) {
            if (!(entity instanceof ScribeEchoEntity echo) || !echo.clash()) { continue; }
            var scene = SCENES.computeIfAbsent(echo.getId(), id -> new Scene());
            if (player != null && echo.mate() == player) { found = echo; }
            if (scene.actor == null && echo.mate() instanceof AbstractClientPlayer actor) {
                scene.actor = actor;
                scene.pose = SpellPose.clash(echo.kind());
                scene.pose.play(actor, 0);
            }
            scene.before = scene.balance;
            if (echo.kind() == ScribeEchoEntity.BEAMS) {
                double goal = echo.state() == ScribeClash.WON ? 1.05 : echo.state() == ScribeClash.LOST ? -1.05 : echo.state() > 0 ? (echo.state() - 1001) / 1000.0 : 0;
                if (goal - scene.goal > .015) { scene.pulse = tick; }
                if (goal - scene.goal < -.03) { scene.hurt = tick; }
                scene.goal = goal;
                scene.balance += (goal - scene.balance) * (echo.state() < 0 ? .3 : .4);
            }
        }
        SCENES.entrySet().removeIf(entry -> {
            if (world.getEntity(entry.getKey()) != null) { return false; }
            var scene = entry.getValue();
            if (scene.actor != null) { scene.pose.end(scene.actor, 7); }
            return true;
        });
        if (found != mine && found != null) {
            if (client.screen instanceof AbstractContainerScreen<?>) { player.closeContainer(); }
            side = room(found, player);
        }
        mine = found;
        weightBefore = weight;
        weight = Mth.clamp(weight + (mine != null ? 1F / COMES : -1F / GOES), 0, 1);
        if (mine == null) { return; }
        player.setPos(mine.position());
        player.setDeltaMovement(Vec3.ZERO);
        var scribe = mine.owner();
        if (scribe == null) { return; }
        Vec3 way = scribe.position().add(0, 1.5, 0).subtract(player.getEyePosition());
        player.setYRot(Mth.rotLerp(.35F, player.getYRot(), (float) Math.toDegrees(Math.atan2(-way.x, way.z))));
        player.setXRot(Mth.lerp(.35F, player.getXRot(), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()))));
        player.setYHeadRot(player.getYRot());
        player.setYBodyRot(Mth.rotLerp(.5F, player.yBodyRot, player.getYRot()));
    }

    // ---------- the camera ----------

    /** On which side there is more room for the camera. */
    private static double room(ScribeEchoEntity echo, LocalPlayer player) {
        var scribe = echo.owner();
        if (scribe == null) { return 1; }
        Vec3 a = echo.position().add(0, 1.4, 0), way = scribe.position().subtract(echo.position()).multiply(1, 0, 1).normalize(), across = way.cross(UP);
        double right = clip(a, a.add(across.scale(7)), player).distanceTo(a), left = clip(a, a.add(across.scale(-7)), player).distanceTo(a);
        return Math.abs(right - left) < .5 ? side : right > left ? 1 : -1;
    }

    private static Vec3 clip(Vec3 from, Vec3 to, Entity viewer) {
        var hit = viewer.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, viewer));
        return from.lerp(hit.getLocation(), .95);
    }

    public static MalakorRenderer.Shot shot(Entity viewer, float partial) {
        if (weight <= 0 && weightBefore <= 0 || viewer != Minecraft.getInstance().player) { return null; }
        if (mine != null && !mine.isRemoved() && mine.owner() != null) { frame(mine, mine.owner(), viewer, partial); }
        return lens == null ? null : new MalakorRenderer.Shot(lens, focus, smooth(Mth.lerp(partial, weightBefore, weight)));
    }

    private static void frame(ScribeEchoEntity echo, ScribeEntity scribe, Entity viewer, float partial) {
        Vec3 a = echo.getPosition(partial), b = scribe.getPosition(partial), off = b.subtract(a).multiply(1, 0, 1), way = off.lengthSqr() < .01 ? SOUTH : off.normalize(), across = way.cross(UP).scale(side);
        double age = echo.tickCount + partial, since = echo.since(partial), far = off.length();
        var scene = SCENES.get(echo.getId());
        switch (echo.kind()) {
            case ScribeEchoEntity.GUARD -> {
                // It comes closer while they push, and opens when the guard breaks.
                double near = 4 - .7 * smooth(Math.min(1, age / 50)), open = echo.state() == ScribeClash.WON || echo.state() == ScribeClash.COUNTERED ? ease(Math.min(1, since / 12)) : 0;
                focus = a.lerp(b, .5).add(0, .85 + .2 * open, 0);
                lens = focus.add(across.scale(near + 2.1 * open)).add(way.scale(-.7 - .8 * open)).add(0, .75 - .7 * open, 0);
            }
            case ScribeEchoEntity.BEAMS -> {
                double lean = scene == null ? 0 : Mth.lerp(partial, scene.before, scene.balance);
                focus = a.lerp(b, .5 + .13 * lean).add(0, .1, 0);
                lens = focus.add(across.scale(far * .5 + 1.9)).add(way.scale(-1.6)).add(0, 1.5, 0);
            }
            case ScribeEchoEntity.BUBBLE -> {
                focus = a.lerp(b, .2).add(across.scale(-.3)).add(0, .45, 0);
                lens = a.add(way.scale(-4.7)).add(across.scale(3.7)).add(0, .7, 0);
            }
            default -> {
                focus = a.add(way.scale(3)).add(0, 3.5, 0);
                lens = a.add(way.scale(-4.7)).add(across.scale(1.9)).add(0, .9, 0);
            }
        }
        // Each blow shakes it.
        double shake = echo.state() < 0 ? Math.max(0, 1 - since / 9) * .22 : echo.kind() == ScribeEchoEntity.BEAMS && echo.state() > 0 ? .035 : echo.kind() == ScribeEchoEntity.GUARD ? .018 : 0;
        int beat = (int) (age * 2);
        lens = lens.add(signed(beat) * shake, signed(beat + 7) * shake, signed(beat + 13) * shake);
        lens = clip(a.add(0, 1.4, 0).lerp(focus, .35), lens, viewer);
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

    private static void ball(Vec3 at, double radius, int rows, double spin, ToIntFunction<Vec3> tone, float alpha, ArcaneMesh mesh) {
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

    private static void puff(Vec3 at, double size, int color, float alpha) { ink.glowDisc(at, view(at), UP, size, color, alpha); }

    static void draw(ScribeEchoEntity echo, ScribeEntity scribe, Vec3 at, float partial) {
        Vec3 her = scribe.getPosition(partial), off = her.subtract(at).multiply(1, 0, 1), way = off.lengthSqr() < .01 ? SOUTH : off.normalize();
        Ink tone = INKS[Math.floorMod(echo.tone(), INKS.length)];
        switch (echo.kind()) {
            case ScribeEchoEntity.GUARD -> guard(echo, at, her, way, tone, partial);
            case ScribeEchoEntity.BEAMS -> beams(echo, scribe, at, her, way, tone, partial);
            case ScribeEchoEntity.BUBBLE -> bubble(echo, scribe, at, her, way, partial);
            default -> instant(echo, scribe, at, her, way, partial);
        }
    }

    /** A seal that stands in the air, as far as it is drawn. */
    private static void ward(Vec3 middle, Vec3 out, double radius, double age, Ink c, double drawn, float alpha) {
        Vec3 u = perpendicular(out), v = out.cross(u);
        ink.glowDisc(middle.subtract(out.scale(.02)), u, v, radius * 1.05, INK, .7F * alpha);
        light.glowDisc(middle, u, v, radius * 1.5, c.main(), .35F * alpha);
        double[] rings = {1, .87, .5};
        for (int ring = 0; ring < 3; ring++) {
            int sides = 40;
            for (int i = 0; i < sides * drawn; i++) {
                double a = TURN * i / sides + age * (ring == 1 ? -.03 : .02), b = a + TURN / sides;
                ink.line(ArcaneMesh.radial(middle, u, v, radius * rings[ring], a), ArcaneMesh.radial(middle, u, v, radius * rings[ring], b), out, ring == 0 ? .075 : .035, ring == 0 ? c.main() : c.light(), alpha);
            }
        }
        for (int i = 0; i < 8 * drawn; i++) {
            double a = TURN * i / 8 - age * .03;
            Vec3 way = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, a);
            ScribeStrokes.glyph(null, middle.add(way.scale(radius * .69)).add(out.scale(.015)), out.cross(way), way, out, radius * .36, i * 5, 1, c.light(), alpha);
        }
        // Two squares inside each other.
        for (int square = 0; square < 2; square++) {
            for (int i = 0; i < 4; i++) { double a = TURN * i / 4 + age * .02 + square * Math.PI / 4; ink.line(ArcaneMesh.radial(middle, u, v, radius * .5, a), ArcaneMesh.radial(middle, u, v, radius * .5, a + Math.PI / 2), out, .025, c.light(), .8F * alpha); }
        }
    }

    // ---------- sword against seal ----------

    private static void guard(ScribeEchoEntity echo, Vec3 at, Vec3 her, Vec3 way, Ink c, float partial) {
        int state = echo.state(), seed = echo.getId() * 31;
        double age = echo.tickCount + partial, since = echo.since(partial);
        Vec3 middle = at.add(way.scale(.72)).add(0, 1.32, 0), u = way.cross(UP), hit = middle.add(way.scale(.1)).add(0, .1, 0);
        if (state >= 0) {
            int right = state & 7, keys = state >> 3 & 7;
            boolean wrong = (state >> 6 & 1) != 0;
            float calm = (float) Math.clamp((middle.distanceTo(eye) - 1) / 2.4, .08, 1);
            double born = ease(Math.min(1, age / 4)), flash = keys > 0 ? Math.max(0, 1 - since / 7) : 0, kick = Math.max(0, 1 - age / 6);
            int edge = wrong && flash > 0 ? RED : right == 4 ? WHITE : c.main();
            ward(middle, way, (.92 + .05 * right + .03 * Math.sin(age * .9)) * born, age * (1 + right * .6), new Ink(c.dark(), edge, c.light()), 1, .35F + .65F * calm);
            for (int i = 0; i < 4; i++) {                       // Each key that is right puts a blade of light on the seal.
                double a = Math.PI / 4 + TURN * i / 4, grown = i < right ? i == right - 1 && !wrong ? ease(Math.min(1, since / 4)) : 1 : .25;
                Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, UP, 1, a), across = way.cross(out), root = middle.add(out.scale(1.02)), tip = middle.add(out.scale(1.02 + .62 * grown)).add(way.scale(.12 * grown));
                int tone = i < right ? GOLD : blend(c.dark(), c.main(), .5);
                ink.quad(root.subtract(out.scale(.12)), root.add(out.scale(.14)).add(across.scale(.16)), tip, root.add(out.scale(.14)).subtract(across.scale(.16)), tone, 1);
                if (i < right) { light.glowDisc(tip, u, UP, .34, GOLD, .8F); star(tip, .26 + .05 * Math.sin(age + i), age + i, WHITE, 1); }
            }
            if (flash > 0) {
                ink.ring(middle.add(way.scale(.05)), u, UP, 1 + 1.3 * (1 - flash), 0, 34, .1 * flash, wrong ? RED : MINT, (float) flash);
                if (wrong) { for (int i = 0; i < 4; i++) { VolumeMesh.arc(ink, hit, ArcaneMesh.radial(middle, u, UP, 1, noise(seed + keys * 7 + i) * TURN), seed + keys * 5 + i, .035, RED, WHITE, (float) flash); } }
            }
            sparks(hit, way, seed, age, 26, 1 + kick, c);
            star(hit, (.5 + .14 * Math.sin(age * 2.3) + .8 * kick) * calm, age * 3, WHITE, calm);
            light.glowDisc(hit, view(hit), UP, .9 + .6 * kick, 0xFFB070, .4F * calm);
            for (int i = 0; i < 2; i++) { double k = (age * .07 + i * .5) % 1; ink.ring(at.add(0, LIFT, 0), EAST, SOUTH, .5 + 2.2 * k, 0, 36, .07 * (1 - k), c.light(), (float) (.7 * (1 - k))); }
            return;
        }
        boolean broken = state == ScribeClash.WON || state == ScribeClash.COUNTERED;
        float fade = (float) Math.clamp(1 - since / 12, 0, 1);
        if (broken) {
            // All of it goes forward, and her guard with it.
            for (int i = 0; i < 3; i++) { double k = ease(Math.min(1, since / (9 + i * 3))); ink.ring(middle.add(way.scale(k * (1.2 + i * .9))), u, UP, .9 + 2.6 * k, 0, 44, .16 * fade, i == 1 ? WHITE : c.main(), fade); }
            for (int i = 0; i < 30; i++) {
                Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, UP, .3 + noise(seed + i), noise(seed + i * 3) * TURN), p = middle.add(out).add(way.scale(since * (.16 + .34 * noise(seed + i * 5)))).add(out.scale(since * .09));
                shard(p, .17 * (1.2 - noise(seed + i * 7)), since * .4 + i, i % 3 == 0 ? GOLD : i % 3 == 1 ? c.light() : c.main(), fade);
            }
            star(hit, 2 * fade, since * 4, WHITE, fade);
            light.glowDisc(hit, view(hit), UP, 2.6 * fade + .5, c.main(), .8F * fade);
            if (state == ScribeClash.COUNTERED) { counter(at, her, way, c, since, seed); }
        } else {
            int tone = state == ScribeClash.SLIPPED ? c.main() : RED;
            for (int i = 0; i < 24; i++) {
                Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, UP, .2 + .9 * noise(seed + i), noise(seed + i * 3) * TURN), p = middle.add(out).subtract(way.scale(since * (state == ScribeClash.SLIPPED ? .03 : .2) * noise(seed + i * 5))).add(out.scale(since * .05)).add(0, -.01 * since * since, 0);
                shard(p, .15, since * .5 + i, i % 2 == 0 ? tone : c.dark(), fade);
            }
            ink.ring(middle, u, UP, 1 + since * .1, 0, 34, .09 * fade, tone, fade);
        }
    }

    private static void shard(Vec3 at, double size, double spin, int color, float alpha) {
        Vec3 look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u), a = ArcaneMesh.radial(Vec3.ZERO, u, v, size, spin), b = ArcaneMesh.radial(Vec3.ZERO, u, v, size * .55, spin + 1.6);
        ink.quad(at.subtract(a), at.add(b), at.add(a), at.subtract(b), color, alpha);
    }

    /** What comes off where two things rub against each other. */
    private static void sparks(Vec3 at, Vec3 way, int seed, double age, int count, double power, Ink c) {
        for (int i = 0; i < count; i++) {
            double life = 7 + 5 * noise(seed + i * 3), clock = age + noise(seed + i) * life, k = clock % life / life;
            int own = seed + i * 17 + (int) (clock / life) * 101;
            Vec3 out = new Vec3(signed(own), signed(own + 1) * .8 + .5, signed(own + 2)).add(way.scale(-.3)).normalize().scale((.1 + .2 * noise(own + 3)) * power);
            Vec3 p = fall(at, out, k * life, .03), before = fall(at, out, Math.max(0, k * life - 1.4), .03);
            streak(p, before, .07 * (1.2 - k), WHITE, i % 3 == 0 ? c.main() : 0xFFA040, (float) (1 - k));
        }
    }

    /** The cut that answers hers, when her guard is open for the last time. */
    private static void counter(Vec3 at, Vec3 her, Vec3 way, Ink c, double since, int seed) {
        Vec3 chest = her.add(0, 1.35, 0), from = at.add(way.scale(.6)).add(0, 1.3, 0);
        double gather = Math.clamp((since - 3) / 10, 0, 1), cut = since - 13;
        if (cut < 0) {
            Vec3 hand = at.add(way.scale(.25)).add(0, 2.05, 0);
            for (int i = 0; i < 18; i++) { double k = (since * .09 + noise(seed + i)) % 1, turn = noise(seed + i * 3) * TURN; Vec3 out = new Vec3(Math.cos(turn), signed(seed + i * 5), Math.sin(turn)); streak(hand.add(out.scale(1.9 * (1 - k))), hand.add(out.scale(2.3 * (1 - k) + .2)), .11, c.light(), c.main(), (float) (gather * Math.sin(Math.PI * k))); }
            star(hand, .3 + 1.1 * gather, since * 3, WHITE, (float) gather);
            light.glowDisc(hand, view(hand), UP, 2.2 * gather, c.main(), .7F * (float) gather);
            return;
        }
        float fade = (float) Math.clamp(1 - (cut - 3) / 12, 0, 1);
        // A half moon that goes through her and leaves a line in the air.
        Vec3 slope = way.cross(UP).scale(.72).add(0, .69, 0).normalize();
        double run = ease(Math.min(1, cut / 5)) * (from.distanceTo(chest) + 5);
        Vec3 nose = from.add(way.scale(run));
        for (int lane = 0; lane < 3; lane++) {
            double reach = 2.6 - lane * .25, thick = .62 - lane * .2;
            int tone = lane == 0 ? c.dark() : lane == 1 ? c.main() : WHITE;
            for (int i = 0; i < 18; i++) {
                double p = -1 + 2.0 * i / 18, q = -1 + 2.0 * (i + 1) / 18;
                Vec3 a = nose.add(slope.scale(p * reach)).subtract(way.scale(p * p * 1.5)), b = nose.add(slope.scale(q * reach)).subtract(way.scale(q * q * 1.5));
                ink.quad(a, b, b.subtract(way.scale(thick * (1 - q * q))), a.subtract(way.scale(thick * (1 - p * p))), tone, fade);
            }
        }
        double open = ease(Math.min(1, cut / 3)), line = 5.2 * open;
        Vec3 look = view(chest);
        for (int i = 0; i < 2; i++) { Vec3 a = chest.subtract(slope.scale(line)), b = chest.add(slope.scale(line)); double wide = (i == 0 ? .34 : .13) * fade; Vec3 s = slope.cross(eye.subtract(chest)).normalize().scale(wide); ink.quad(a, chest.add(s), b, chest.subtract(s), i == 0 ? c.main() : WHITE, fade); }
        light.glowDisc(chest, look, UP, 4.5 * fade, c.light(), .8F * fade);
        star(chest, 3.2 * fade, cut * 2, WHITE, fade);
        for (int i = 0; i < 26; i++) { Vec3 out = new Vec3(signed(seed + i), signed(seed + i * 3) + .3, signed(seed + i * 5)).add(way).normalize().scale(.15 + .35 * noise(seed + i * 7)); Vec3 p = fall(chest, out, cut, .02); streak(p, p.subtract(out.scale(2.4)), .1, WHITE, i % 2 == 0 ? c.main() : GOLD, fade); }
    }

    // ---------- beam against beam ----------

    private static void beams(ScribeEchoEntity echo, ScribeEntity scribe, Vec3 at, Vec3 her, Vec3 way, Ink c, float partial) {
        var scene = SCENES.get(echo.getId());
        int state = echo.state(), seed = echo.getId() * 23;
        double age = echo.tickCount + partial, since = echo.since(partial), lean = scene == null ? 0 : Mth.lerp(partial, scene.before, scene.balance);
        Ink[] hers = {ScribeStrokes.inkOf(scribe, 0), ScribeStrokes.inkOf(scribe, 1), ScribeStrokes.inkOf(scribe, 2)};
        Vec3 palm = at.add(way.scale(.95)).add(0, 1.34, 0), hand = her.subtract(way.scale(1.05)).add(0, 1.62, 0);
        double full = ScribeFeats.FIRES - 8;
        if (state == 0) {                                       // Both of them gather.
            double k = Math.clamp(age / full, 0, 1);
            gather(hand, 1.05 * k, age, seed, hers);
            ward(palm, way, 1.0 * ease(Math.clamp((age - 5) / 10, 0, 1)), age, c, Math.clamp((age - 5) / 12, 0, 1), 1);
            gather(palm.add(way.scale(.25)), .5 * k, age, seed + 5, new Ink[]{c});
            return;
        }
        double power = state == ScribeClash.WON || state == ScribeClash.LOST ? 1 : Math.min(1, since / 4);
        Vec3 meet = palm.lerp(hand, Math.clamp(.5 + lean * .5, .02, .98));
        boolean won = state == ScribeClash.WON, lost = state == ScribeClash.LOST;
        double pulse = scene == null ? 1 : Math.clamp((tick + partial - scene.pulse) / 9.0, 0, 1), hurt = scene == null ? 1 : Math.clamp((tick + partial - scene.hurt) / 9.0, 0, 1);
        if (!won || since < 7) { braid(hand, hand.lerp(meet, power), (.40 - .12 * lean) * (won ? Math.max(0, 1 - since / 7) : 1), age, hers, seed, 1); }
        if (!lost || since < 7) {
            double half = (.36 + .13 * lean) * (lost ? Math.max(0, 1 - since / 7) : 1);
            ward(palm.add(way.scale(.02)), way, .92 + .18 * (1 - pulse), age * 2, hurt < 1 ? new Ink(c.dark(), RED, c.light()) : c, 1, 1);
            jet(palm, palm.lerp(meet, power), half * (1 + .5 * (1 - pulse)), age, c, seed);
            spiral(palm, palm.lerp(meet, power), half * 1.9, age, c);
            if (pulse < 1) {                                    // What each key that is right adds goes along the beam.
                Vec3 p = palm.lerp(meet, pulse);
                Vec3 u = way.cross(UP);
                for (int i = 0; i < 3; i++) { ink.ring(p.subtract(way.scale(i * .3)), u, UP, .55 + .35 * (1 - pulse), age, 26, .11 - .03 * i, i == 0 ? WHITE : MINT, (float) (1 - pulse * .6)); }
                light.glowDisc(p, view(p), UP, 1.4, MINT, .4F);
            }
        }
        if (won || lost) {                                      // One of the two goes through.
            Vec3 victim = won ? hand : palm, axis = won ? way : way.scale(-1);
            double grown = Math.clamp((since - 4) / 5, 0, 1);
            if (grown > 0) {
                Vec3 end = victim.add(axis.scale(7 * grown));
                if (won) { jet(palm, end, .4 + .6 * grown, age, c, seed); spiral(palm, end, 1.1, age, c); } else { braid(hand, end, .4 + .5 * grown, age, hers, seed, 1); }
                star(victim, 2.5, age * 3, WHITE, 1);
                light.glowDisc(victim, view(victim), UP, 4 * grown, won ? c.main() : hers[0].main(), .8F);
            }
            if (since > 7) { return; }
        }
        clash(meet, way, age, seed, power, lean, c, hers);
    }

    /** Light that comes together in somebody's hands. */
    private static void gather(Vec3 at, double size, double age, int seed, Ink[] inks) {
        if (size < .03) { return; }
        for (int i = 0; i < 26; i++) {
            Ink c = inks[i % inks.length];
            double k = (age * .055 + noise(seed + i)) % 1, turn = noise(seed + i * 3) * TURN + k * 3, high = signed(seed + i * 5);
            Vec3 out = new Vec3(Math.cos(turn), high, Math.sin(turn)).scale(size * (.5 + 3 * (1 - k))), back = new Vec3(Math.cos(turn - .25), high, Math.sin(turn - .25)).scale(size * (.9 + 3.3 * (1 - k)));
            streak(at.add(out), at.add(back), .13, c.light(), c.main(), (float) Math.sin(Math.PI * k));
        }
        for (int i = 0; i < inks.length; i++) {
            Ink c = inks[i];
            double turn = TURN * i / inks.length + age * .3;
            Vec3 p = inks.length == 1 ? at : at.add(new Vec3(Math.cos(turn), Math.sin(turn * 1.3), Math.sin(turn)).scale(size * .5));
            ball(p, size * .42, 6, age * .2, out -> blend(c.main(), c.light(), .5 + .5 * Math.sin(out.y * 6 + age * .7)), 1, ink);
            light.glowDisc(p, view(p), UP, size * 1.7, c.main(), .7F);
        }
        star(at, size * (1.3 + .3 * Math.sin(age)), age * 2, WHITE, .9F);
    }

    /** The beam of whoever fights her: of the colour of their grimoire, with the white only in the middle. */
    private static void jet(Vec3 a, Vec3 b, double half, double age, Ink c, int seed) {
        Vec3 way = b.subtract(a);
        double length = way.length();
        if (length < .2 || half < .03) { return; }
        Vec3 axis = way.normalize(), across = axis.cross(eye.subtract(a.lerp(b, .5))).normalize(), up = axis.cross(across);
        int steps = Math.clamp((int) (length * 3), 3, 40);
        double[] wide = {1.55, 1.12, .66, .26};
        int[] tone = {c.dark(), c.main(), blend(c.main(), c.light(), .6), WHITE};
        for (int layer = 0; layer < 4; layer++) {
            for (int i = 0; i < steps; i++) {
                double p = i / (double) steps, q = (i + 1) / (double) steps;
                double low = half * wide[layer] * (1 + .12 * Math.sin(p * length * 2.4 - age * 1.9 + layer)), high = half * wide[layer] * (1 + .12 * Math.sin(q * length * 2.4 - age * 1.9 + layer));
                Vec3 s = a.add(way.scale(p)), e = a.add(way.scale(q));
                ink.quad(s.subtract(across.scale(low)), s.add(across.scale(low)), e.add(across.scale(high)), e.subtract(across.scale(high)), tone[layer], layer == 0 ? .6F : 1);
            }
        }
        Vec3 glow = across.scale(half * 2.6);
        for (int s = -1; s <= 1; s += 2) { light.shaded(a, c.main(), .3F, b, c.main(), .3F, b.add(glow.scale(s)), c.main(), 0, a.add(glow.scale(s)), c.main(), 0); }
        for (int i = 0; i < length * 2; i++) {
            double k = (age * .11 + noise(seed + i)) % 1, turn = noise(seed + i * 3) * TURN;
            Vec3 p = a.add(way.scale(k)).add(ArcaneMesh.radial(Vec3.ZERO, across, up, half * (1.1 + .7 * noise(seed + i * 5)), turn));
            streak(p, p.subtract(axis.scale(.9)), .1, WHITE, c.light(), .9F);
        }
    }

    /** Two threads of light around a beam. */
    private static void spiral(Vec3 a, Vec3 b, double wide, double age, Ink c) {
        Vec3 way = b.subtract(a);
        double length = way.length();
        if (length < .2) { return; }
        Vec3 axis = way.normalize(), u = perpendicular(axis), v = axis.cross(u);
        int steps = Math.clamp((int) (length * 4), 4, 52);
        for (int lane = 0; lane < 2; lane++) {
            Vec3 before = null;
            for (int i = 0; i <= steps; i++) {
                double k = i / (double) steps, turn = k * length * 2.1 - age * 1.5 + lane * Math.PI;
                Vec3 p = a.add(way.scale(k)).add(ArcaneMesh.radial(Vec3.ZERO, u, v, wide * (.75 + .25 * Math.sin(k * 9 - age)), turn));
                if (before != null) { ink.cross(before, p, .06, lane == 0 ? c.light() : c.main(), 1); }
                before = p;
            }
        }
    }

    /** Her three grimoires twisted into a single beam: one burns, one turns and one drags stones along. */
    private static void braid(Vec3 a, Vec3 b, double half, double age, Ink[] inks, int seed, float alpha) {
        Vec3 way = b.subtract(a);
        double length = way.length();
        if (length < .2 || half < .03) { return; }
        Vec3 axis = way.normalize(), u = perpendicular(axis), v = axis.cross(u), across = axis.cross(eye.subtract(a.lerp(b, .5))).normalize();
        double[] wide = {1.35, 1, .34};
        int[] tone = {INK, 0x52128A, 0xD9A8FF};
        for (int i = 0; i < 3; i++) { Vec3 s = across.scale(half * wide[i]); ink.quad(a.subtract(s), a.add(s), b.add(s), b.subtract(s), tone[i], i == 0 ? .45F : .95F); }
        int steps = Math.clamp((int) (length * 4), 4, 56);
        for (int lane = 0; lane < 3; lane++) {
            Ink c = inks[lane];
            Vec3 before = null;
            for (int i = 0; i <= steps; i++) {
                double k = i / (double) steps, turn = k * length * 1.35 - age * .9 + TURN * lane / 3, open = half * (1.25 + .3 * Math.sin(k * 7 - age * .6 + lane));
                Vec3 p = a.add(way.scale(k)).add(ArcaneMesh.radial(Vec3.ZERO, u, v, open, turn));
                if (before != null) { ink.cross(before, p, .30, c.dark(), .9F); ink.cross(before, p, .21, c.main(), 1); ink.cross(before, p, .07, c.light(), 1); }
                if (lane == 0 && i % 3 == 0 && i < steps) { tongue(p, axis.scale(.7).add(ArcaneMesh.radial(Vec3.ZERO, u, v, 1, turn)), 1.1, .5, seed + i * 7, age, c.dark(), c.main(), c.light(), .8F * alpha); }
                before = p;
            }
        }
        for (int i = 0; i < length * 1.1; i++) {
            double k = (age * .05 + i / (length * 1.1)) % 1, turn = noise(seed + i) * TURN + age * .25;
            Vec3 p = a.add(way.scale(k)).add(ArcaneMesh.radial(Vec3.ZERO, u, v, half * 1.6, turn));
            if (i % 2 == 0) { rock(p, .16 + .09 * noise(seed + i * 3), age * .3 + i, 0x6A5140, inks[2].main()); } else { ink.ring(a.add(way.scale(k)), u, v, half * (1.5 + .5 * Math.sin(age * .4 + i)), age * .6 + i, 18, .05, inks[1].light(), .8F); }
        }
    }

    /** The place where the two of them meet. */
    private static void clash(Vec3 at, Vec3 way, double age, int seed, double power, double lean, Ink c, Ink[] hers) {
        Vec3 u = way.cross(UP);
        double size = (.62 + .08 * Math.sin(age * 1.7)) * power;
        light.glowDisc(at, view(at), UP, size * 4, lean < -.5 ? 0xFF6A50 : c.main(), .5F);
        for (int i = 0; i < 3; i++) { double k = (age * .09 + i / 3.0) % 1; ink.ring(at, u, UP, size * (.9 + 3.4 * k), age, 38, .15 * (1 - k), i % 2 == 0 ? WHITE : c.main(), (float) (1 - k)); }
        for (int i = 0; i < 30; i++) {
            double life = 5 + 4 * noise(seed + i), clock = age + noise(seed + i * 3) * life, k = clock % life / life;
            int own = seed + i * 13 + (int) (clock / life) * 97;
            double turn = noise(own) * TURN;
            Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, UP, 1, turn).add(way.scale(signed(own + 3) * .55)).normalize();
            Ink mixed = i % 2 == 0 ? c : hers[i % 3];
            streak(at.add(out.scale(size * .6 + 2.9 * k)), at.add(out.scale(size * .5 + 1.7 * k)), .17 * (1.1 - k), WHITE, mixed.main(), (float) (1 - k) * (float) power);
        }
        ball(at, size, 8, age * .3, out -> blend(out.dot(way) > 0 ? hers[1].light() : c.light(), WHITE, .5 + .5 * Math.sin(out.y * 8 + age * .9)), 1, ink);
        star(at, size * (1.9 + .5 * Math.sin(age * 2.1)), age * 3, WHITE, 1);
        for (int i = 0; i < 4; i++) {
            int flicker = seed + (int) (age / 2) * 31 + i * 17;
            if (noise(flicker) > .6) { continue; }
            double turn = noise(flicker + 1) * TURN;
            VolumeMesh.arc(ink, at, new Vec3(at.x + Math.cos(turn) * 2.2, at.y - 1.3, at.z + Math.sin(turn) * 2.2), flicker, .05, i % 2 == 0 ? c.main() : 0xB98CFF, WHITE, .9F);
        }
        Vec3 floor = at.add(0, -1.3, 0);
        light.glowDisc(floor, EAST, SOUTH, 2.8, c.main(), .35F);
        for (int i = 0; i < 12; i++) { double k = (age * .03 + noise(seed + i * 5)) % 1, turn = noise(seed + i * 9) * TURN, r = .6 + 1.7 * noise(seed + i * 11); rock(floor.add(Math.cos(turn) * r, 2.6 * k, Math.sin(turn) * r), .1 * (1.3 - k), age * .1 + i, 0x6A5A50, c.main()); }
    }

    // ---------- shut in the water ----------

    private static void bubble(ScribeEchoEntity echo, ScribeEntity scribe, Vec3 at, Vec3 her, Vec3 way, float partial) {
        int state = echo.state(), seed = echo.getId() * 19;
        boolean won = state == ScribeClash.WON, lost = state == ScribeClash.LOST;
        int cracks = won ? ScribeFeats.CRACKS : state < 0 ? 0 : state & 7, tight = state < 0 ? 0 : state >> 3 & 7;
        double age = echo.tickCount + partial, since = echo.since(partial), born = ease(Math.min(1, age / 16));
        Vec3 middle = at.add(0, .98, 0);
        double jolt = state != 0 ? Math.max(0, 1 - since / 9) : 0, radius = (1.72 - .07 * tight + (won ? .05 * since : 0)) * born, part = Math.clamp(age / (ScribeFeats.STRIKES - 16), 0, 1);
        int rows = 12, sides = 24;
        for (int pass = 0; pass < 2; pass++) {                  // First what is behind whoever is inside.
            for (int row = 0; row < rows; row++) {
                for (int k = 0; k < sides; k++) {
                    Vec3[] p = new Vec3[4];
                    int[] tone = new int[4];
                    float[] deep = new float[4];
                    for (int i = 0; i < 4; i++) {
                        double line = row + (i > 1 ? 1 : 0), high = Math.PI * line / rows - Math.PI / 2, turn = TURN * ((k + (i == 1 || i == 2 ? 1 : 0)) % sides) / sides;
                        double wave = 1 + .03 * Math.sin(turn * 3 + high * 5 - age * .25) + .09 * jolt * Math.sin(turn * 5 + age * 1.9) * Math.cos(high * 4 + age);
                        Vec3 out = new Vec3(Math.cos(high) * Math.cos(turn), Math.sin(high), Math.cos(high) * Math.sin(turn));
                        p[i] = middle.add(out.scale(radius * wave));
                        double swirl = .5 + .5 * Math.sin(turn * 3 + line * .9 - age * .16) * Math.cos(turn * 2 - line * .6 + age * .09), foam = Math.clamp((swirl - .8) * 3.4, 0, 1);
                        double rim = 1 - Math.abs(out.dot(eye.subtract(middle).normalize()));
                        tone[i] = blend(blend(blend(SEA, SHALLOW, swirl), FOAM, Math.max(foam, .55 * rim * rim)), 0x7A1028, .5 * part * part);
                        deep[i] = (float) ((pass == 0 ? .42 : .10) + .42 * rim * rim * rim + .25 * foam);
                    }
                    boolean front = p[0].add(p[2]).scale(.5).subtract(middle).dot(eye.subtract(middle)) > 0;
                    if (front == (pass == 1)) { ink.shaded(p[0], tone[0], deep[0], p[1], tone[1], deep[1], p[2], tone[2], deep[2], p[3], tone[3], deep[3]); }
                }
            }
        }
        for (int i = 0; i < 16; i++) { double k = (age * .025 + noise(seed + i)) % 1, turn = noise(seed + i * 3) * TURN, r = radius * .75 * noise(seed + i * 5); dot(middle.add(Math.cos(turn + k) * r, radius * (1.5 * k - .8), Math.sin(turn + k) * r), .035 + .035 * noise(seed + i * 7), FOAM, .85F * (float) Math.sin(Math.PI * k)); }
        for (int band = 0; band < ScribeFeats.BANDS; band++) { thorns(middle, radius * 1.05, band, Math.clamp(cracks - 2 * band, 0, 2), state != 0 && Math.max(0, (cracks - 1) / 2) == band, jolt, tight, age, since, born, seed); }
        // It is fed from the floor.
        Vec3 floor = new Vec3(at.x, scribe.getY() + LIFT, at.z);
        for (int lane = 0; lane < 3; lane++) {
            Vec3 before = null;
            for (int i = 0; i <= 12; i++) {
                double k = i / 12.0, turn = TURN * lane / 3 + k * 4 - age * .22, wide = 1.3 * (1 - k) * (1 - k) + .25;
                Vec3 p = floor.lerp(middle.add(0, -radius, 0), k).add(Math.cos(turn) * wide, 0, Math.sin(turn) * wide);
                if (before != null) { ink.cross(before, p, .2, DEEP, .7F); ink.cross(before, p, .11, i % 3 == 0 ? FOAM : SHALLOW, .9F); }
                before = p;
            }
        }
        ink.glowDisc(floor, EAST, SOUTH, 2.2, DEEP, .8F);
        for (int i = 0; i < 2; i++) { double k = (age * .03 + i * .5) % 1; ink.ring(floor.add(0, .01, 0), EAST, SOUTH, .6 + 2 * k, age * .02, 32, .08 * (1 - k), FOAM, (float) (1 - k)); }
        storm(middle.add(0, 2.95, 0), middle, radius, part, age, seed, lost, since);
    }

    /** One of the three branches that tie the sphere. Cracked, it lets the light through; broken, its pieces fall. */
    private static void thorns(Vec3 middle, double radius, int band, int cracks, boolean latest, double jolt, int tight, double age, double since, double born, int seed) {
        Vec3 axis = UP.zRot((float) (.5 + band * 1.05)).yRot((float) (band * 2.1 + age * .012)), u = perpendicular(axis), v = axis.cross(u);
        if (cracks == 2) {
            if (!latest || since > 14) { return; }
            for (int i = 0; i < 20; i++) {
                Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, TURN * i / 20), p = fall(middle.add(out.scale(radius)), out.scale(.16 + .1 * noise(seed + i)), since, .05), lean = new Vec3(signed(seed + i), signed(seed + i * 3), signed(seed + i * 5)).normalize().scale(.24 * (1 - since / 15));
                limb(p.subtract(lean), p.add(lean), .09, .02, BARK, BARK_LIGHT);
            }
            light.glowDisc(middle, view(middle), UP, radius * 2.2, MINT, (float) Math.max(0, .7 - since / 14));
            return;
        }
        int pieces = 30;
        double squeeze = latest && cracks == 0 ? 0 : jolt * (cracks == 0 ? -.07 : .05), wide = radius * (1 + squeeze);
        Vec3 before = null;
        for (int i = 0; i <= pieces * born; i++) {
            double a = TURN * i / pieces, lump = 1 + .035 * Math.sin(a * 5 + band * 2);
            Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, a), p = middle.add(out.scale(wide * lump)).add(axis.scale(.07 * Math.sin(a * 4 + age * .05)));
            if (before != null) {
                boolean gap = cracks == 1 && i % 5 == 0;
                if (!gap) { limb(before, p, .105, .105, cracks == 1 ? blend(BARK, CHAR, .55) : BARK, cracks == 1 ? BARK : BARK_LIGHT); }
                if (gap || cracks == 1 && i % 3 == 0) { light.cross(before, p, .13, MINT, .85F); star(p, .16, age + i, 0xD8FFE8, .8F); }
                if (i % 2 == 0) { Vec3 tip = out.scale(i % 4 == 0 ? .30 : -.26 - .05 * tight).add(axis.scale(.12 * signed(seed + i))); limb(p, p.add(tip), .055, .004, BARK_LIGHT, tight > 0 ? 0xE85A4A : HORN); }
            }
            before = p;
        }
    }

    /** Her lightning gathers over the sphere, and the ring around it says how much is left. */
    private static void storm(Vec3 high, Vec3 middle, double radius, double part, double age, int seed, boolean falls, double since) {
        Ink c = INKS[Guardian.VOLKAR.ordinal()];
        for (int i = 0; i < 13; i++) { double turn = noise(seed + i) * TURN + age * .03, r = .5 + 1.1 * noise(seed + i * 7); puff(high.add(Math.cos(turn) * r, signed(seed + i * 3) * .25, Math.sin(turn) * r), .7 + .6 * part + .3 * noise(seed + i * 5), i % 3 == 0 ? 0x4A1626 : 0x180A14, .8F * (float) Math.min(1, age / 20)); }
        for (int i = 0; i < 2 + 4 * part; i++) {
            int flicker = seed + (int) (age / 2) * 31 + i * 17;
            if (noise(flicker) > .2 + part * .7) { continue; }
            double a = noise(flicker + 1) * TURN;
            VolumeMesh.arc(ink, high.add(Math.cos(a) * .9, 0, Math.sin(a) * .9), high.add(Math.cos(a + 1) * 1.3, -.8 - 2 * part, Math.sin(a + 1) * 1.3), flicker, .05 + .03 * part, c.main(), c.light(), .95F);
        }
        Vec3 ring = high.add(0, -.55, 0);
        for (int i = 0; i < 40; i++) {
            double a = -Math.PI / 2 + TURN * i / 40, b = a + TURN / 40 * .8;
            boolean on = i / 40.0 < part;
            ink.line(ArcaneMesh.radial(ring, EAST, SOUTH, 1.75, a), ArcaneMesh.radial(ring, EAST, SOUTH, 1.75, b), UP, .2, on ? c.main() : 0x3A2030, on ? 1 : .6F);
            if (on) { light.line(ArcaneMesh.radial(ring, EAST, SOUTH, 1.75, a), ArcaneMesh.radial(ring, EAST, SOUTH, 1.75, b), UP, .3, c.light(), .5F); }
        }
        if (!falls) { return; }
        float fade = (float) Math.max(0, 1 - since / 9);
        for (int i = 0; i < 3; i++) { bolt(high.add(signed(seed + i) * 1.5, 7, signed(seed + i * 3) * 1.5), middle, seed + i * 7 + (int) since, .22, c, fade); }
        light.glowDisc(middle, view(middle), UP, radius * 3, c.light(), fade);
        star(middle, 3, since * 3, WHITE, fade);
    }

    // ---------- the instant before ----------

    private static void instant(ScribeEchoEntity echo, ScribeEntity scribe, Vec3 at, Vec3 her, Vec3 way, float partial) {
        int state = echo.state(), seed = 417;
        boolean ended = state < 0;
        double age = echo.tickCount + partial, since = echo.since(partial);
        var scene = SCENES.get(echo.getId());
        // What had been undone when it ended stays undone.
        if (scene != null) { if (ended) { state = (int) scene.goal; } else { scene.goal = state; } }
        int undone = state & 7, kept = state >> 3 & 7, asked = state >> 6;
        int latest = ended ? -1 : asked - 1;
        boolean fresh = !ended && latest >= 0 && ((undone | kept) >> latest & 1) != 0;
        dial(at, age, seed);
        for (int layer = 0; layer < ScribeFeats.LAYERS; layer++) {
            boolean gone = (undone >> layer & 1) != 0, stays = (kept >> layer & 1) != 0, now = layer == latest && !fresh;
            double k = gone ? layer == latest && fresh ? smooth(Math.min(1, since / 14)) : 1 : 0;
            double comes = ease(Math.clamp((age - layer * 5) / 16, 0, 1)), drop = (1 - comes) * 15 + (ended ? -.05 * since * since * .4 : 0);
            Vec3 base = at.lerp(her, k).add(0, 2.2 * Math.sin(Math.PI * k) + drop, 0), lean = way.scale(1 - k);
            double tremble = stays && layer == latest && fresh && since < 12 ? .09 * Math.sin(since * 3) : ended ? .05 * Math.sin(since * 2.7 + layer) : 0;
            base = base.add(tremble, 0, -tremble);
            int tone = gone ? MINT : stays ? RED : now ? blend(GOLD, WHITE, .5 + .5 * Math.sin(age * .5)) : 0x9FB4D8;
            switch (layer) {
                case 0 -> spears(base, age, comes, tone, now, seed);
                case 1 -> moons(base, lean, age, tone, now);
                default -> world(base.add(lean.scale(3.3)), age, tone, now, gone);
            }
        }
        frozen(at, age, seed);
    }

    /** A dial on the floor whose hand has stopped. */
    private static void dial(Vec3 at, double age, int seed) {
        Ink c = INKS[Guardian.EON.ordinal()];
        double born = ease(Math.min(1, age / 12)), radius = 2.3 * born;
        Vec3 floor = at.add(0, LIFT + .02, 0);
        ink.glowDisc(floor, EAST, SOUTH, radius * 1.3, INK, .85F);
        ink.ring(floor.add(0, .01, 0), EAST, SOUTH, radius, 0, 48, .11, c.main(), 1);
        ink.ring(floor.add(0, .01, 0), EAST, SOUTH, radius * .82, 0, 48, .04, c.light(), .9F);
        for (int i = 0; i < 12; i++) { double a = TURN * i / 12; ink.line(ArcaneMesh.radial(floor.add(0, .012, 0), EAST, SOUTH, radius * (i % 3 == 0 ? .62 : .74), a), ArcaneMesh.radial(floor.add(0, .012, 0), EAST, SOUTH, radius * .93, a), UP, i % 3 == 0 ? .13 : .07, c.light(), 1); }
        // It tries to go on, and it cannot.
        double stuck = -Math.PI / 2 - .12 + .05 * Math.sin(age * 1.9) * (Math.floorMod((int) age, 20) < 6 ? 1 : 0);
        ink.line(floor.add(0, .016, 0), ArcaneMesh.radial(floor.add(0, .016, 0), EAST, SOUTH, radius * .78, stuck), UP, .12, c.main(), 1);
        ink.line(floor.add(0, .018, 0), ArcaneMesh.radial(floor.add(0, .018, 0), EAST, SOUTH, radius * .5, stuck + 2.2), UP, .16, c.light(), 1);
    }

    /** Stars that have stopped an arm away from their chest. */
    private static void spears(Vec3 base, double age, double comes, int tone, boolean now, int seed) {
        for (int i = 0; i < 9; i++) {
            double turn = TURN * i / 9 + .3, high = 2.5 + .7 * noise(seed + i * 3);
            Vec3 out = new Vec3(Math.cos(turn), 0, Math.sin(turn)), head = base.add(out.scale(1.25 + .25 * noise(seed + i))).add(0, high, 0), back = out.scale(.55).add(0, .9, 0).normalize();
            double size = .3 + (now ? .07 * Math.sin(age * .5 + i) : 0);
            streak(head, head.add(back.scale(1.5 + 2.6 * (1 - comes))), .24, WHITE, tone, .95F);
            star(head, size * 1.5, i * 9, blend(tone, WHITE, .4), 1);
            ink.ring(head.add(back.scale(.4)), perpendicular(back), back.cross(perpendicular(back)), .2, 0, 12, .04, tone, .9F);
        }
    }

    private static void moons(Vec3 base, Vec3 lean, double age, int tone, boolean now) {
        for (int i = 0; i < 5; i++) {
            double turn = TURN * i / 5 + .7;
            Vec3 at = base.add(Math.cos(turn) * 2.7, 3.9 + .35 * Math.sin(i * 2.1), Math.sin(turn) * 2.7).add(lean.scale(1.1));
            Vec3 front = eye.subtract(at).normalize(), lit = front.scale(.35).add(front.cross(UP).normalize().scale(i % 2 == 0 ? .8 : -.8)).add(0, .35, 0).normalize();
            double size = .46 + (now ? .04 * Math.sin(age * .5 + i) : 0);
            ball(at, size, 8, 0, out -> out.dot(lit) > .05 ? blend(0xCFC6DA, 0xFFFBEA, .5 + .5 * Math.sin(out.x * 9) * Math.cos(out.y * 11)) : 0x2A2440, 1, solid);
            Vec3 look = eye.subtract(at).normalize(), u = perpendicular(look), v = look.cross(u);
            light.glowDisc(at, u, v, size * 2.1, tone, .5F);
            ink.ring(at, u, v, size * 1.3, age * .01, 28, .05, tone, .95F);
        }
    }

    private static void world(Vec3 base, double age, int tone, boolean now, boolean gone) {
        Vec3 at = base.add(0, gone ? 7.4 : 6.5, 0), tilt = new Vec3(.1, .34, .93).normalize(), long_ = new Vec3(.96, .24, 0);
        double size = 1.75 + (now ? .05 * Math.sin(age * .5) : 0);
        light.glowDisc(at, view(at), UP, size * 2, tone, .55F);
        ScribeLegends.ball(at, size, .4, 77, STONE, PALE, 0xFF8A3A, .35, 13);
        for (int i = 0; i < 3; i++) { ink.ring(at, long_, tilt, size * (1.36 + i * .17), 0, 44, .17, i == 1 ? WHITE : tone, .85F); }
    }

    /** What was in the air when it all stopped. */
    private static void frozen(Vec3 at, double age, int seed) {
        float born = (float) Math.min(1, age / 10);
        for (int i = 0; i < 46; i++) {
            double turn = noise(seed + i * 3) * TURN, r = 1.4 + 8 * noise(seed + i * 5);
            Vec3 p = at.add(Math.cos(turn) * r, .3 + 4.5 * noise(seed + i * 7), Math.sin(turn) * r);
            if (p.distanceToSqr(eye) < 2.5) { continue; }
            if (i % 3 == 0) { rock(p, .05 + .09 * noise(seed + i * 11), i * 1.3, 0x6A6478, 0x9FB4D8); }
            else if (i % 3 == 1) { shard(p, .13, i * 2.1, 0xEDE6D0, .9F * born); }
            else { dot(p, .035, STAR, .9F * born); }
        }
    }

    // ---------- in the dark ----------

    /** In the dark what gives her away is the light on her sword and her eyes. */
    static void lurking(ScribeEntity scribe, Vec3 feet, float partial) {
        double age = scribe.actAge(partial);
        Vec3[] eyes = ScribeSword.eyes(scribe);
        float beat = (float) (.75 + .25 * Math.sin(scribe.tickCount * .5));
        light.glowDisc(feet.add(0, 1.3, 0), view(feet), UP, 2.6, 0x8FA8EE, .5F * beat);
        if (eyes != null) { for (Vec3 each : eyes) { star(eye.add(each), .2, 0, 0xF6F9FF, beat); } }
        if (scribe.pose() == ScribeMoves.Pose.LURK && age < 12) { star(feet.add(0, 1.5, 0), 2.2 * Math.sin(Math.PI * age / 12), age * 2, WHITE, 1); }
    }
}
