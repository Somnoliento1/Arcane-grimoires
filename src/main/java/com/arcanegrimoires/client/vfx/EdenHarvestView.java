package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
import com.arcanegrimoires.magic.EdenHarvest;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.List;

/**
 * The roots of La Cosecha and the camera that follows it. A root runs from the trunk to its enemy over the ground, closes a
 * claw around it and goes back the same way. The movements of the claw and of the camera come from Blender (blender/cosecha.py).
 */
final class EdenHarvestView {
    /** Ticks in which the view goes back to the caster. */
    static final int HOME = 14;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double SEGMENT = 1.1;
    private static final int THORN = 0xCDB98C, SAP = 0xFFC94A, SINK = 16, FINGERS = 5;

    /** @param points from the trunk to where the enemy was @param foot how many of them there are up to the foot of the tree */
    private record Root(EdenHarvest.Grip grip, Vec3[] points, int foot) {}

    final EdenHarvest.Plan plan;
    private final ClientLevel world;
    private final Vec3 center, stage, outward;
    private final List<Root> roots = new ArrayList<>();

    EdenHarvestView(ClientLevel world, Vec3 center, EdenHarvest.Plan plan) {
        this.world = world;
        this.center = center;
        this.plan = plan;
        Vec3 middle = Vec3.ZERO;
        for (Vec3 drop : plan.drops()) middle = middle.add(drop.scale(1.0 / plan.drops().size()));
        stage = middle;
        Vec3 out = middle.subtract(center).multiply(1, 0, 1).normalize();
        outward = out.lengthSqr() < .01 ? new Vec3(0, 0, 1) : out;
        for (var grip : plan.grips()) roots.add(root(grip));
    }

    private Root root(EdenHarvest.Grip grip) {
        var points = new ArrayList<Vec3>();
        Vec3 out = grip.slot().subtract(center).multiply(1, 0, 1);
        double far = out.length();
        out = out.normalize();
        for (double at = Math.min(3.2, far); at < far; at += SEGMENT) points.add(ground(center.add(out.scale(at)).add(0, Mth.lerp(at / far, 0, grip.slot().y - center.y), 0)));
        int foot = points.size();
        double length = 0;
        for (int i = 1; i <= 24; i++) length += EdenHarvest.along(center, grip.from(), grip.slot(), (i - 1) / 24.0).distanceTo(EdenHarvest.along(center, grip.from(), grip.slot(), i / 24.0));
        int more = Mth.clamp(Mth.ceil(length / SEGMENT), 1, 110);
        for (int i = 0; i <= more; i++) points.add(ground(EdenHarvest.along(center, grip.from(), grip.slot(), 1 - i / (double) more)));
        return new Root(grip, points.toArray(Vec3[]::new), foot);
    }

    /** On the ground near that height, so that it climbs what the enemy climbs. */
    private Vec3 ground(Vec3 at) {
        var hit = world.clip(new ClipContext(at.add(0, 6, 0), at.add(0, -10, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS || hit.isInside() ? at : hit.getLocation();
    }

    void render(EdenBrush brush, ArcaneMesh glow, float age, float partial, ThornWoodSpecies.Blend palette) {
        float now = age - plan.start(), after = age - plan.over();
        if (now < 0 || after >= SINK) return;
        float sink = after <= 0 ? 0 : after * after * .014F;
        for (int i = 0; i < roots.size(); i++) {
            var root = roots.get(i);
            var sprites = EdenTreeVoxels.resolveSprites((i & 1) == 0 ? palette.primary().species() : palette.secondary().species());
            draw(brush, glow, root, i, now, sink, partial, sprites);
        }
    }

    private void draw(EdenBrush brush, ArcaneMesh glow, Root root, int seed, float now, float sink, float partial, EdenTreeVoxels.Sprites sprites) {
        var points = root.points();
        int last = points.length - 1;
        double pulled = EdenHarvest.pulled(now), shown = ease(now / EdenHarvest.GRIP);
        double tip = Math.max(1, shown * (root.foot() + (1 - pulled) * (last - root.foot())));
        Entity enemy = world.getEntity(root.grip().entity());
        boolean held = enemy != null && enemy.isAlive();
        Vec3 feet = held && (pulled > 0 || shown >= 1) ? enemy.getPosition(partial) : EdenHarvest.along(center, root.grip().from(), root.grip().slot(), pulled);
        // It tightens when it pulls.
        double tight = Mth.clamp((now - EdenHarvest.GRIP) / 4, 0, 1) * (1 - .6 * Mth.clamp((now - EdenHarvest.GATHERED) / 8, 0, 1));
        Vec3 before = null;
        int light = 0;
        for (int i = 0; i <= Mth.ceil(tip); i++) {
            double along = Math.min(i, tip);
            Vec3 at = point(points, along);
            double thick = Mth.lerp(along / (last + 1.0), .62, .3);
            double wave = Math.sin(along * .55 - now * .5 * (1 - pulled) + seed) * (1 - tight * .7);
            at = at.add(0, thick * .55 + .22 * wave - sink, 0);
            if (shown >= 1 && i >= tip) at = feet.add(0, .25 - sink, 0);
            if (before != null) {
                Vec3 step = at.subtract(before);
                double length = step.length();
                if (length > .02) {
                    if (i % 3 == 1) light = brush.light(at.add(0, .6 + sink, 0));
                    Vec3 middle = before.add(step.scale(.5));
                    var f = Frame.of(middle, step, UP, 1).roll((i * 37 % 7 - 3) * .16);
                    brush.box(f, thick, thick, length * .5 + .12, sprites.bark(), sprites.end(), 0xFFFFFF, light);
                    if (i % 3 == 0) {
                        double turn = i * 2.4 + seed;
                        Vec3 out = f.way(Math.cos(turn), Math.abs(Math.sin(turn)) + .3, .35).normalize();
                        brush.box(Frame.of(middle.add(out.scale(thick + .16)), out, step, 1), .09, .09, .24, sprites.end(), sprites.end(), THORN, light);
                    }
                    if (i % 2 == 0 && sink == 0) {
                        // Sap that runs towards the tree while it pulls.
                        float flow = (float) Math.max(0, Math.sin(along * .5 + now * .55)) * (float) tight;
                        Vec3 up = f.y().scale(thick + .03);
                        if (flow > .02F) glow.line(before.add(up), at.add(up), f.y(), .16, SAP, flow * .8F);
                    }
                }
            }
            before = at;
        }
        // Whoever is inside has to see something.
        boolean inside = enemy != null && enemy == net.minecraft.client.Minecraft.getInstance().getCameraEntity()
                && net.minecraft.client.Minecraft.getInstance().options.getCameraType().isFirstPerson();
        claw(brush, feet.add(0, -sink, 0), now, held ? enemy.getBbWidth() + (inside ? .9 : 0) : .6, held ? enemy.getBbHeight() : 1.8, seed, sprites, brush.light(feet.add(0, .6, 0)));
    }

    private static Vec3 point(Vec3[] points, double at) {
        int i = Math.min((int) at, points.length - 1);
        return i == points.length - 1 ? points[i] : points[i].lerp(points[i + 1], at - i);
    }

    private void claw(EdenBrush brush, Vec3 feet, float now, double wide, double tall, int seed, EdenTreeVoxels.Sprites sprites, int light) {
        var clip = BlenderClip.of("eden", "cosecha");
        if (clip == null) return;
        double radius = Math.min(6, wide * .5 + .38), thick = Mth.clamp(.09 + wide * .09, .13, .5);
        double high = Math.min(tall, 9) * 1.02;
        double[] lengths = {high * .62, high * .42, Math.max(.3, radius * .75)};
        for (int finger = 0; finger < FINGERS; finger++) {
            double angle = finger * Math.TAU / FINGERS + seed * .7;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 at = feet.add(out.scale(radius));
            // The fingers do not close all at once.
            float frame = Math.max(0, now - (finger * 3 % FINGERS) * .35F);
            double bend = 0;
            for (int joint = 0; joint < 3; joint++) {
                var track = clip.part("falange." + (joint + 1));
                if (joint == 0) at = at.add(0, track.at(BlenderClip.Y, frame) / 16 * high / 1.8, 0);
                bend += track.at(BlenderClip.RX, frame);
                Vec3 way = out.scale(-Math.sin(bend)).add(0, Math.cos(bend), 0);
                double length = lengths[joint], w = thick * (1 - joint * .24);
                brush.box(Frame.of(at.add(way.scale(length * .5)), way, out, 1), w, w, length * .5 + w * .5, sprites.bark(), sprites.end(), 0xFFFFFF, light);
                at = at.add(way.scale(length));
            }
        }
    }

    /** The first shot is of the caster, and the others of the foot of the tree. */
    ChronostasisCamera.Shot shot(BlockGetter level, LocalPlayer player, float age, float partial) {
        var clip = BlenderClip.of("eden", "cosecha");
        if (clip == null) return null;
        int end = clip.mark("fin"), second = clip.mark("toma 2"), third = clip.mark("toma 3"), last = clip.mark("toma 4");
        float now = age - plan.start(), left = plan.over() + EdenHarvest.FAREWELL - age;
        // With fewer fruits it is over before, but the end is always the same.
        float finale = end - (plan.over() - plan.start() + EdenHarvest.FAREWELL);
        boolean wide = now >= Math.max(EdenHarvest.FIRST + 4, last - finale);
        float frame = wide ? Mth.clamp(now + finale, last, end) : Math.min(now, last - 1.001F);
        // Between two shots there is a cut, not a frame halfway.
        for (int cut : new int[]{second, third}) if (frame > cut - 1 && frame < cut) frame = cut - 1;
        boolean own = frame < second;
        Vec3 origin = own ? player.getPosition(partial) : stage, z;
        if (own) {
            z = center.subtract(origin).multiply(1, 0, 1).normalize();
            if (z.lengthSqr() < .01) z = outward.reverse();
        } else z = outward;
        Vec3 x = UP.cross(z);
        Vec3 from = place(clip.part("camara"), frame, origin, x, z), to = place(clip.part("mira"), frame, origin, x, z);
        double fov = own ? 58 : frame < third ? 68 : frame < last ? 72 : 66;
        int plane = own ? 1 : frame < third ? 2 : frame < last ? 3 : 4;
        return EdenScene.shot(level, player, from, to, fov, plane, ease(1 - left / HOME));
    }

    private static Vec3 place(BlenderClip.Track track, float frame, Vec3 origin, Vec3 x, Vec3 z) {
        return origin.add(x.scale(track.at(BlenderClip.X, frame) / 16)).add(0, track.at(BlenderClip.Y, frame) / 16, 0).add(z.scale(track.at(BlenderClip.Z, frame) / 16));
    }

    private static float ease(float t) { return ProceduralPlayerPose.inOutSine(t); }
}
