package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.SteelArmory.Model;
import com.arcanegrimoires.magic.InfiniteForge;
import com.arcanegrimoires.net.SteelCue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Dominio de la Forja Infinita: opening ring, sword field, marks and the final colossal sword. */
final class InfiniteForgeView {
    private static final Vec3 UP = new Vec3(0, 1, 0), DOWN = new Vec3(0, -1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    private static final int GOLD = SteelArmory.GOLD, SILVER = SteelArmory.SILVER, WHITE = SteelArmory.WHITE;
    private static final int EMBER = 0xFF8A3C, SMOKE = 0x0B0A12;
    private static final int FIELD = 46, AFTERMATH = 34, VANISH = 12;
    private static final double SKY = 17, COLOSSUS = 9.5;
    private static final Model[] KINDS = {Model.LONGSWORD, Model.GREATSWORD, Model.SABRE, Model.LONGSWORD, Model.RAPIER, Model.SPEAR,
            Model.GREATSWORD, Model.LONGSWORD, Model.HALBERD};

    private record Rooted(Vec3 point, Vec3 axis, Vec3 flat, Model model, double scale, double distance) {}
    private record Mark(Vec3 point, int eruption) {}

    /** Heading of the caster: the great swords show them their flat side. */
    private final Vec3 center, facing;
    private final List<Rooted> field = new ArrayList<>(FIELD);
    private final List<Mark> marks = new ArrayList<>();
    private int start, updated, fall = -1, struck = -1, broken = -1;

    InfiniteForgeView(ClientLevel world, Vec3 center, Vec3 facing) {
        this.center = center;
        this.facing = facing.lengthSqr() < .5 ? SOUTH : facing;
        for (int i = 0; i < FIELD; i++) {
            double distance = 2.6 + (InfiniteForge.RADIUS - 3.2) * Math.sqrt((i + .5) / FIELD);
            double angle = i * 2.399963;
            Vec3 spot = ground(world, center.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance));
            double lean = .10 + .34 * noise(i + 3), way = noise(i + 11) * Math.PI * 2;
            Vec3 axis = new Vec3(Math.cos(way) * lean, -1, Math.sin(way) * lean).normalize();
            field.add(new Rooted(spot, axis, new Vec3(Math.cos(way * 3), 0, Math.sin(way * 3)), KINDS[i % KINDS.length],
                    1.15 + 1.5 * noise(i + 29) * noise(i + 5) + (i % 11 == 0 ? 1.1 : 0), distance));
        }
    }

    private static Vec3 ground(ClientLevel world, Vec3 at) {
        var viewer = Minecraft.getInstance().player;
        if (world == null || viewer == null) { return at; }
        var hit = world.clip(new ClipContext(at.add(0, 4, 0), at.add(0, -8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
    }

    void sync(SteelCue cue, int tick) {
        updated = tick;
        start = tick - Mth.clamp(cue.a(), 0, InfiniteForge.VERDICT + 2);
        fall = cue.c() >= 0 ? start + cue.c() : -1;
        if (cue.b() == InfiniteForge.STRUCK && struck < 0) { struck = tick; }
        if (cue.b() == InfiniteForge.BROKEN && broken < 0) { broken = tick; }
    }

    void mark(Vec3 point, int eruption) {
        if (marks.size() < 128) { marks.add(new Mark(point, eruption)); }
    }

    boolean finished(int tick) {
        marks.removeIf(mark -> tick - mark.eruption > 16);
        if (struck >= 0) { return tick - struck > AFTERMATH; }
        // Someone who walks out of range stops receiving the state.
        return broken >= 0 ? tick - broken > VANISH : tick - updated > 60;
    }

    void render(ArcaneMesh solid, ArcaneMesh glow, Vec3 eye, float now) {
        if (center.distanceToSqr(eye) > 120 * 120) { return; }
        float age = now - start;
        float falling = fall < 0 ? -1 : now - fall;
        float after = struck < 0 ? -1 : now - struck;
        float presence = broken >= 0 ? 1 - Mth.clamp((now - broken) / VANISH, 0, 1) : after >= 0 ? 1 - ProceduralPlayerPose.inOutSine((after - 10) / 22) : 1;
        if (presence <= .01F) { return; }
        float open = ProceduralPlayerPose.outCubic(age / InfiniteForge.OPENING);
        floor(glow, age, open, presence, after);
        sky(solid, glow, age, open, presence * (after < 0 ? 1 : 1 - Mth.clamp(after / 10, 0, 1)));
        master(solid, glow, age, presence, falling);
        field(solid, glow, age, presence, falling);
        embers(glow, age, open, presence);
        for (Mark mark : marks) { mark(solid, glow, mark, now, presence); }
        if (falling >= 0) { colossus(solid, glow, falling, after, presence); }
        if (after >= 0) { aftermath(glow, after); }
    }

    private void floor(ArcaneMesh glow, float age, float open, float presence, float after) {
        Vec3 ground = center.add(0, .10, 0);
        double radius = InfiniteForge.RADIUS * open;
        double heat = 1 + (after >= 0 ? 1.4 * Math.exp(-after * .22) : 0) + .12 * Math.sin(age * .16);
        float ink = (float) Math.min(1, presence * .70 * heat);
        double turn = age * .006;
        glow.ring(ground, EAST, SOUTH, radius, turn, 72, .22, GOLD, ink);
        glow.ring(ground, EAST, SOUTH, radius * .925, -turn, 72, .07, GOLD, ink * .8F);
        glow.ring(ground, EAST, SOUTH, InfiniteForge.HEART_RADIUS * open, turn * 2, 48, .13, EMBER, ink * .9F);
        glow.ring(ground, EAST, SOUTH, InfiniteForge.HEART_RADIUS * .86 * open, turn, 48, .05, GOLD, ink * .7F);
        // Raised rim of the forge while it is spreading.
        float rim = presence * (1 - Mth.clamp((age - InfiniteForge.OPENING) / 14, 0, 1));
        if (rim > .01F) {
            for (int i = 0; i < 56; i++) {
                Vec3 a = ArcaneMesh.radial(ground, EAST, SOUTH, radius, i * Math.PI / 28), b = ArcaneMesh.radial(ground, EAST, SOUTH, radius, (i + 1) * Math.PI / 28);
                glow.gradient(a, b, b.add(0, tongue(i + 1, age), 0), a.add(0, tongue(i, age), 0), EMBER, .55F * rim, GOLD, 0);
            }
        }
        for (int i = 0; i < 28; i++) { glyph(glow, ground, radius * .962, turn + i * Math.PI / 14, i, radius * .034, ink); }
        for (int i = 0; i < 14; i++) { glyph(glow, ground, InfiniteForge.HEART_RADIUS * .93 * open, -turn * 3 + i * Math.PI / 7, i + 5, .20 * open, ink); }
        // Two interlaced squares and spokes tie the heart to the rim.
        for (int k = 0; k < 2; k++) {
            glow.ring(ground, EAST, SOUTH, radius * .905, turn + k * Math.PI / 4, 4, .06, GOLD, ink * .5F);
        }
        for (int i = 0; i < 8; i++) {
            double angle = turn + i * Math.PI / 4;
            glow.line(ArcaneMesh.radial(ground, EAST, SOUTH, InfiniteForge.HEART_RADIUS * open, angle),
                    ArcaneMesh.radial(ground, EAST, SOUTH, radius * .90, angle), UP, .055, GOLD, ink * .55F);
        }
    }

    /** Height of the fire that runs along the rim; closes on itself after the 56 segments. */
    private static double tongue(int i, float age) {
        double angle = i * Math.PI / 28;
        return 1.5 + .55 * Math.sin(angle * 9 + age * .4) + .35 * Math.sin(angle * 17 - age * .55);
    }

    private static void glyph(ArcaneMesh glow, Vec3 ground, double radius, double angle, int seed, double size, float ink) {
        Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), side = new Vec3(-out.z, 0, out.x);
        Vec3 at = ground.add(out.scale(radius)), low = at.subtract(out.scale(size)), high = at.add(out.scale(size));
        double width = Math.max(.02, size * .13);
        glow.line(low, high, UP, width, GOLD, ink);
        double lean = seed % 2 == 0 ? .75 : -.75;
        glow.line(high, at.add(side.scale(size * lean)), UP, width, GOLD, ink);
        if (seed % 3 != 0) { glow.line(at, low.subtract(side.scale(size * lean)), UP, width, GOLD, ink); }
        if (seed % 4 == 1) { glow.line(at.subtract(side.scale(size * .6)), at.add(side.scale(size * .6)), UP, width, GOLD, ink); }
    }

    private void sky(ArcaneMesh solid, ArcaneMesh glow, float age, float open, float presence) {
        if (presence <= .01F || open <= .05F) { return; }
        Vec3 top = center.add(0, SKY, 0);
        double size = .4 + .6 * open;
        float alpha = presence * open * .92F;
        gear(solid, glow, top, 7.2 * size, age * .020, 22, SteelArmory.BRONZE, alpha);
        gear(solid, glow, top.add(8.9 * size, .8, 2.6 * size), 3.4 * size, -age * .0423 + .1, 11, SteelArmory.SHADE, alpha);
        gear(solid, glow, top.add(-7.0 * size, -.7, 6.5 * size), 4.2 * size, -age * .0342 - .2, 13, SteelArmory.IRON, alpha);
        gear(solid, glow, top.add(-3.4 * size, 1.1, -8.8 * size), 3.7 * size, -age * .0389, 12, SteelArmory.BRONZE, alpha);
        glow.glowDisc(top.add(0, -.3, 0), EAST, SOUTH, 3.0 * size, EMBER, .42F * alpha);
    }

    private static void gear(ArcaneMesh solid, ArcaneMesh glow, Vec3 center, double size, double turn, int teeth, int color, float alpha) {
        double thick = .30;
        int parts = teeth * 4;
        for (int i = 0; i < parts; i++) {
            double a = turn + i * Math.PI * 2 / parts, b = turn + (i + 1) * Math.PI * 2 / parts;
            double ra = size * (i % 4 == 1 || i % 4 == 2 ? 1 : .86), rb = size * ((i + 1) % 4 == 1 || (i + 1) % 4 == 2 ? 1 : .86);
            Vec3 oa = ArcaneMesh.radial(center, EAST, SOUTH, ra, a), ob = ArcaneMesh.radial(center, EAST, SOUTH, rb, b);
            Vec3 ia = ArcaneMesh.radial(center, EAST, SOUTH, size * .66, a), ib = ArcaneMesh.radial(center, EAST, SOUTH, size * .66, b);
            Vec3 down = new Vec3(0, -thick, 0);
            SteelArmory.face(solid, ia.add(down), oa.add(down), ob.add(down), ib.add(down), color, 1, alpha);
            SteelArmory.face(solid, ia, oa, ob, ib, color, 1, alpha);
            SteelArmory.face(solid, oa, oa.add(down), ob.add(down), ob, color, 1.3, alpha);
            SteelArmory.face(solid, ia, ia.add(down), ib.add(down), ib, color, .7, alpha);
            glow.line(oa.add(down), ob.add(down), UP, size * .022, GOLD, alpha * .75F);
        }
        for (int i = 0; i < 6; i++) {
            Vec3 out = ArcaneMesh.radial(Vec3.ZERO, EAST, SOUTH, 1, turn + i * Math.PI / 3), side = new Vec3(-out.z, 0, out.x);
            SteelArmory.block(solid, center.add(out.scale(size * .43)).add(0, -thick / 2, 0), out, UP, side, size * .25, thick * .4, size * .045, color, alpha);
        }
        glow.ring(center.add(0, -thick, 0), EAST, SOUTH, size * .66, turn, 40, size * .018, GOLD, alpha * .8F);
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10, b = a + Math.PI / 10;
            SteelArmory.face(solid, center.add(0, -thick, 0), ArcaneMesh.radial(center.add(0, -thick, 0), EAST, SOUTH, size * .20, a),
                    ArcaneMesh.radial(center.add(0, -thick, 0), EAST, SOUTH, size * .20, b), center.add(0, -thick, 0), color, 1.1, alpha);
        }
    }

    private void master(ArcaneMesh solid, ArcaneMesh glow, float age, float presence, float falling) {
        double landed = Mth.clamp(age / 5, 0, 1);
        float melt = falling < 0 ? 1 : 1 - Mth.clamp((falling - 6) / 5, 0, 1);
        double shake = age > 5 ? Math.exp(-(age - 5) * .3) * Math.sin(age * 2.4) * .06 : 0;
        SteelArmory.drawAtTip(solid, glow, Model.COLOSSUS, center.add(0, 5.5 * (1 - landed * landed) - .55, 0),
                new Vec3(shake, -1, 0), facing, 1.75, presence * melt * Math.min(1, age + .3F), 1);
        if (age < 14 && age > 5) {
            float t = (age - 5) / 9;
            glow.ring(center.add(0, .12, 0), EAST, SOUTH, 5 * ProceduralPlayerPose.outCubic(t), 0, 44, .4 * (1 - t), WHITE, 1 - t);
            SteelScene.burst(glow, center.add(0, .2, 0), DOWN, t, 2.2, 18);
        }
        SteelScene.cracks(glow, center.add(0, .09, 0), UP, 2.6 * ProceduralPlayerPose.outCubic((age - 5) / 10), presence * melt * .9F, center.x);
    }

    private void field(ArcaneMesh solid, ArcaneMesh glow, float age, float presence, float falling) {
        for (int i = 0; i < field.size(); i++) {
            var sword = field.get(i);
            // They come out as the ring passes over them.
            double reached = InfiniteForge.OPENING * (1 - Math.cbrt(Math.max(0, 1 - sword.distance / InfiniteForge.RADIUS)));
            double grow = ProceduralPlayerPose.outCubic((float) (age - reached) / 8);
            if (grow <= .01) { continue; }
            double length = sword.model.length * sword.scale;
            Vec3 tip = sword.point.add(sword.axis.scale(length * (.20 + 1.0 * (1 - grow))));
            float alpha = presence;
            Vec3 axis = sword.axis;
            double scale = sword.scale;
            if (falling >= 0) {
                // The whole field rises and melts into the colossal sword.
                float t = (float) Mth.clamp((falling - noise(i) * 2) / 7, 0, 1);
                if (t >= 1) { continue; }
                double pull = t * t;
                Vec3 heart = center.add(0, SKY - 2, 0);
                Vec3 lifted = tip.add(0, 2.5 * ProceduralPlayerPose.outCubic(t), 0);
                tip = lifted.lerp(heart, pull);
                axis = sword.axis.lerp(heart.subtract(sword.point).normalize(), t).normalize();
                scale *= 1 - .6 * pull;
                alpha *= (float) (1 - pull * pull);
                glow.cross(tip.subtract(axis.scale(length * scale)), tip.subtract(axis.scale(length * scale + 3 * pull)), .09, GOLD, .7F * alpha);
            }
            SteelArmory.drawAtTip(solid, glow, sword.model, tip, axis, sword.flat, scale, alpha, i % 2 == 0 ? .55F : 0);
            if (falling < 0) { glow.glowDisc(sword.point.add(0, .06, 0), EAST, SOUTH, .55 * sword.scale, EMBER, .55F * alpha * (float) grow); }
        }
    }

    private void embers(ArcaneMesh glow, float age, float open, float presence) {
        for (int i = 0; i < 70; i++) {
            double life = Mth.frac(age / (46 + 30 * noise(i + 2)) + noise(i));
            double distance = InfiniteForge.RADIUS * open * Math.sqrt(noise(i + 7));
            double angle = noise(i + 13) * Math.PI * 2 + life * .7;
            Vec3 at = center.add(Math.cos(angle) * distance, .2 + 7.5 * life, Math.sin(angle) * distance);
            float alpha = presence * (float) Math.sin(life * Math.PI) * .9F;
            glow.cross(at, at.add(.05 * Math.sin(age * .2 + i), .14, 0), .055, i % 3 == 0 ? GOLD : EMBER, alpha);
        }
    }

    private void mark(ArcaneMesh solid, ArcaneMesh glow, Mark mark, float now, float presence) {
        float age = now - mark.eruption;
        Vec3 ground = mark.point.add(0, .09, 0);
        if (age < 0) {
            float t = Mth.clamp(1 + age / InfiniteForge.MARK_DELAY, 0, 1);
            glow.ring(ground, EAST, SOUTH, InfiniteForge.MARK_RADIUS, now * .05, 30, .10, EMBER, presence * (.5F + .5F * t));
            glow.ring(ground, EAST, SOUTH, InfiniteForge.MARK_RADIUS * (1 - t) + .05, 0, 26, .06, WHITE, presence);
            for (int i = 0; i < 4; i++) { glyph(glow, ground, InfiniteForge.MARK_RADIUS * .7, now * -.06 + i * Math.PI / 2, i, .22, presence * .9F); }
            glow.glowDisc(ground, EAST, SOUTH, InfiniteForge.MARK_RADIUS, EMBER, presence * .45F * t);
            return;
        }
        float up = ProceduralPlayerPose.outCubic((age + .6F) / 3);
        float fade = presence * (1 - ProceduralPlayerPose.inOutSine((age - 6) / 9));
        double scale = 1.55, length = Model.GREATSWORD.length * scale;
        SteelArmory.drawAtTip(solid, glow, Model.GREATSWORD, mark.point.add(0, length * (.86 * up), 0), UP, EAST, scale, fade, 1);
        for (int i = 0; i < 3; i++) {
            double angle = i * Math.PI * 2 / 3 + mark.point.x;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            SteelArmory.drawAtTip(solid, glow, Model.LONGSWORD, mark.point.add(out.scale(.35 + .55 * up)).add(0, 1.15 * up, 0),
                    new Vec3(out.x * .5, 1, out.z * .5), out, 1, fade, 0);
        }
        if (age < 9) {
            glow.ring(ground, EAST, SOUTH, InfiniteForge.MARK_RADIUS * (.5F + .5F * up), 0, 30, .18 * (1 - age / 9), GOLD, 1 - age / 9);
            SteelScene.burst(glow, ground, DOWN, age / 9, 1.4, 12);
        }
    }

    private void colossus(ArcaneMesh solid, ArcaneMesh glow, float falling, float after, float presence) {
        float forged = ProceduralPlayerPose.outCubic((falling - 3) / 5);
        double t = Mth.clamp((falling - 6) / (InfiniteForge.VERDICT_FALL - 6), 0, 1);
        if (after >= 0) { t = 1; }
        double height = (SKY - 6) * (1 - t * t * t) - 2.4 * t;
        Vec3 tip = center.add(0, height, 0);
        double shake = after >= 0 ? Math.exp(-after * .35) * Math.sin(after * 2.2) * .025 : 0;
        SteelArmory.drawAtTip(solid, glow, Model.COLOSSUS, tip, new Vec3(shake, -1, 0), facing, COLOSSUS, presence * forged, 1);
        double length = Model.COLOSSUS.length * COLOSSUS;
        if (after < 0) {
            glow.glowDisc(center.add(0, SKY - 2, 0), EAST, SOUTH, 5 * forged, GOLD, .7F * forged * (float) (1 - t));
            shadow(solid, forged * (float) (.35 + .65 * t), length);
            for (int i = 0; i < 10; i++) {
                double angle = i * Math.PI / 5;
                Vec3 at = tip.add(Math.cos(angle) * 1.1, length * .55, Math.sin(angle) * 1.1);
                glow.cross(at, at.add(0, 7 * t, 0), .10, GOLD, (float) (.55 * t));
            }
        }
    }

    /** Silhouette of the colossal sword projected on the ground, growing darker as it comes down. */
    private void shadow(ArcaneMesh solid, float ink, double length) {
        Vec3 ground = center.add(0, .055, 0);
        float alpha = .62F * ink;
        double half = length * .5 * (.55 + .45 * ink), wide = 1.35;
        Vec3 up = EAST.scale(half), side = SOUTH.scale(wide);
        Vec3 heel = ground.subtract(up.scale(.42));
        solid.quad(heel.subtract(side), heel.add(side), ground.add(up).add(side.scale(.55)), ground.add(up).subtract(side.scale(.55)), SMOKE, alpha);
        Vec3 point = ground.add(up.scale(1.2));
        solid.quad(ground.add(up).subtract(side.scale(.55)), ground.add(up).add(side.scale(.55)), point, point, SMOKE, alpha);
        Vec3 bar = up.scale(.07), arm = SOUTH.scale(half * .36);
        Vec3 guard = ground.subtract(up.scale(.49));
        solid.quad(guard.subtract(bar).subtract(arm), guard.subtract(bar).add(arm), guard.add(bar).add(arm), guard.add(bar).subtract(arm), SMOKE, alpha);
        Vec3 grip = ground.subtract(up.scale(.98)), thin = side.scale(.34);
        solid.quad(grip.subtract(thin), grip.add(thin), guard.subtract(bar).add(thin), guard.subtract(bar).subtract(thin), SMOKE, alpha);
    }

    private void aftermath(ArcaneMesh glow, float after) {
        Vec3 ground = center.add(0, .14, 0);
        for (int i = 0; i < 3; i++) {
            float t = Mth.clamp((after - i * 2.5F) / 14, 0, 1);
            if (t <= 0 || t >= 1) { continue; }
            double radius = InfiniteForge.RADIUS * ProceduralPlayerPose.outCubic(t);
            double high = 2.6 * (1 - t);
            for (int j = 0; j < 60; j++) {
                Vec3 a = ArcaneMesh.radial(ground, EAST, SOUTH, radius, j * Math.PI / 30), b = ArcaneMesh.radial(ground, EAST, SOUTH, radius, (j + 1) * Math.PI / 30);
                glow.gradient(a, b, b.add(0, high, 0), a.add(0, high, 0), i == 0 ? WHITE : GOLD, .8F * (1 - t), EMBER, 0);
            }
        }
        float flash = 1 - Mth.clamp(after / 9, 0, 1);
        if (flash > 0) {
            for (int i = 0; i < 12; i++) {
                Vec3 a = ArcaneMesh.radial(ground, EAST, SOUTH, 1.2 + 1.6 * (1 - flash), i * Math.PI / 6), b = ArcaneMesh.radial(ground, EAST, SOUTH, 1.2 + 1.6 * (1 - flash), (i + 1) * Math.PI / 6);
                glow.gradient(a, b, b.add(0, 26, 0), a.add(0, 26, 0), GOLD, .75F * flash, WHITE, 0);
            }
        }
        SteelScene.cracks(glow, ground, UP, 6.5 * ProceduralPlayerPose.outCubic(after / 5), 1 - ProceduralPlayerPose.inOutSine((after - 12) / 18), center.z);
        SteelScene.burst(glow, ground, DOWN, Mth.clamp(after / 18, 0, 1), 9, 40);
    }

    private static double noise(int seed) {
        double raw = Math.sin(seed * 91.17 + 17.3) * 15731.743;
        return raw - Math.floor(raw);
    }
}
