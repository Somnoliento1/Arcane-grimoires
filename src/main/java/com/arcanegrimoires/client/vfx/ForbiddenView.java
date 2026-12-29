package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.ForbiddenForms;
import com.arcanegrimoires.net.ForbiddenCue;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** The mark of the forbidden pages: an ink seal with torn sheets around the caster, and ink bursts where they strike. */
final class ForbiddenView {
    private static final int CAST_LIFE = 30, BURST_LIFE = 20, SHEETS = 9, SPIKES = 16;
    private static final int INK = 0x07040A, PAPER = 0x4A382B, SCORCHED = 0x1E130F, BLOOD = 0xC3122E, EMBER = 0xFF5A4A;

    private record Mark(ForbiddenCue cue, int start, int seed) {
        boolean cast() { return cue.caster() != ForbiddenCue.NOBODY; }
        boolean wound() { return !cue.at().equals(cue.end()) && !cast(); }
        int life() { return cast() ? CAST_LIFE : wound() ? ForbiddenForms.WOUND_TICKS : BURST_LIFE; }
    }

    private static final List<Mark> MARKS = new ArrayList<>();
    private static ClientLevel world;
    private static int tick;
    private static MultiBufferSource.BufferSource buffer;

    private ForbiddenView() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ForbiddenCue.ID, (cue, context) -> {
            select(context.client().level);
            if (world == null || !(cue.radius() > 0 && cue.radius() <= 32)) { return; }
            if (MARKS.size() >= 64) { MARKS.removeFirst(); }
            MARKS.add(new Mark(cue, tick, world.random.nextInt(10000)));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world == null || client.isPaused()) { return; }
            tick++;
            MARKS.removeIf(mark -> tick - mark.start >= mark.life());
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ForbiddenView::render);
    }

    private static void select(ClientLevel level) {
        if (world != level) { MARKS.clear(); world = level; tick = 0; }
    }

    private static void render(WorldRenderContext context) {
        if (MARKS.isEmpty() || world == null || context.world() != world || context.matrixStack() == null) { return; }
        if (buffer == null) { buffer = MultiBufferSource.immediate(new ByteBufferBuilder(16384)); }
        Vec3 eye = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(true);
        PoseStack stack = context.matrixStack();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        // Ink first and light on top: the two layers cannot share a buffer.
        var ink = new ArcaneMesh(stack, buffer.getBuffer(PIGMENT));
        for (Mark mark : MARKS) { draw(mark, ink, true, eye, partial); }
        buffer.endBatch(PIGMENT);
        var light = new ArcaneMesh(stack, buffer.getBuffer(LIGHT));
        for (Mark mark : MARKS) { draw(mark, light, false, eye, partial); }
        buffer.endBatch(LIGHT);
        stack.popPose();
    }

    private static void draw(Mark mark, ArcaneMesh mesh, boolean ink, Vec3 eye, float partial) {
        if (mark.cue.at().distanceToSqr(eye) > 80 * 80) { return; }
        double age = tick - mark.start + partial;
        if (mark.wound()) { wound(mark, mesh, ink, age, eye); return; }
        if (!mark.cast()) { burst(mark, mesh, ink, age, eye); return; }
        var caster = world.getEntity(mark.cue.caster());
        Vec3 feet = caster == null ? mark.cue.at() : caster.getPosition(partial);
        seal(mark, mesh, ink, age, mark.cue.at().add(0, .03, 0));
        sheets(mark, mesh, ink, age, feet, eye);
    }

    /** A pool of ink opens on the ground, with a crown of thorns that turns against the hour. */
    private static void seal(Mark mark, ArcaneMesh mesh, boolean ink, double age, Vec3 center) {
        double open = ease(age / 7), fade = 1 - smooth((age - 18) / (CAST_LIFE - 18));
        double radius = mark.cue.radius() * open, turn = -age * .06;
        float alpha = (float) fade;
        if (ink) {
            mesh.glowDisc(center, EAST, SOUTH, radius * 1.45, INK, alpha * .95F);
            mesh.glowDisc(center, EAST, SOUTH, radius * 1.1, INK, alpha * .8F);
            mesh.ring(center.add(0, .01, 0), EAST, SOUTH, radius, turn, 48, .16, INK, alpha * .95F);
            for (int i = 0; i < 12; i++) {
                double at = turn + TURN * i / 12;
                Vec3 left = ArcaneMesh.radial(center, EAST, SOUTH, radius, at - .09), right = ArcaneMesh.radial(center, EAST, SOUTH, radius, at + .09);
                Vec3 tip = ArcaneMesh.radial(center, EAST, SOUTH, radius * (i % 2 == 0 ? 1.42 : 1.2), at - .16);
                mesh.quad(left, tip, tip, right, INK, alpha * .95F);
            }
            return;
        }
        Vec3 over = center.add(0, .02, 0);
        float glow = alpha * (float) (.75 + .25 * Math.sin(age * .9));
        mesh.ring(over, EAST, SOUTH, radius, turn, 48, .045, BLOOD, glow);
        mesh.ring(over, EAST, SOUTH, radius * .72, -turn * 1.4, 40, .03, mark.cue.color(), glow * .8F);
        // Two crossed triangles that turn apart, with an eye that stays shut in the middle.
        for (int side = 0; side < 2; side++) {
            mesh.ring(over, EAST, SOUTH, radius * .72, (side == 0 ? turn : -turn) + side * Math.PI / 3, 3, .035, BLOOD, glow * .9F);
        }
        for (int i = 0; i < 12; i++) {
            double at = turn + TURN * i / 12;
            Vec3 a = ArcaneMesh.radial(over, EAST, SOUTH, radius * .8, at), b = ArcaneMesh.radial(over, EAST, SOUTH, radius * .93, at + signed(mark.seed + i) * .12);
            mesh.line(a, b, UP, .03, i % 3 == 0 ? EMBER : BLOOD, glow);
        }
        mesh.ring(over, EAST, SOUTH, radius * .24, 0, 24, .03, EMBER, glow);
        mesh.line(over.add(-radius * .24, 0, 0), over.add(radius * .24, 0, 0), UP, .05, EMBER, glow);
    }

    /** Torn sheets climb around the body while the writing on them burns away. */
    private static void sheets(Mark mark, ArcaneMesh mesh, boolean ink, double age, Vec3 feet, Vec3 eye) {
        for (int i = 0; i < SHEETS; i++) {
            int seed = mark.seed + i * 53;
            double life = (age - i * .8) / (15 + 7 * noise(seed));
            if (life <= 0 || life >= 1) { continue; }
            double angle = TURN * i / SHEETS + age * (.13 + .07 * noise(seed + 1)), reach = .85 + .35 * noise(seed + 2) + .3 * life;
            Vec3 at = feet.add(Math.cos(angle) * reach, .15 + (1.7 + .9 * noise(seed + 3)) * ease(life), Math.sin(angle) * reach);
            double tilt = age * (.16 + .16 * noise(seed + 4)) + seed;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), side = new Vec3(-out.z, 0, out.x);
            Vec3 u = side.scale(Math.cos(tilt * .6)).add(out.scale(Math.sin(tilt * .6))).normalize();
            Vec3 v = UP.scale(Math.cos(tilt * .35) * .5 + .7).add(out.scale(Math.sin(tilt) * .55)).normalize();
            float alpha = (float) (Math.min(1, life * 6) * Math.min(1, (1 - life) * 3) * Math.clamp((at.distanceTo(eye) - .5) / .8, 0, 1));
            if (alpha < .02F) { continue; }
            double half = .13, tall = .19 * (1 - .35 * life);
            Vec3 a = at.subtract(u.scale(half)).subtract(v.scale(tall)), b = at.add(u.scale(half)).subtract(v.scale(tall * (.7 + .5 * noise(seed + 6))));
            Vec3 c = at.add(u.scale(half)).add(v.scale(tall)), d = at.subtract(u.scale(half)).add(v.scale(tall * (.75 + .4 * noise(seed + 7))));
            if (ink) {
                int burnt = VolumeMesh.blend(PAPER, SCORCHED, life);
                mesh.coloredQuad(a, b, c, d, SCORCHED, burnt, burnt, VolumeMesh.blend(burnt, SCORCHED, .5), alpha);
                // The edge that is burning. Added light would turn it white against the sky.
                mesh.line(a, b, u.cross(v), .016 + .02 * life, VolumeMesh.blend(EMBER, 0xFF9A3C, life), alpha);
                continue;
            }
            Vec3 normal = u.cross(v);
            for (int line = 0; line < 4; line++) {
                Vec3 row = at.add(v.scale(tall * (.55 - .36 * line)));
                double length = half * (.45 + .4 * noise(seed + 11 + line));
                mesh.line(row.subtract(u.scale(half * .75)), row.add(u.scale(length)), normal, .02, BLOOD, alpha * .95F);
            }
        }
    }

    /** A black gash with raw edges that breathes, and heals from its ends when its time is over. */
    private static void wound(Mark mark, ArcaneMesh mesh, boolean ink, double age, Vec3 eye) {
        int sections = 44;
        double open = ease(age / 6), heal = smooth((age - (ForbiddenForms.WOUND_TICKS - 14)) / 14);
        Vec3 from = mark.cue.at(), way = mark.cue.end().subtract(from), side = perpendicular(way.normalize());
        Vec3 up = way.normalize().cross(side).scale(-1);
        Vec3 beforeTop = null, beforeLow = null;
        for (int i = 0; i <= sections; i++) {
            double t = i / (double) sections;
            double lips = Math.pow(Math.sin(Math.PI * Math.min(1, t * open)), .45) * (1 - heal) * mark.cue.radius() * (.8 + .2 * Math.sin(age * .28 + i * .9));
            Vec3 middle = from.add(way.scale(t * open)).add(side.scale(.10 * signed(mark.seed + i)));
            Vec3 top = middle.add(up.scale(lips * (.7 + .6 * noise(mark.seed + i * 3)))).add(side.scale(lips * .5));
            Vec3 low = middle.subtract(up.scale(lips * (.7 + .6 * noise(mark.seed + i * 5)))).subtract(side.scale(lips * .5));
            if (beforeTop != null) {
                if (ink) {
                    mesh.quad(beforeTop, beforeLow, low, top, INK, .93F);
                } else {
                    float glow = (float) ((1 - heal) * (.75 + .25 * Math.sin(age * .5 + i)));
                    Vec3 normal = eye.subtract(middle).normalize();
                    mesh.line(beforeTop, top, normal, .07, BLOOD, glow);
                    mesh.line(beforeLow, low, normal, .07, BLOOD, glow);
                    if (i % 4 == 0) { mesh.line(top, low, normal, .025, mark.cue.color(), glow * .8F); }
                }
            }
            beforeTop = top;
            beforeLow = low;
        }
    }

    /** Ink spills out in spikes and a red thread opens as far as the blow. */
    private static void burst(Mark mark, ArcaneMesh mesh, boolean ink, double age, Vec3 eye) {
        double open = ease(age / 8), fade = 1 - smooth((age - 5) / (BURST_LIFE - 5));
        double radius = mark.cue.radius() * open;
        Vec3 center = mark.cue.at();
        float alpha = (float) (fade * Math.clamp((center.distanceTo(eye) - .8) / 1.5, .25, 1));
        if (ink) {
            Vec3 view = eye.subtract(center).normalize(), u = perpendicular(view), v = view.cross(u);
            mesh.glowDisc(center, u, v, Math.min(2.2, mark.cue.radius() * .7) * (.4 + .6 * open), INK, alpha * .9F);
            mesh.ring(center, EAST, SOUTH, radius, 0, 48, .10 + .05 * mark.cue.radius() * (1 - open), INK, alpha * .9F);
            for (int i = 0; i < SPIKES; i++) {
                int seed = mark.seed + i * 31;
                Vec3 way = new Vec3(signed(seed), .15 + .75 * noise(seed + 1), signed(seed + 2)).normalize();
                double far = Math.min(3.2, mark.cue.radius()) * (.45 + .5 * noise(seed + 3)) * open;
                Vec3 root = center.add(way.scale(far * .25)), tip = center.add(way.scale(far));
                Vec3 across = way.cross(eye.subtract(center)).normalize().scale((.10 + .10 * noise(seed + 4)) * fade);
                mesh.quad(root.subtract(across), tip, tip, root.add(across), INK, alpha * .95F);
            }
            return;
        }
        mesh.ring(center.add(0, .02, 0), EAST, SOUTH, radius, 0, 56, .055, BLOOD, alpha * .95F);
        mesh.ring(center.add(0, .02, 0), EAST, SOUTH, radius * .86, 0, 48, .03, mark.cue.color(), alpha * .7F);
        for (int i = 0; i < 10; i++) {
            int seed = mark.seed + i * 71;
            double angle = noise(seed) * TURN;
            Vec3 from = ArcaneMesh.radial(center, EAST, SOUTH, radius * .5, angle).add(0, .1, 0);
            Vec3 to = ArcaneMesh.radial(center, EAST, SOUTH, radius * .95, angle).add(0, .5 * noise(seed + 1) * fade, 0);
            mesh.line(from, to, eye.subtract(from).normalize(), .035, EMBER, alpha * .8F);
        }
    }
}
