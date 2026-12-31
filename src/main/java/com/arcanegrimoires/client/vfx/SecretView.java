package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.SecretArts;
import com.arcanegrimoires.net.SecretCue;
import com.arcanegrimoires.secret.Secret;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;
import java.util.function.IntFunction;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/**
 * The ninth techniques. Their big pieces are built out of blocks and their light is painted over them. How the pieces move
 * is animated in Blender (blender/novena.py, see {@link NinthClip}) around the ages of the blows of {@link Secret}, so the
 * picture and the damage agree. Here they are only dressed.
 */
final class SecretView {
    private static final double FAR = 150 * 150, LIFT = .06;
    private static final int WHITE = 0xFFFFFF, INK = 0x08050C;

    private static final class Act {
        final SecretCue cue;
        final Secret secret;
        final Vec3 at, ahead, right;
        final int start, seed, light, color;
        /** What the ground around is made of, for whatever is torn from it. */
        final BlockState[] soil = new BlockState[6];
        /** The lance once it has left: where from and where to. */
        Vec3 muzzle, end;
        /** The skeleton on this frame. */
        NinthClip.Stand stand;

        Act(SecretCue cue, ClientLevel world) {
            this.cue = cue;
            secret = cue.secret();
            at = cue.at();
            Vec3 way = cue.at().subtract(cue.from()).multiply(1, 0, 1);
            var caster = world.getEntity(cue.caster());
            ahead = way.lengthSqr() > .5 ? way.normalize() : caster == null ? SOUTH : Vec3.directionFromRotation(0, caster.getYRot());
            right = ahead.cross(UP);
            start = tick;
            seed = world.random.nextInt(9000);
            color = secret.grimoire().color;
            light = LevelRenderer.getLightColor(world, BlockPos.containing(at.add(0, 1.2, 0)));
            for (int i = 0; i < soil.length; i++) {
                BlockState found = world.getBlockState(BlockPos.containing(at.add(3 * signed(seed + i), -.6, 3 * signed(seed + i * 7))));
                soil[i] = found.isAir() || !found.getFluidState().isEmpty() ? Blocks.STONE.defaultBlockState() : found;
            }
        }

        /** Ticks since a blow landed; negative before it. */
        double since(int blow, double age) { return age - secret.blow(blow); }
        Vec3 spot(double side, double up, double front) { return at.add(right.scale(side)).add(0, up, 0).add(ahead.scale(front)); }
        Vec3 polar(double radius, double angle, double up) { return at.add(Math.cos(angle) * radius, up, Math.sin(angle) * radius); }
        NinthClip.Bone bone(String name) { return stand.bone(name, at, right, ahead, UP); }
        /** Never darker than a lit room, so that nothing is lost at night. */
        int lit(int least) { return LightTexture.pack(Math.max(least, LightTexture.block(light)), LightTexture.sky(light)); }
    }

    /** Where a piece built of blocks stands: its three axes, which must be square to each other. */
    private record Frame(Vec3 origin, Vec3 x, Vec3 y, Vec3 z, Quaternionf turn) {
        static Frame of(Vec3 origin, Vec3 x, Vec3 y) {
            Vec3 z = x.cross(y);
            return new Frame(origin, x, y, z, new Quaternionf().setFromNormalized(new Matrix3f((float) x.x, (float) x.y, (float) x.z,
                    (float) y.x, (float) y.y, (float) y.z, (float) z.x, (float) z.y, (float) z.z)));
        }
        /** A piece of blocks that stands along the bone. */
        static Frame of(NinthClip.Bone bone) { return of(bone.origin(), bone.x(), bone.z()); }
        Vec3 at(double a, double b, double c) { return origin.add(x.scale(a)).add(y.scale(b)).add(z.scale(c)); }
    }

    private static final List<Act> ACTS = new ArrayList<>();
    private static ClientLevel world;
    private static int tick;
    private static MultiBufferSource.BufferSource solids, quads, inks, lights;
    private static List<Vec3> moon;
    // Only while a frame is being drawn.
    private static PoseStack stack;
    private static ArcaneMesh solid, ink, light;
    private static AshFire fire;
    private static Vec3 eye = Vec3.ZERO;

    private SecretView() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SecretCue.ID, (cue, context) -> {
            select(context.client().level);
            if (world == null) { return; }
            if (cue.part() == 0) {
                ACTS.removeIf(act -> act.cue.caster() == cue.caster() && act.secret == cue.secret());
                ACTS.add(new Act(cue, world));
                gesture(cue);
                return;
            }
            for (Act act : ACTS) {
                if (act.cue.caster() == cue.caster() && act.secret == cue.secret() && cue.part() != SecretCue.STOP) {
                    act.muzzle = cue.from();
                    act.end = cue.at();
                }
            }
            if (cue.part() == SecretCue.STOP) { drop(cue.caster(), null, 5); }
            if (cue.part() == SecretCue.STOP) { ACTS.removeIf(act -> act.cue.caster() == cue.caster() && act.secret == cue.secret()); }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world == null || client.isPaused()) { return; }
            tick++;
            ACTS.removeIf(act -> tick - act.start >= act.secret.ticks);
        });
        WorldRenderEvents.AFTER_TRANSLUCENT.register(SecretView::render);
    }

    /** What the caster does with the arms, animated in blender/novena_gestos.py. */
    private static void gesture(SecretCue cue) {
        var pose = SpellPose.ninth(cue.secret());
        drop(cue.caster(), pose, 3);
        if (pose != null && world.getEntity(cue.caster()) instanceof AbstractClientPlayer caster) { pose.play(caster, 0); }
    }

    /** Any other technique makes the caster let go of the gesture, not of what it called. */
    static void drop(int player, SpellPose except, int ticks) {
        if (world == null || !(world.getEntity(player) instanceof AbstractClientPlayer caster)) { return; }
        for (var other : SpellPose.NINTH) { if (other != except) { other.end(caster, ticks); } }
    }

    private static void select(ClientLevel level) {
        if (world != level) { ACTS.clear(); world = level; tick = 0; }
    }

    static Vec3 shake(Vec3 position, float partial) {
        Vec3 sum = Vec3.ZERO;
        for (Act act : ACTS) {
            double age = tick - act.start + partial, power = 0;
            Vec3 heart = act.secret == Secret.CRIMSON_LIGHTNING && act.end != null && act.end.distanceToSqr(position) < act.at.distanceToSqr(position) ? act.end : act.at;
            double near = Math.max(0, 1 - position.distanceTo(heart) / 64);
            for (int i = 0; i < act.secret.blows(); i++) {
                double since = act.since(i, age);
                boolean last = i == act.secret.blows() - 1;
                if (since >= 0) { power += (last || act.secret.blows() < 4 ? 3.4 : 1.1) * Math.exp(-since * .24); }
            }
            if (act.secret == Secret.SOVEREIGN_GRAVITY && age < 70) { power += .5 * age / 70; }
            if (act.secret == Secret.PRIMORDIAL_STONE && age < 26) { power += .4; }
            power *= near;
            sum = sum.add(Math.sin(age * 2.3) * power * .6, Math.cos(age * 2.9) * power, 0);
        }
        return sum;
    }

    private static void render(WorldRenderContext context) {
        if (ACTS.isEmpty() || world == null || context.world() != world || context.matrixStack() == null) { return; }
        if (solids == null) {
            solids = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
            quads = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));
            inks = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));
            lights = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 16));
        }
        eye = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(true);
        stack = context.matrixStack();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        fire = new AshFire(stack, type -> (type == PIGMENT ? inks : type == LIGHT ? lights : quads).getBuffer(type), eye);
        solid = fire.solid;
        ink = fire.pigment;
        light = fire.light;
        for (Act act : ACTS) {
            if (act.at.distanceToSqr(eye) > FAR && act.cue.from().distanceToSqr(eye) > FAR) { continue; }
            double age = tick - act.start + partial;
            var clip = NinthClip.of(act.secret);
            if (clip == null) { continue; }
            act.stand = clip.at(age);
            switch (act.secret) {
                case ASH_FLAME -> bird(act, age);
                case CUTTING_GALE -> brokenSky(act, age);
                case PRIMORDIAL_STONE -> hands(act, age);
                case ABYSSAL_TIDES -> kraken(act, age);
                case CRIMSON_LIGHTNING -> lance(act, age, partial);
                case THORNWOOD -> rose(act, age);
                case ETERNAL_WINTER -> cathedral(act, age);
                case PHANTOM_STEEL -> sword(act, age);
                case SHADOW_ECLIPSE -> jaws(act, age);
                case ETERNAL_CLOCK -> clock(act, age);
                case SOVEREIGN_GRAVITY -> moon(act, age);
                case STELLAR_VOID -> {}
            }
        }
        // Whatever has a body goes first, then what stains and at last what shines.
        solids.endBatch();
        quads.endBatch();
        inks.endBatch();
        lights.endBatch();
        fire = null;
        solid = ink = light = null;
        stack.popPose();
        stack = null;
    }

    // ---------- bricks ----------

    private static double step(double from, double to, double age) { return smooth((age - from) / (to - from)); }

    private static void block(Frame frame, BlockState state, double a, double b, double c, double size, int lit) {
        cube(frame.at(a, b, c), frame.turn, state, size, size, size, lit);
    }

    private static void cube(Vec3 center, Quaternionf turn, BlockState state, double sx, double sy, double sz, int lit) {
        if (sx < .02 || sy < .02 || sz < .02) { return; }
        stack.pushPose();
        stack.translate(center.x, center.y, center.z);
        stack.mulPose(turn);
        stack.scale((float) sx, (float) sy, (float) sz);
        stack.translate(-.5, -.5, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, stack, solids, lit, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }

    /** A box of blocks, without the ones that nobody could see. Its corner is the middle of the first one. */
    private static void box(Frame frame, IntFunction<BlockState> dress, double x, double y, double z, int w, int h, int d, int lit) {
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < h; j++) {
                for (int k = 0; k < d; k++) {
                    if (i > 0 && i < w - 1 && j > 0 && j < h - 1 && k > 0 && k < d - 1) { continue; }
                    block(frame, dress.apply(i * 31 + j * 17 + k * 7), x + i, y + j, z + k, 1, lit);
                }
            }
        }
    }

    /** A smooth line through all the points. @param t from 0 to 1 */
    private static Vec3 through(Vec3[] points, double t) {
        double run = Math.clamp(t, 0, 1) * (points.length - 1);
        int i = Math.min((int) run, points.length - 2);
        double f = run - i;
        Vec3 b = points[i], c = points[i + 1], a = i > 0 ? points[i - 1] : b.scale(2).subtract(c), d = i + 2 < points.length ? points[i + 2] : c.scale(2).subtract(b);
        return b.scale(2).add(c.subtract(a).scale(f)).add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(f * f))
                .add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(f * f * f)).scale(.5);
    }

    private static Quaternionf spin(int seed, double age) {
        return new Quaternionf().rotationYXZ((float) (seed + age * .3 * signed(seed + 1)), (float) (age * .25 * signed(seed + 2)), (float) (seed * 2.1));
    }

    /** Pieces of the ground thrown up by a blow. */
    private static void debris(Act act, Vec3 from, double since, int count, double force, int seed) {
        if (since < 0 || since > 34) { return; }
        for (int i = 0; i < count; i++) {
            int id = act.seed + seed + i * 13;
            double angle = noise(id) * TURN, speed = force * (.10 + .22 * noise(id + 1));
            Vec3 at = AshFire.fall(from, new Vec3(Math.cos(angle) * speed, force * (.22 + .28 * noise(id + 2)), Math.sin(angle) * speed), since, .028);
            double size = (.35 + .5 * noise(id + 3)) * (1 - step(24, 34, since));
            if (at.y < act.at.y - 1.5) { continue; }
            cube(at, spin(id, since), act.soil[i % act.soil.length], size, size, size, act.lit(4));
        }
    }

    /** A circle that opens on the ground and dies. */
    private static void shock(Vec3 center, double since, double life, double reach, int dark, int bright) {
        if (since < 0 || since > life) { return; }
        double open = ease(since / life), radius = reach * open;
        float alpha = (float) Math.pow(1 - since / life, 1.3);
        Vec3 at = center.add(0, LIFT, 0);
        band(ink, at, Math.max(0, radius - 2.2), radius, dark, 0, alpha * .75F);
        band(light, at, Math.max(0, radius - 1.2), radius, bright, 0, alpha * .8F);
        light.ring(at, EAST, SOUTH, radius, 0, 64, .22, bright, alpha);
        // The wall of dust that goes with it.
        int sides = 40;
        for (int i = 0; i < sides; i++) {
            Vec3 a = ArcaneMesh.radial(at, EAST, SOUTH, radius, TURN * i / sides), b = ArcaneMesh.radial(at, EAST, SOUTH, radius, TURN * (i + 1) / sides);
            double high = (1.2 + 1.4 * noise(i)) * alpha;
            ink.gradient(a, b, b.add(0, high, 0), a.add(0, high, 0), dark, alpha * .5F, dark, 0);
        }
    }

    private static void band(ArcaneMesh mesh, Vec3 center, double inner, double outer, int color, float inside, float outside) {
        int sides = 56;
        for (int i = 0; i < sides; i++) {
            double a = TURN * i / sides, b = TURN * (i + 1) / sides;
            mesh.shaded(ArcaneMesh.radial(center, EAST, SOUTH, inner, a), color, inside, ArcaneMesh.radial(center, EAST, SOUTH, inner, b), color, inside,
                    ArcaneMesh.radial(center, EAST, SOUTH, outer, b), color, outside, ArcaneMesh.radial(center, EAST, SOUTH, outer, a), color, outside);
        }
    }

    /** A disc with a body in the middle that fades towards its edge. */
    private static void pool(Act act, double radius, int color, float alpha) { band(ink, act.at.add(0, LIFT, 0), 0, radius, color, alpha, 0); band(ink, act.at.add(0, LIFT, 0), 0, radius * .75, color, alpha, alpha * .5F); }

    /** What is going to be hit, for whoever wants to leave. */
    private static void warning(Act act, double age, double until, int color) {
        if (age >= until) { return; }
        float alpha = (float) (Math.min(1, age / 5) * (.65 + .35 * Math.sin(age * .7)));
        Vec3 at = act.at.add(0, LIFT, 0);
        ink.ring(at, EAST, SOUTH, act.secret.radius, 0, 72, .34, INK, alpha * .6F);
        ink.ring(at.add(0, .01, 0), EAST, SOUTH, act.secret.radius, 0, 72, .16, color, alpha);
        light.ring(at.add(0, .02, 0), EAST, SOUTH, act.secret.radius * Math.min(1, age / until), 0, 64, .08, color, alpha);
    }

    /** A crooked line, different every two ticks. */
    private static void jag(Vec3 from, Vec3 to, double wild, int joints, double width, int dark, int bright, float alpha, int seed) {
        Vec3 way = to.subtract(from).normalize(), u = perpendicular(way), v = way.cross(u), last = from;
        int beat = seed + tick / 2 * 97;
        for (int i = 1; i <= joints; i++) {
            Vec3 next = i == joints ? to : from.lerp(to, i / (double) joints).add(u.scale(wild * signed(beat + i * 5))).add(v.scale(wild * signed(beat + i * 11)));
            Vec3 face = eye.subtract(last).normalize();
            ink.line(last, next, face, width * 2.6, dark, alpha * .6F);
            ink.line(last, next, face, width * 1.2, bright, alpha * .9F);
            light.line(last, next, face, width * 2, bright, alpha * .6F);
            light.line(last, next, face, width * .6, WHITE, alpha);
            last = next;
        }
    }

    private static void halo(Vec3 center, double radius, int color, float alpha) {
        Vec3 view = eye.subtract(center).normalize(), u = perpendicular(view);
        light.glowDisc(center, u, view.cross(u), radius, color, alpha);
    }

    // ---------- Ash Flame: Bird of the End ----------

    private static void bird(Act act, double age) {
        Vec3 nest = act.cue.from(), target = act.at;
        double fallen = act.since(0, age);
        // The ground it flew over keeps burning.
        for (int i = 0; i < 26; i++) {
            double when = Secret.BIRD_LEAVES + 8 + i * (Secret.BIRD_CLIMBS - Secret.BIRD_LEAVES - 8) / 26.0, burning = age - when;
            if (burning < 0 || burning > 46) { continue; }
            Vec3 over = Secret.bird(when, nest, target);
            double floor = nest.y + (target.y - nest.y) * Math.clamp(over.subtract(nest).dot(act.ahead) / Math.max(1, target.subtract(nest).dot(act.ahead)), 0, 1);
            for (int side = -2; side <= 2; side++) {
                Vec3 at = new Vec3(over.x, floor, over.z).add(act.right.scale(side * 2.4 + signed(i * 5 + side) * .9));
                fire.tongue(at, UP, (1.9 - .3 * Math.abs(side)) * Math.min(1, burning / 5) * (1 - step(24, 46, burning)), .8, i * 7 + side, age, .8, 1);
            }
        }
        if (age < 34) {
            fire.disc(nest.add(act.ahead.scale(-3)).add(0, LIFT, 0), EAST, SOUTH, 4.5 * ease(age / 12), .55, (1 - step(18, 34, age)) * .9);
            fire.crown(nest.add(act.ahead.scale(-3)), EAST, SOUTH, UP, 3 * ease(age / 10), 14, 2.4 * (1 - step(16, 34, age)), .7, .3, age, .75, 1);
        }
        if (fallen < 0) { plumage(act, age, nest, target); return; }
        // The fall: a column, a crown that opens and embers.
        double open = ease(fallen / 16), fade = 1 - step(14, 36, fallen);
        fire.shock(target.add(0, LIFT, 0), EAST, SOUTH, act.secret.radius * open, 4, .85, fade);
        fire.shock(target.add(0, 1, 0), EAST, SOUTH, act.secret.radius * 1.2 * ease(fallen / 24), 2, .6, fade * .6);
        fire.scorch(target.add(0, LIFT * .7, 0), EAST, SOUTH, act.secret.radius * .8, act.seed, fade * .8);
        fire.glow(target.add(0, 2.5, 0), 11 * open * (1 - step(2, 16, fallen)), .95, 1 - step(2, 16, fallen));
        fire.crown(target, EAST, SOUTH, UP, act.secret.radius * .85 * open, 30, 4.6 * fade, 1.5, .35, age, .8, fade);
        fire.crown(target, EAST, SOUTH, UP, act.secret.radius * .45 * open, 18, 7.5 * fade, 1.9, .2, age + 9, .92, fade);
        fire.tongue(target, UP, 19 * fade, 5, 3, age, 1, fade);
        for (int i = 0; i < 50; i++) {
            Vec3 way = new Vec3(signed(i) * .5, .35 + .5 * noise(i + 60), signed(i + 90) * .5);
            fire.ember(AshFire.fall(target.add(0, 1, 0), way, fallen, .013), .13, .9 - fallen * .015, fade);
        }
        debris(act, target, fallen, 26, 1.7, 0);
    }

    private static void plumage(Act act, double age, Vec3 nest, Vec3 target) {
        Vec3 body = Secret.bird(age, nest, target);
        Vec3 way = Secret.bird(age + .4, nest, target).subtract(Secret.bird(age - .4, nest, target));
        // While it rises it already looks ahead.
        Vec3 front = way.normalize().scale(step(14, 26, age)).add(act.ahead.scale(1.001 - step(14, 26, age))).normalize();
        Vec3 path = body;
        java.util.function.Function<String, NinthClip.Bone> bones = name -> act.stand.bone(name, path, act.right, front, act.right.cross(front).normalize());
        NinthClip.Bone trunk = bones.apply("cuerpo"), nape = bones.apply("cuello"), skull = bones.apply("cabeza");
        double grown = trunk.size().z, span = Secret.BIRD_SPAN * grown;
        body = trunk.origin();
        fire.strip(t -> trunk.at(0, 3 - 6.2 * t, .5 * Math.sin(t * 5 - age * .3)), 10, t -> grown * 3 * Math.pow(Math.sin(Math.PI * (.10 + .84 * t)), .8), t -> 1 - .45 * t, t -> 1);
        Vec3[] throat = {trunk.at(0, 1.6, .2), nape.origin(), nape.at(0, 1.4, .75), skull.origin()};
        fire.strip(t -> through(throat, t), 9, t -> grown * (1.5 - .75 * t), t -> 1, t -> 1);
        Vec3 head = skull.origin(), beak = skull.y(), crest = skull.z();
        fire.strip(t -> skull.at(0, 1.7 * t, -.5 * t * t), 4, t -> grown * .95 * (1 - t), t -> .55 - .2 * t, t -> 1);
        for (int i = 0; i < 4; i++) { fire.tongue(skull.at(0, -.4 * i, 0), crest.subtract(beak.scale(.8)), grown * 1.7, .45, i, age, .85, 1); }
        for (int hand = -1; hand <= 1; hand += 2) {
            double out = hand;
            solid.quad(skull.at(.3 * out, 0, .12), skull.at(.34 * out, .3, 0), skull.at(.3 * out, 0, -.12), skull.at(.34 * out, -.3, 0), WHITE, 1);
            String wing = hand > 0 ? "ala.R." : "ala.L.";
            NinthClip.Bone[] joints = {bones.apply(wing + 0), bones.apply(wing + 1), bones.apply(wing + 2)};
            Vec3[] line = {joints[0].origin(), joints[1].origin(), joints[2].origin(), joints[2].at(2.9 * out, 0, 0)};
            fire.strip(q -> through(line, q), 14, q -> grown * (1.7 - 1.0 * q), q -> 1 - .25 * q, q -> 1);
            for (int feather = 0; feather < 15; feather++) {
                // Each feather hangs from the piece of the wing where it grows, and turns a little towards the next one.
                double q = (feather + .5) / 15, length = grown * (2.3 + 2.8 * Math.pow(q, .8)), piece = Math.clamp(q * 3 - .5, 0, 2);
                NinthClip.Bone near = joints[(int) piece], far = joints[Math.min(2, (int) piece + 1)];
                double mix = piece - (int) piece;
                Vec3 back = near.y().scale(mix - 1).subtract(far.y().scale(mix)), along = near.x().scale(1 - mix).add(far.x().scale(mix)).scale(out), high = near.z().scale(1 - mix).add(far.z().scale(mix));
                Vec3 root = through(line, q), lay = back.add(along.scale(.15 + .8 * q * q)).normalize();
                fire.strip(t -> root.add(lay.scale(length * t)).add(high.scale(.25 * Math.sin(age * .6 + t * 4 + q * 9) * t)), 5, t -> grown * 1.15 * Math.pow(1 - t, .6), t -> .86 - .55 * t, t -> 1 - .35 * t);
            }
        }
        NinthClip.Bone first = bones.apply("cola.0"), last = bones.apply("cola.2");
        Vec3[] train = {trunk.at(0, -1.6, 0), first.origin(), bones.apply("cola.1").origin(), last.origin(), last.at(0, -3.6, 0)};
        for (int plume = -2; plume <= 2; plume++) {
            double lean = plume * .22;
            fire.strip(t -> through(train, t).add(last.x().scale(grown * 7 * lean * t)).add(last.z().scale(grown * .4 * Math.sin(age * .35 - t * 4 + lean) * t)), 12,
                    t -> grown * (.55 + .8 * Math.sin(Math.PI * t)), t -> .85 - .5 * t, t -> 1 - .6 * t);
        }
        fire.glow(body, 5 * grown, .7, .28);
        for (int i = 0; i < 24; i++) {
            double life = (age * .06 + noise(i)) % 1;
            fire.ember(path.subtract(front.scale(life * 9)).add(act.right.scale(signed(i + 5) * span * .8)).add(0, signed(i + 9) * 1.5 - life * 2, 0), .11, .8 - .5 * life, 1 - life);
        }
    }

    // ---------- Cutting Gale: Eye of the Broken Sky ----------

    private static void brokenSky(Act act, double age) {
        int stop = 88, first = act.secret.blow(0);
        double grown = ease(age / 26), turn = Math.min(age, stop) * .26, last = act.since(act.secret.blows() - 1, age);
        float fade = (float) (1 - step(0, 10, last)), hush = (float) (1 - .6 * step(stop, stop + 5, age));
        warning(act, age, 24, act.color);
        for (int i = 0; i < 16 && fade > 0; i++) {
            int id = act.seed + i * 19;
            double high = 1 + 15 * noise(id), wide = 5 + 9 * noise(id + 1), from = noise(id + 2) * TURN + turn * (1.25 - wide * .04), arc = 1.6 + 1.6 * noise(id + 3);
            DoubleFunction<Vec3> path = t -> act.polar(wide * grown * (.75 + .035 * high), from + arc * t, high * grown + 1.2 * t);
            Vec3 normal = i % 3 == 0 ? UP : act.polar(1, from + arc * .5, 0).subtract(act.at);
            ink.ribbon(path, 9, normal, 1.5, 0x5FA594, 0xEAFFF6, .55F * fade * hush);
            light.ribbon(path, 9, normal, .9, 0x3C7D6C, 0xBFF5E0, .5F * fade * hush);
        }
        // The eye over everybody: it opens with the wind and looks down while everything is still.
        NinthClip.Bone look = act.bone("ojo"), iris = act.bone("iris"), pupil = act.bone("pupila");
        Vec3 sky = look.origin();
        double lid = act.bone("parpado").size().x;
        for (int i = 0; i < 40 && lid > .01; i++) {
            double a = Math.PI * i / 40, b = Math.PI * (i + 1) / 40;
            for (int half = -1; half <= 1; half += 2) {
                Vec3 p = eyelid(look, a, half, lid), q = eyelid(look, b, half, lid);
                ink.line(p, q, UP, .75, 0x1E4A44, .9F);
                light.line(p, q, UP, .5, 0xCFF5E4, .9F);
                ink.shaded(p, 0xDFFFF2, .30F, q, 0xDFFFF2, .30F, sky, 0xDFFFF2, .05F, sky, 0xDFFFF2, .05F);
            }
        }
        // It never comes out of the lids: when they close, it is squeezed between them.
        double squeeze = Math.min(1, lid * 1.1);
        float bright = (float) Math.min(1, lid * 3);
        for (double r : new double[]{3.6, 2.7, 1.2}) {
            boolean hole = r < 2;
            Vec3 middle = hole ? pupil.origin() : iris.origin();
            double size = r * (hole ? pupil.size().x : iris.size().x);
            ink.ring(middle, look.x(), look.y().scale(squeeze), size, -iris.angle(), 40, .5, hole ? INK : 0x3F8C7C, .95F * bright);
            light.ring(middle, look.x(), look.y().scale(squeeze), size, -iris.angle(), 40, .22, 0xEAFFF6, .8F * bright);
        }
        // What the wind has torn from the ground stops in the air, too.
        for (int i = 0; i < 34 && last < 26; i++) {
            int id = act.seed + i * 23;
            double wide = 4 + 10 * noise(id), angle = noise(id + 1) * TURN + turn * (1.3 - wide * .05), high = (1 + 11 * noise(id + 2)) * ease((age - i * .4) / 30);
            Vec3 at = act.polar(wide, angle, high);
            if (last > 0) { at = AshFire.fall(at, at.subtract(act.at).multiply(1, 0, 1).normalize().scale(.5), last, .03); }
            double size = (.3 + .5 * noise(id + 3)) * Math.min(1, age / 12) * (1 - step(16, 26, last));
            if (at.y > act.at.y - 1) { cube(at, spin(id, Math.min(age, stop) + Math.max(0, last)), act.soil[i % 6], size, size, size, act.lit(4)); }
        }
        // Seven cuts. Each one leaves its scar open for a moment.
        for (int cut = 0; cut < act.secret.blows(); cut++) {
            double since = act.since(cut, age) + 1;
            boolean great = cut == act.secret.blows() - 1;
            if (since < 0 || since > 16) { continue; }
            int id = act.seed + cut * 41;
            double angle = cut * 2.4 + noise(id), slope = great ? 0 : signed(id + 1) * .8, reach = (great ? 24 : 18) * ease(since / 2.5), thick = (great ? 1.1 : .6) * Math.pow(1 - since / 16, 1.4);
            Vec3 way = new Vec3(Math.cos(angle) * Math.cos(slope), Math.sin(slope), Math.sin(angle) * Math.cos(slope));
            Vec3 middle = act.at.add(3 * signed(id + 2), great ? 2.2 : 3.5 + 2 * signed(id + 3), 3 * signed(id + 4));
            Vec3 across = way.cross(eye.subtract(middle)).normalize();
            sliver(ink, middle, way, across, reach * 1.02, thick * 2.1, 0x12332E, .85F);
            sliver(ink, middle, way, across, reach, thick, WHITE, 1);
            sliver(light, middle, way, across, reach, thick * 2.6, act.color, .8F);
        }
        if (age >= first) { shock(act.at, last, 18, act.secret.radius + 4, 0x3F8C7C, 0xDFFFF2); }
    }

    private static Vec3 eyelid(NinthClip.Bone look, double a, int half, double lid) {
        return look.at(-7.5 * Math.cos(a), 0, 0).add(look.y().scale(half * 4.4 * lid * Math.sin(a)));
    }

    /** A line that is thick in the middle and sharp at both ends. */
    private static void sliver(ArcaneMesh mesh, Vec3 middle, Vec3 way, Vec3 across, double reach, double thick, int color, float alpha) {
        mesh.quad(middle.subtract(way.scale(reach)), middle.add(across.scale(thick * .5)), middle.add(way.scale(reach)), middle.subtract(across.scale(thick * .5)), color, alpha);
    }

    // ---------- Primordial Stone: Hands of the Titan ----------

    private static void hands(Act act, double age) {
        int clap = act.secret.blow(0), smash = act.secret.blow(1);
        warning(act, age, clap, act.color);
        IntFunction<BlockState> rock = id -> (noise(act.seed + id) < .16 ? Blocks.HONEYCOMB_BLOCK : noise(act.seed + id) < .5 ? Blocks.DEEPSLATE_BRICKS
                : noise(act.seed + id) < .72 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.POLISHED_DEEPSLATE).defaultBlockState();
        IntFunction<BlockState> amber = id -> (id % 2 == 0 ? Blocks.HONEYCOMB_BLOCK : Blocks.RAW_GOLD_BLOCK).defaultBlockState();
        int lit = act.lit(8);
        for (int side = -1; side <= 1; side += 2) {
            String tag = side > 0 ? "R" : "L";
            NinthClip.Bone palm = act.bone("palma." + tag);
            Frame hand = Frame.of(palm.origin(), palm.y(), palm.z());
            // The palm looks to the middle, which is this way along its third axis.
            int in = -side;
            box(hand, rock, -1, -3, -.5, 3, 6, 2, lit);
            box(hand, amber, -2, 3, -.5, 5, 1, 2, lit);
            box(hand, rock, -2, 4, -.5, 5, 5, 2, lit);
            for (int finger = 0; finger < 4; finger++) {
                double length = finger == 0 || finger == 3 ? 1.35 : 1.7;
                for (int joint = 0; joint < 3; joint++) {
                    NinthClip.Bone bone = act.bone("dedo." + tag + "." + finger + "." + joint);
                    Frame phalanx = Frame.of(bone.origin(), bone.y(), bone.z());
                    double wide = 1.28 - .08 * joint;
                    cube(phalanx.at(0, length * .5, 0), phalanx.turn, (joint == 1 ? amber : rock).apply(finger * 5 + joint * 3), wide, length * 1.08, wide, lit);
                    // The knuckle.
                    if (joint < 2) { cube(phalanx.at(0, length, 0), phalanx.turn, rock.apply(finger * 7 + joint), wide * 1.12, .5, wide * 1.12, lit); }
                }
            }
            for (int joint = 0; joint < 2; joint++) {
                NinthClip.Bone bone = act.bone("pulgar." + tag + "." + joint);
                Vec3 way = bone.y().scale(.5).add(bone.z().scale(.866));
                Frame phalanx = Frame.of(bone.origin(), bone.y().scale(.866).subtract(bone.z().scale(.5)), way);
                cube(phalanx.at(0, 1, 0), phalanx.turn, rock.apply(joint * 9 + 2), 1.35 - .1 * joint, 2.3, 1.35 - .1 * joint, lit);
            }
            for (int vein = 0; vein < 7; vein++) {
                Vec3 a = hand.at(-2 + 4 * noise(vein + side), 3 + 5 * noise(vein * 3), in * .52 + .5 + (in > 0 ? 0 : -1)), b = hand.at(-2 + 4 * noise(vein + 7), 4 + 4 * noise(vein * 3 + 1), in * .52 + .5 + (in > 0 ? 0 : -1));
                light.line(a, b, hand.z, .16, 0xFFC04A, .8F);
            }
        }
        for (int blow = 0; blow < 2; blow++) {
            double since = act.since(blow, age);
            shock(act.at, since, 20, blow == 0 ? 8 : 15, 0x6A4E2C, 0xFFCB66);
            debris(act, act.at.add(0, blow == 0 ? 5 : 0, 0), since, blow == 0 ? 26 : 44, blow == 0 ? 1.1 : 1.9, blow * 500);
            if (since >= 0 && since < 9) { halo(act.at.add(0, blow == 0 ? 6 : 1.5, 0), 9 * ease(since / 4), 0xFFD27A, (float) (1 - since / 9)); }
        }
        for (int i = 0; i < 9; i++) { debris(act, act.polar(9, i * .7, 0), age - 2 - i * 2, 4, .8, 900 + i * 60); }
        if (age > smash) { fire.cracks(act.at.add(0, LIFT, 0), EAST, SOUTH, 1, 11 * ease((age - smash) / 6), 12, act.seed, .3, .75, 1 - step(20, 36, age - smash)); }
    }

    // ---------- Abyssal Tides: Embrace of the Kraken ----------

    private static void kraken(Act act, double age) {
        int arms = act.secret.blows() - 1, close = act.secret.blow(arms);
        double open = ease(age / 14) * (1 - step(close + 14, act.secret.ticks, age)), fall = act.since(arms, age);
        double radius = act.secret.radius + 1.5;
        warning(act, age, 32, act.color);
        pool(act, radius * open, 0x04202F, .95F);
        for (int i = 0; i < 9; i++) {
            double from = TURN * i / 9 + age * .16;
            DoubleFunction<Vec3> path = t -> act.polar(radius * open * (1 - .9 * t), from + 2.6 * t, LIFT + .03);
            ink.ribbon(path, 9, UP, .8, 0x125A78, 0x86E4F2, .8F);
            light.ribbon(path, 9, UP, .4, 0x125A78, 0x86E4F2, .5F);
        }
        // Two eyes at the bottom.
        double look = step(10, 22, age) * (1 - step(close, close + 8, age));
        for (int side = -1; side <= 1; side += 2) {
            Vec3 at = act.spot(side * 2.2, LIFT + .06, 0);
            ink.glowDisc(at, act.right.scale(1.4), act.ahead.scale(.8), look, 0xFFE27A, .95F);
            light.glowDisc(at, act.right.scale(1.6), act.ahead.scale(1), look, 0xFFC23A, .9F);
            solid.quad(at.add(act.right.scale(.14 * look)).add(0, .01, 0), at.add(act.ahead.scale(.65 * look)).add(0, .01, 0), at.subtract(act.right.scale(.14 * look)).add(0, .01, 0), at.subtract(act.ahead.scale(.65 * look)).add(0, .01, 0), INK, 1);
        }
        int lit = act.lit(9);
        for (int i = 0; i < 8; i++) {
            double since = act.since(i, age);
            Vec3 root = SecretArts.arm(act.at, i, act.secret.radius).add(0, -.6, 0), in = act.at.subtract(root).multiply(1, 0, 1).normalize(), side = in.cross(UP);
            for (int piece = 0; piece < 17; piece++) {
                NinthClip.Bone bone = act.stand.bone("brazo." + i + "." + piece, root, side, in, UP);
                Frame frame = Frame.of(bone);
                Vec3 at = frame.at(0, .46, 0), under = bone.y();
                double size = 1.95 - 1.45 * piece / 16;
                if (at.y < act.at.y - 1.6) { continue; }
                cube(at, frame.turn, (piece % 3 == 2 ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE).defaultBlockState(), size, Math.max(size, 1.05), size, lit);
                if (piece % 2 == 0) {
                    for (int row = -1; row <= 1; row += 2) {
                        cube(at.add(under.scale(size * .5)).add(bone.x().scale(row * size * .24)), frame.turn, Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), size * .27, size * .27, size * .27, LightTexture.FULL_BRIGHT);
                    }
                }
            }
            if (since >= 0 && since < 14) {
                for (int drop = 0; drop < 9; drop++) { splash(root.lerp(act.at.add(in.scale(3)), drop / 8.0).add(0, .8, 0), side.scale(drop % 2 == 0 ? 1 : -1), since, 2.6, drop + i * 11); }
            }
        }
        shock(act.at, fall, 20, radius + 4, 0x125A78, 0x9CEBF7);
        if (fall >= 0 && fall < 26) {
            for (int i = 0; i < 26; i++) { double a = TURN * i / 26; splash(act.polar(2, a, 0), new Vec3(Math.cos(a), 0, Math.sin(a)), fall * .7, 7.5, i); }
            halo(act.at.add(0, 3, 0), 9, 0x86E4F2, (float) Math.max(0, 1 - fall / 10));
        }
    }

    /** A tongue of water thrown to one side. */
    private static void splash(Vec3 from, Vec3 way, double since, double force, int seed) {
        double life = since / 14;
        if (life < 0 || life > 1.3) { return; }
        float alpha = (float) Math.clamp(1.3 - life, 0, 1);
        double high = force * (.7 + .5 * noise(seed)), run = force * .45 * life;
        DoubleFunction<Vec3> path = t -> from.add(way.scale(run + force * .35 * t * life)).add(0, high * (4 * life * (1 - life) * .8 + .2) * t * (1.5 - .5 * t), 0);
        Vec3 face = eye.subtract(from).normalize();
        ink.ribbon(path, 5, face, .9, 0x1B7FA6, 0xE6FCFF, alpha * .85F);
        light.ribbon(path, 5, face, .4, 0x2BADD2, 0xCFF6FF, alpha * .5F);
    }

    // ---------- Crimson Lightning: Lance of the Last Judgment ----------

    private static void lance(Act act, double age, float partial) {
        int dark = 0x5A0616, red = 0xFF3A50;
        if (act.muzzle == null) {
            var caster = world.getEntity(act.cue.caster());
            if (caster == null || age > Secret.LANCE_LEAVES + 12) { return; }
            double full = Math.clamp(age / Secret.LANCE_LEAVES, 0, 1);
            Vec3 way = caster.getViewVector(partial), over = caster.getPosition(partial).add(0, 3.9, 0);
            Vec3 aside = perpendicular(way).cross(way).normalize();
            java.util.function.Function<String, NinthClip.Bone> bones = name -> act.stand.bone(name, over, aside, way, aside.cross(way));
            NinthClip.Bone shaft = bones.apply("lanza");
            spear(shaft.origin(), shaft.y(), shaft.x(), 9.5 * shaft.size().y, shaft.size().x, (float) full);
            for (int i = 0; i < 9; i++) {
                int id = act.seed + i * 7 + tick / 3 * 31;
                Vec3 far = over.add(signed(id) * 7, 1 + 6 * noise(id + 1), signed(id + 2) * 7);
                jag(far, over.add(way.scale(signed(id + 3) * 4 * full)), .7, 6, .07, dark, red, (float) (.35 + .65 * full), id);
            }
            for (int i = 0; i < 3; i++) {
                NinthClip.Bone hoop = bones.apply("aro." + i);
                double size = (1.5 + i * .8) * hoop.size().x;
                ink.ring(hoop.origin(), hoop.x(), hoop.z(), size, 0, 6, .14, dark, (float) full);
                light.ring(hoop.origin(), hoop.x(), hoop.z(), size, 0, 6, .12, red, (float) full);
            }
            ink.ring(act.cue.from().add(0, LIFT, 0), EAST, SOUTH, 3.2 * full, -age * .1, 48, .14, red, .8F);
            return;
        }
        double since = age - Secret.LANCE_LEAVES, flown = Math.clamp((since + 1) / 3, 0, 1);
        Vec3 way = act.end.subtract(act.muzzle), axis = way.normalize(), tip = act.muzzle.lerp(act.end, flown);
        if (flown < 1) { spear(tip.subtract(axis.scale(5)), axis, perpendicular(axis), 11, .85, 1); }
        float trail = (float) Math.pow(1 - Math.clamp(since / 26, 0, 1), 1.5);
        if (trail > 0) {
            Vec3 face = eye.subtract(act.muzzle.lerp(act.end, .4)).normalize();
            double wide = 2.4 * trail;
            ink.line(act.muzzle, tip, face, wide * 1.5, dark, trail * .6F);
            ink.line(act.muzzle, tip, face, wide * .7, red, trail);
            light.line(act.muzzle, tip, face, wide * 1.7, 0xC81430, trail * .7F);
            light.line(act.muzzle, tip, face, wide * .35, WHITE, trail);
            int joints = (int) Math.max(4, way.length() / 3);
            for (int i = 0; i < 4; i++) { jag(act.muzzle, tip, 1.4, joints, .1, dark, red, trail, act.seed + i * 53); }
            Vec3 u = perpendicular(axis), v = axis.cross(u);
            for (double at = 4; at < way.length() * flown; at += 7) {
                double open = .8 + 2.6 * ease((since - at / way.length() * 3) / 10);
                light.ring(act.muzzle.add(axis.scale(at)), u, v, open, 0, 30, .16, red, trail * .8F);
                ink.ring(act.muzzle.add(axis.scale(at)), u, v, open, 0, 30, .08, dark, trail * .7F);
            }
        }
        double burst = act.since(0, age), storm = act.since(1, age);
        if (burst >= 0) {
            float fade = (float) (1 - step(20, 36, burst));
            halo(act.end, 9 * ease(burst / 4), 0xFF5A6E, (float) Math.exp(-burst * .12));
            for (int i = 0; i < 16; i++) {
                int id = act.seed + i * 29 + tick / 3 * 7;
                Vec3 out = new Vec3(signed(id), signed(id + 1) * .7 + .25, signed(id + 2)).normalize();
                jag(act.end, act.end.add(out.scale(act.secret.radius * (.6 + .5 * noise(id + 3)) * ease(burst / 6))), .9, 7, .12, dark, red, fade, id);
            }
            shock(act.end, storm, 18, act.secret.radius + 3, dark, red);
            if (storm >= 0) { for (int i = 0; i < 3; i++) { jag(act.end.add(signed(i + 3) * 6, 40, signed(i + 8) * 6), act.end, 2.2, 14, .30, dark, red, (float) Math.max(0, 1 - storm / 12), act.seed + i * 91); } }
            debris(act, act.end, storm, 24, 1.4, 0);
        }
    }

    /** A long crystal of light with a barbed head. */
    private static void spear(Vec3 middle, Vec3 way, Vec3 u, double length, double wide, float alpha) {
        Vec3 v = way.cross(u), tail = middle.subtract(way.scale(length * .5)), tip = middle.add(way.scale(length * .5)), neck = tip.subtract(way.scale(length * .28));
        for (int i = 0; i < 6; i++) {
            double a = TURN * i / 6, b = a + TURN / 6;
            Vec3 left = ArcaneMesh.radial(middle, u, v, .24 * wide, a), next = ArcaneMesh.radial(middle, u, v, .24 * wide, b);
            solid.quad(tail, left, next, tail, i % 2 == 0 ? 0x7A0A1E : 0xB0142E, 1);
            solid.quad(left, neck, neck, next, i % 2 == 0 ? 0xD8283E : 0xFF6A78, 1);
            Vec3 barb = ArcaneMesh.radial(neck, u, v, .75 * wide, a), other = ArcaneMesh.radial(neck, u, v, .75 * wide, b);
            solid.quad(barb, tip, tip, other, i % 2 == 0 ? 0xFF8A96 : 0xFFD6DA, 1);
            if (i % 2 == 0) { solid.quad(barb, neck.subtract(way.scale(1.6)).add(ArcaneMesh.radial(Vec3.ZERO, u, v, 1.35 * wide, a)), neck, neck, 0xC81C34, 1); }
        }
        Vec3 face = eye.subtract(middle).normalize();
        light.line(tail, tip, face, 1.5, 0xC81430, alpha * .55F);
        light.line(tail, tip, face, .5, 0xFF9AA6, alpha * .8F);
        halo(tip, 1.9, 0xFF5A6E, alpha * .8F);
    }

    // ---------- Thornwood: Devouring Rose ----------

    private static void rose(Act act, double age) {
        int shut = act.secret.blow(0), burst = act.secret.blow(1);
        NinthClip.Bone flower = act.bone("flor");
        double grown = Math.min(1, flower.size().z), after = age - burst, closed = act.bone("cierre").place().x;
        double gulp = age > shut && age < burst ? Math.pow(Math.max(0, Math.sin((age - shut) / 12 * Math.PI)), 6) : 0;
        warning(act, age, shut, act.color);
        pool(act, act.secret.radius * grown, 0x10240C, .75F);
        IntFunction<BlockState> bark = id -> (id % 3 == 0 ? Blocks.MOSS_BLOCK : Blocks.MANGROVE_ROOTS).defaultBlockState();
        for (int i = 0; i < 10; i++) {
            double angle = TURN * i / 10 + .2 * signed(act.seed + i), out = ease((age - i * .7) / 22) * grown;
            Vec3 last = act.at;
            for (int piece = 1; piece <= 13; piece++) {
                double t = piece / 13.0;
                if (t > out) { break; }
                Vec3 at = act.polar(1 + 10.5 * t, angle + .35 * Math.sin(t * 6 + i), .25 + .5 * Math.abs(Math.sin(t * 9 + i)));
                double size = .85 - .55 * t;
                cube(at, spin(act.seed + i * 13 + piece, 0), bark.apply(piece), size, size, size, act.lit(7));
                if (piece % 2 == 0) {
                    Vec3 flat = at.subtract(last).cross(UP).normalize().scale(piece % 4 == 0 ? .2 : -.2), root = at.add(0, size * .3, 0);
                    solid.quad(root.subtract(flat), root.add(flat), root.add(flat.scale(1.5)).add(0, 1.1 * size + .3, 0), root.add(flat.scale(1.5)).add(0, 1.1 * size + .3, 0), 0xD6C98A, 1);
                }
                last = at;
            }
        }
        for (int layer = 0; layer < 4; layer++) {
            int count = 5 + layer;
            for (int i = 0; i < count; i++) { petal(act, "petalo." + layer + "." + i, layer, closed); }
        }
        // Its throat, and the light of what it is eating.
        float glow = (float) (grown * (.55 + .45 * gulp));
        halo(act.at.add(0, 1.6 + closed * 1.5, 0), 3.2 + 2 * gulp, closed > .5 ? 0xFF4A6A : 0xF0FFA0, glow * .8F);
        for (int i = 0; i < 40; i++) {
            double life = (age * .017 + noise(act.seed + i)) % 1, angle = TURN * noise(act.seed + i * 3) + life * 3;
            Vec3 at = act.polar(1 + 8 * noise(i + 5), angle, 9 * life), face = eye.subtract(at).normalize();
            light.line(at, at.add(0, .22, 0), face, .2, i % 3 == 0 ? 0xFF9AB4 : 0xE6FF8A, (float) (grown * Math.sin(Math.PI * life)));
        }
        for (int i = 0; i < 6 && closed > .9; i++) {
            // What it drinks goes down its veins.
            double run = ((age - shut) / 12 + i / 6.0) % 1;
            light.ring(act.at.add(0, 7.5 * (1 - run), 0), EAST, SOUTH, 1.2 + 2.6 * Math.sin(Math.PI * (1 - run)), 0, 30, .16, 0xFF6A84, (float) (.8 * Math.sin(Math.PI * run)));
        }
        shock(act.at, after, 20, act.secret.radius + 3, 0x2F5A1C, 0xFF7A96);
        if (after >= 0 && after < 34) {
            for (int i = 0; i < 46; i++) {
                double angle = noise(i) * TURN, speed = .16 + .3 * noise(i + 9);
                Vec3 at = act.at.add(0, 4, 0).add(Math.cos(angle) * speed * after, (.25 + .2 * noise(i + 4)) * after - .011 * after * after, Math.sin(angle) * speed * after);
                double turn = after * .3 + i;
                Vec3 u = new Vec3(Math.cos(turn), .3 * Math.sin(turn * 1.3), Math.sin(turn)).scale(.42), v = new Vec3(-Math.sin(turn), .8, Math.cos(turn)).scale(.3);
                if (at.y > act.at.y) { solid.coloredQuad(at.subtract(u), at.subtract(v), at.add(u), at.add(v), 0x7A0E26, 0xC21E42, 0xFF8AA2, 0xE03A5C, 1 - (float) step(24, 34, after)); }
            }
        }
    }

    /** One petal: a cupped sheet along four bones, that swells when the flower shuts. */
    private static void petal(Act act, String name, int layer, double closed) {
        int rows = 10, columns = 6;
        double length = (5.2 + 1.25 * layer) * act.bone("flor").size().x;
        Vec3[] joints = new Vec3[5];
        for (int joint = 0; joint < 4; joint++) { joints[joint] = act.bone(name + "." + joint).origin(); }
        joints[4] = act.bone(name + ".3").at(0, 0, (5.2 + 1.25 * layer) / 4);
        Vec3 side = act.bone(name).y();
        Vec3[] before = null;
        int[] tints = null;
        for (int row = 0; row <= rows; row++) {
            double t = row / (double) rows;
            Vec3 spine = through(joints, t), along = through(joints, Math.min(1, t + .04)).subtract(through(joints, Math.max(0, t - .04))).normalize();
            Vec3 inside = along.cross(side).normalize();
            double half = length * .40 * Math.pow(Math.sin(Math.PI * (.13 + .80 * t)), .75);
            Vec3[] points = new Vec3[columns + 1];
            int[] colors = new int[columns + 1];
            for (int column = 0; column <= columns; column++) {
                double u = column / (double) columns * 2 - 1;
                points[column] = spine.add(side.scale(half * u)).add(inside.scale(half * u * u * (.42 + .25 * closed) + .06 * Math.sin(u * 7 + t * 5)));
                double shade = Math.clamp(.12 + .62 * t + .22 * Math.abs(u) - .08 * (3 - layer), 0, 1);
                colors[column] = shade < .6 ? VolumeMesh.blend(0x3A0616, 0xC81A40, shade / .6) : VolumeMesh.blend(0xC81A40, 0xFF9CB2, (shade - .6) / .4);
            }
            if (before != null) {
                for (int column = 0; column < columns; column++) {
                    solid.coloredQuad(before[column], before[column + 1], points[column + 1], points[column], tints[column], tints[column + 1], colors[column + 1], colors[column], 1);
                }
                light.line(before[columns / 2], points[columns / 2], inside, .07, 0xFF5A7A, .5F);
            }
            before = points;
            tints = colors;
        }
    }

    // ---------- Eternal Winter: Frost Cathedral ----------

    private static void cathedral(Act act, double age) {
        int sealed = act.secret.blow(0);
        double broken = act.since(1, age), radius = act.secret.radius;
        float whole = broken < 0 ? 1 : 0;
        warning(act, age, sealed, act.color);
        int lit = act.lit(11), spires = 12, levels = 13;
        for (int spire = 0; spire < spires * 2; spire++) {
            boolean small = spire >= spires;
            double angle = TURN * (spire % spires + (small ? .5 : 0)) / spires, tall = small ? 6 : 14;
            NinthClip.Bone bone = act.bone("aguja." + spire);
            if (bone.size().z < .03) { continue; }
            Frame stem = Frame.of(bone);
            for (int level = 0; level < (small ? 6 : levels); level++) {
                double t = level / (double) (small ? 6 : levels), size = (small ? 1.5 : 2.5) * (1 - .84 * t);
                Vec3 at = bone.at(0, 0, tall * (t + .04));
                Quaternionf turn = new Quaternionf(stem.turn).rotateY((float) (-angle + t * 1.3));
                size *= bone.size().x;
                int id = act.seed + spire * 31 + level;
                if (broken >= 0) {
                    Vec3 away = at.subtract(act.at).multiply(1, 0, 1).normalize();
                    at = AshFire.fall(at, away.scale(.12 + .32 * noise(id)).add(signed(id + 1) * .1, .12 + .30 * noise(id + 2), signed(id + 3) * .1), broken, .022);
                    turn = spin(id, broken * 1.4);
                    size *= 1 - step(22, 40, broken);
                    if (at.y < act.at.y - 1) { continue; }
                }
                BlockState ice = (level % 4 == 0 ? Blocks.BLUE_ICE : noise(id) < .3 ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE).defaultBlockState();
                cube(at, turn, ice, size, tall / (small ? 6 : levels) * 1.12 * (broken >= 0 ? size / 2 + .2 : bone.size().z), size, lit);
            }
        }
        double vault = act.bone("boveda").place().x * whole;
        // The keystone comes down to close it.
        NinthClip.Bone stone = act.bone("clave");
        Vec3 key = stone.origin();
        if (age > 26 && broken < 2) {
            Frame gem = Frame.of(stone);
            cube(key, gem.turn, Blocks.BLUE_ICE.defaultBlockState(), 1.5 * stone.size().x, 2.6 * stone.size().z, 1.5 * stone.size().x, LightTexture.FULL_BRIGHT);
            cube(key, new Quaternionf(gem.turn).rotateY((float) (Math.PI / 4)), Blocks.PACKED_ICE.defaultBlockState(), 1.9 * stone.size().x, 1.1 * stone.size().z, 1.9 * stone.size().x, lit);
            halo(key, 3.4 * stone.size().x, 0xC8EEFF, .5F);
        }
        for (int rib = 0; rib < spires && vault > 0; rib++) {
            double angle = TURN * rib / spires;
            Vec3 foot = act.polar(radius, angle, 13.2), next = act.polar(radius, angle + TURN / spires, 13.2), last = foot, lastNext = next;
            for (int i = 1; i <= 10 * vault; i++) {
                double t = i / 10.0;
                Vec3 at = arch(foot, key, t), other = arch(next, key, t);
                Vec3 normal = eye.subtract(at).normalize();
                ink.line(last, at, normal, .5, 0x3F7FB8, .95F);
                light.line(last, at, normal, .3, 0xC8EEFF, .9F);
                // Stained glass between the ribs.
                int glass = VolumeMesh.blend(0x4A8FD0, i % 2 == rib % 2 ? 0xB49CFF : 0x9FF2F0, .55);
                ink.quad(last, lastNext, other, at, glass, .26F);
                last = at;
                lastNext = other;
            }
        }
        // A snowflake as wide as the nave.
        float drawn = (float) (step(8, sealed, age) * (broken < 0 ? .75 + .25 * Math.sin(age * .3) : Math.max(0, 1 - broken / 12)));
        NinthClip.Bone flake = act.bone("copo");
        for (int ray = 0; ray < 6 && drawn > 0; ray++) {
            double angle = TURN * ray / 6 + Math.atan2(flake.x().z, flake.x().x), reach = radius * .92 * flake.size().x;
            Vec3 tip = act.polar(reach, angle, LIFT + .02);
            frost(act.polar(0, 0, LIFT + .02), tip, .28, drawn);
            for (int i = 1; i <= 4; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 root = act.polar(reach * i / 5, angle, LIFT + .02), way = new Vec3(Math.cos(angle + side * .9), 0, Math.sin(angle + side * .9));
                    frost(root, root.add(way.scale(reach * .26 * (1.2 - i * .16))), .18, drawn);
                }
            }
        }
        band(ink, act.at.add(0, LIFT, 0), 0, radius, 0xBFE8FF, .35F * drawn, .12F * drawn);
        for (int i = 0; i < 60 && broken < 0; i++) {
            double life = (age * .012 + noise(act.seed + i)) % 1, far = radius * Math.sqrt(noise(i + 3));
            Vec3 at = act.polar(far, noise(i + 7) * TURN + life, 15 * (1 - life)), face = eye.subtract(at).normalize();
            ink.line(at, at.add(0, .16, 0), face, .16, WHITE, (float) (.9 * Math.min(1, age / 20)));
        }
        double pulse = age - sealed;
        shock(act.at, pulse, 14, radius, 0x3F7FB8, 0xDFF6FF);
        if (pulse >= 0 && pulse < 10) { halo(key, 9, 0xDFF6FF, (float) (1 - pulse / 10)); }
        shock(act.at, broken, 24, radius + 8, 0x5FA8DC, 0xEFFBFF);
        if (broken >= 0 && broken < 30) {
            halo(act.at.add(0, 5, 0), 15 * ease(broken / 5), 0xDFF6FF, (float) Math.max(0, 1 - broken / 11));
            for (int i = 0; i < 44; i++) {
                Vec3 way = new Vec3(signed(i), .2 + .7 * noise(i + 31), signed(i + 61)).normalize(), from = act.at.add(0, 6, 0).add(way.scale(broken * (.5 + .5 * noise(i))));
                sliver(solid, from, way, perpendicular(way), .9, .28, i % 2 == 0 ? 0xDFF6FF : 0x86C8F0, 1 - (float) step(18, 30, broken));
            }
        }
    }

    private static Vec3 arch(Vec3 foot, Vec3 key, double t) { return new Vec3(foot.x + (key.x - foot.x) * t, foot.y + (key.y - foot.y) * Math.sin(t * Math.PI / 2), foot.z + (key.z - foot.z) * t); }

    private static void frost(Vec3 from, Vec3 to, double width, float alpha) {
        ink.line(from, to, UP, width * 1.8, 0x3F7FB8, alpha * .7F);
        light.line(from, to, UP, width, 0xDFF6FF, alpha);
    }

    // ---------- Phantom Steel: Sword of the Fallen King ----------

    private static void sword(Act act, double age) {
        int lands = act.secret.blow(0);
        double nailed = age - lands, leaves = act.secret.blow(3) + 12;
        warning(act, age, lands, act.color);
        Vec3 sky = act.at.add(0, 46, 0);
        float ring = (float) (ease(age / 14) * (1 - step(lands, lands + 16, age)));
        for (int i = 0; i < 4 && ring > 0; i++) {
            double size = (4 + 3.2 * i) * ring, turn = age * .05 * (i % 2 == 0 ? 1 : -1);
            ink.ring(sky.add(0, -i * 1.2, 0), act.right, act.ahead, size, turn, i == 1 ? 4 : i == 3 ? 6 : 60, .7, 0x4A5270, ring);
            light.ring(sky.add(0, -i * 1.2, 0), act.right, act.ahead, size, turn, i == 1 ? 4 : i == 3 ? 6 : 60, .45, 0xCBD3F0, ring);
        }
        if (age < lands) {
            // The light that shows the way down.
            float beam = (float) (.35 * step(6, lands - 6, age));
            Vec3 face = eye.subtract(act.at).multiply(1, 0, 1).normalize();
            light.line(act.at, sky, face, 5, 0x8E98BC, beam * .6F);
            light.line(act.at, sky, face, 1.4, WHITE, beam);
        }
        Frame blade = Frame.of(act.bone("espada")), guard = Frame.of(act.bone("guarda"));
        double gone = step(leaves, act.secret.ticks, age), shown = ease(age / 16);
        double pulse = 0;
        for (int blow = 0; blow < act.secret.blows(); blow++) { double since = act.since(blow, age); if (since >= 0) { pulse = Math.max(pulse, Math.exp(-since * .16)); } }
        int lit = act.lit(12);
        for (int y = 0; y < 38; y++) {
            // It forms from the hilt and leaves from the hilt.
            double part = y / 38.0, size = Math.clamp(shown * 2.2 - (1 - part) * 1.2, 0, 1) * (1 - Math.clamp(gone * 2.2 - (1 - part) * 1.2, 0, 1));
            if (size <= .02) { continue; }
            BlockState steel = Blocks.IRON_BLOCK.defaultBlockState(), core = (y % 5 == 2 ? Blocks.DIAMOND_BLOCK : Blocks.QUARTZ_BRICKS).defaultBlockState();
            if (y < 2) { block(blade, steel, 0, y * .9, 0, (.55 + .3 * y) * size, lit); }
            else if (y < 26) {
                block(blade, core, 0, y, 0, 1.25 * size, y % 5 == 2 ? LightTexture.FULL_BRIGHT : lit);
                double edge = y < 4 ? .5 : 1;
                for (int side = -1; side <= 1; side += 2) {
                    cube(blade.at(side * 1.05 * edge, y, 0), blade.turn, steel, size, size, .82 * size, lit);
                    if (y > 4) { cube(blade.at(side * 1.75, y, 0), blade.turn, steel, .6 * size, size, .42 * size, lit); }
                }
            } else if (y < 28) {
                for (int x = -6; x <= 6; x++) {
                    double drop = Math.abs(x) > 4 ? -.8 * (Math.abs(x) - 4) : 0;
                    block(guard, (x == 0 ? Blocks.DIAMOND_BLOCK : Blocks.GOLD_BLOCK).defaultBlockState(), x, y - 27 + drop, 0, (x == 0 ? 2 : 1.25) * size, lit);
                }
            } else if (y < 35) { block(guard, (y % 2 == 0 ? Blocks.BLUE_WOOL : Blocks.GOLD_BLOCK).defaultBlockState(), 0, y - 27, 0, 1.05 * size, lit); }
            else if (y < 37) { block(guard, Blocks.GOLD_BLOCK.defaultBlockState(), 0, y - 27.2, 0, 1.9 * size, lit); }
            else { block(guard, Blocks.DIAMOND_BLOCK.defaultBlockState(), 0, y - 27.3, 0, 1.2 * size, LightTexture.FULL_BRIGHT); }
        }
        float runes = (float) ((.35 + .65 * pulse) * shown * (1 - gone));
        for (int side = -1; side <= 1; side += 2) {
            light.line(blade.at(0, 3, side * .66), blade.at(0, 25, side * .66), blade.z, .28 + .5 * pulse, 0xBFE4FF, runes);
            light.line(blade.at(side * 2.1, 5, 0), blade.at(side * 2.1, 25, 0), blade.z, .5 + 1.4 * pulse, 0xCBD3F0, runes * .7F);
        }
        if (nailed < 0) { return; }
        shock(act.at, nailed, 24, act.secret.radius, 0x5A6076, 0xE6ECFF);
        debris(act, act.at, nailed, 46, 1.9, 0);
        if (nailed < 12) { halo(act.at.add(0, 3, 0), 13 * ease(nailed / 4), 0xE6ECFF, (float) (1 - nailed / 12)); }
        float scar = (float) (1 - step(leaves - 6, act.secret.ticks, age));
        for (int i = 0; i < 14; i++) {
            double angle = TURN * i / 14 + .3 * signed(act.seed + i), reach = (7 + 7 * noise(act.seed + i * 3)) * ease(nailed / 5);
            Vec3 last = act.polar(1.2, angle, LIFT);
            for (int joint = 1; joint <= 5; joint++) {
                Vec3 next = act.polar(1.2 + (reach - 1.2) * joint / 5, angle + .16 * signed(act.seed + i * 11 + joint), LIFT);
                ink.line(last, next, UP, .55 * (1.1 - joint * .18), 0x0C0E16, scar);
                light.line(last, next, UP, .25 * (1.1 - joint * .18), 0x9FC4FF, scar * (.3F + .7F * (float) pulse));
                last = next;
            }
        }
        for (int blow = 1; blow < act.secret.blows(); blow++) {
            double since = act.since(blow, age);
            shock(act.at, since, 14, act.secret.radius - 3, 0x4A5270, 0xCBE4FF);
            if (since >= -1 && since < 16) {
                for (int i = 0; i < 12; i++) {
                    // The swords of those who followed the king.
                    NinthClip.Bone knight = act.bone("caballero." + (blow - 1) + "." + i);
                    VolumeMesh.blade(solid, light, knight.at(0, 0, 5.2), knight.z(), 5.2, .55, TURN * i / 12, 0xAEB8DC, 0xFFFFFF, 1);
                }
            }
        }
    }

    // ---------- Shadow Eclipse: Jaws of the Night ----------

    private static void jaws(Act act, double age) {
        int last = act.secret.blow(2);
        double grown = ease(age / 16) * (1 - step(last + 14, act.secret.ticks, age)), radius = act.secret.radius;
        warning(act, age, act.secret.blow(0), 0xA67AD8);
        pool(act, (radius + 3) * grown, 0x05020A, .98F);
        for (int i = 0; i < 22; i++) {
            double life = (age * .03 + noise(act.seed + i)) % 1, angle = TURN * i / 22 + age * .02, tall = 4.5 * grown * (.4 + life), wide = (radius + 1.5) * grown, sway = .25 * Math.sin(age * .1 + i);
            DoubleFunction<Vec3> path = t -> act.polar(wide, angle + sway * t, tall * t);
            ink.ribbon(path, 5, eye.subtract(act.at).normalize(), 1.1, 0x0A0512, 0x34204E, (float) (.85 * Math.sin(Math.PI * life)));
        }
        double rise = Math.min(1, act.bone("boca").size().x);
        int lit = act.lit(5), cells = 25;
        for (int half = -1; half <= 1 && rise > .12; half += 2) {
            NinthClip.Bone jaw = act.bone(half > 0 ? "mandibula.A" : "mandibula.B");
            Vec3 normal = jaw.y().scale(half), bite = jaw.z(), hinge = jaw.origin();
            for (int i = 0; i <= cells; i++) {
                double a = Math.PI * i / cells, snout = 1 + .22 * Math.pow(Math.sin(a), 6);
                Vec3 out = jaw.x().scale(-Math.cos(a)).add(normal.scale(Math.sin(a) * snout)), along = jaw.x().scale(Math.sin(a)).add(normal.scale(Math.cos(a)));
                Vec3 at = hinge.add(out.scale(radius * .96 * rise));
                along = along.normalize();
                Frame gum = Frame.of(at, along, bite);
                block(gum, (noise(act.seed + i) < .3 ? Blocks.OBSIDIAN : Blocks.BLACK_CONCRETE).defaultBlockState(), 0, -1.0, 0, 1.75 * rise, lit);
                cube(gum.at(0, .1, 0), gum.turn, Blocks.CRIMSON_HYPHAE.defaultBlockState(), 1.25 * rise, .6, 1.2 * rise, lit);
                // Fur along the outside.
                if (i % 2 == 0) {
                    Vec3 tuft = at.subtract(bite.scale(1.2)), end = tuft.add(out.scale(1.9 + noise(i + half) * 1.2)).subtract(bite.scale(1.6));
                    solid.quad(tuft.add(along.scale(.8)), end, end, tuft.subtract(along.scale(.8)), 0x120A1E, 1);
                    solid.quad(tuft.add(bite), end, end, tuft.subtract(bite), 0x1E1230, 1);
                }
                if ((i + (half > 0 ? 1 : 0)) % 2 == 0) {
                    boolean fang = Math.abs(i - cells * .5) > 3 && Math.abs(i - cells * .5) < 6;
                    tooth(at.add(bite.scale(.35)), bite, along, out, (fang ? 4.6 : 2.4) * rise, (fang ? 1.0 : .72) * rise);
                }
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            // It looks at its prey from over the far side.
            NinthClip.Bone look = act.bone(side > 0 ? "ojo.R" : "ojo.L");
            double open = look.size().x, lid = look.size().z;
            if (lid < .03) { continue; }
            Vec3 at = look.origin(), slant = look.x().scale(side).add(0, .42, 0).normalize(), high = slant.cross(act.ahead).normalize();
            ink.glowDisc(at, slant.scale(4.4), high.scale(2.6), open, 0x05020A, .95F);
            sliver(ink, at, slant, high, 2.5 * open, 2.0 * lid, 0x6A2AB0, 1);
            sliver(ink, at, slant, high, 2.0 * open, 1.3 * lid, 0xD8A8FF, 1);
            sliver(light, at, slant, high, 3.0 * open, 2.6 * lid, 0x8A3AE0, .8F);
            sliver(ink, at, high, slant, .75 * lid, .34 * open, INK, 1);
        }
        for (int bite = 0; bite < 3; bite++) {
            double since = act.since(bite, age);
            shock(act.at, since, 16, radius + (bite == 2 ? 7 : 3), 0x12081E, 0xA67AD8);
            if (since >= 0 && since < 10) {
                halo(act.at.add(0, 5, 0), 9 * ease(since / 3), 0x9A5AE8, (float) (1 - since / 10));
                for (int i = 0; i < 12; i++) {
                    Vec3 way = new Vec3(signed(i + bite * 20), signed(i + 5) * .8, signed(i + 9)).normalize(), from = act.at.add(0, 6, 0).add(way.scale(2 + since * .9));
                    sliver(ink, from, way, way.cross(eye.subtract(from)).normalize(), 2.2, .4 * (1 - since / 10), 0xD8A8FF, 1);
                }
            }
        }
    }

    private static void tooth(Vec3 root, Vec3 way, Vec3 along, Vec3 out, double length, double half) {
        Vec3 tip = root.add(way.scale(length)).subtract(out.scale(length * .14));
        Vec3 a = root.add(along.scale(half)), b = root.add(out.scale(half * .8)), c = root.subtract(along.scale(half)), d = root.subtract(out.scale(half * .8));
        Vec3[] ring = {a, b, c, d};
        int[] shades = {0xD9CFBC, 0xA89C8C, 0xC4B8A6, 0xF4EEDF};
        for (int i = 0; i < 4; i++) { solid.coloredQuad(ring[i], ring[(i + 1) % 4], tip, tip, VolumeMesh.blend(shades[i], 0x5A3A4A, .55), VolumeMesh.blend(shades[i], 0x5A3A4A, .55), shades[i], shades[i], 1); }
    }

    // ---------- Eternal Clock: The Last Hour ----------

    private static void clock(Act act, double age) {
        int chimes = act.secret.blows(), struck = 0;
        for (int i = 0; i < chimes; i++) { if (act.since(i, age) >= 0) { struck = i + 1; } }
        double last = act.since(chimes - 1, age), since = struck == 0 ? 99 : act.since(struck - 1, age);
        NinthClip.Bone floor = act.bone("suelo"), tower = act.bone("torre");
        // Blender turns them against the clock.
        double grown = Math.min(1, floor.size().x), hour = -act.bone("minutero").angle() / (Math.PI / 6), slow = -act.bone("horario").angle() / (Math.PI / 6);
        float fade = (float) (1 - step(14, 30, last)), beat = (float) Math.exp(-since * .2);
        dial(act, act.at.add(0, LIFT + .04, 0), floor.x(), floor.y(), true, act.secret.radius * floor.size().x, hour, slow, struck, fade, beat, last, age);
        // The same clock, standing over the far side.
        dial(act, tower.origin(), tower.x(), tower.z(), false, 8.5 * tower.size().x, hour, slow, struck, fade, beat, last, age);
        for (int i = 0; i < 48; i++) {
            // The sand goes up as if time went backwards.
            double life = (age * .02 + noise(act.seed + i)) % 1;
            Vec3 at = act.polar(act.secret.radius * Math.sqrt(noise(i + 11)), noise(i + 29) * TURN, 8 * life), face = eye.subtract(at).normalize();
            ink.line(at, at.add(0, .3, 0), face, .13, 0xFFE9A8, (float) (fade * grown * Math.sin(Math.PI * life)));
        }
        for (int i = 0; i < chimes - 1; i++) { double chime = act.since(i, age); if (chime >= 0 && chime < 9) { light.ring(act.at.add(0, .3 + chime * .12, 0), EAST, SOUTH, act.secret.radius * ease(chime / 9), 0, 60, .2, 0xFFE9A8, (float) (1 - chime / 9)); } }
        shock(act.at, last, 24, act.secret.radius + 7, 0x7A5A22, 0xFFF4C8);
        if (last >= 0 && last < 16) {
            float glare = (float) (1 - last / 16);
            halo(tower.origin(), 17 * ease(last / 4), 0xFFE9A8, glare);
            for (int i = 0; i < 12; i++) {
                double angle = TURN * i / 12;
                Vec3 from = act.polar(act.secret.radius * .9, angle, 0);
                light.line(from, from.add(0, 16 * ease(last / 5), 0), eye.subtract(from).multiply(1, 0, 1).normalize(), 1.2 * glare, 0xFFE9A8, glare);
            }
        }
    }

    /** {@code right} and {@code up} are where three and twelve o'clock are. */
    private static void dial(Act act, Vec3 center, Vec3 right, Vec3 up, boolean floor, double radius, double hour, double slow, int struck, float fade, float beat, double last, double age) {
        if (radius < .2 || fade <= .01) { return; }
        Vec3 normal = right.cross(up), front = normal.dot(eye.subtract(center)) > 0 ? normal : normal.scale(-1);
        int sides = 48;
        for (int i = 0; i < sides; i++) {
            Vec3 a = hand(center, right, up, radius, 12.0 * i / sides), b = hand(center, right, up, radius, 12.0 * (i + 1) / sides);
            ink.shaded(center, 0x2A1C08, .25F * fade, a, 0x3A2A10, .72F * fade, b, 0x3A2A10, .72F * fade, center, 0x2A1C08, .25F * fade);
        }
        Vec3 over = center.add(front.scale(.05));
        for (double ring : new double[]{1, .93, .62, .2}) {
            ink.ring(over, right, up, radius * ring, 0, 72, ring == 1 ? .42 : .16, 0xE8C475, fade);
            light.ring(over, right, up, radius * ring, 0, 72, ring == 1 ? .3 : .1, 0xFFE09A, fade * (.45F + .55F * beat));
        }
        for (int i = 0; i < 60; i++) {
            if (i % 5 == 0) { continue; }
            ink.line(hand(over, right, up, radius * .94, i / 5.0), hand(over, right, up, radius * .99, i / 5.0), front, .1, 0xFFE9A8, fade);
        }
        Quaternionf flat = Frame.of(center, right, up).turn;
        double small = 1 - step(10, 28, last);
        for (int i = 1; i <= 12; i++) {
            boolean lit = i <= struck;
            Vec3 at = hand(over, right, up, radius * .78, i), out = at.subtract(center).normalize(), side = out.cross(front).normalize();
            numeral(at, out, side, front, i, radius * .062, lit ? 0xFFF4C8 : 0xA07A34, fade, lit ? .5F + .5F * beat : 0);
            cube(hand(center, right, up, radius * 1.0, i).add(front.scale(.12)), new Quaternionf(flat).rotateZ((float) (-Math.PI / 6 * i)),
                    (lit ? Blocks.GOLD_BLOCK : Blocks.CUT_COPPER).defaultBlockState(), .55 * small, 1.3 * small, .5 * small, lit ? LightTexture.FULL_BRIGHT : act.lit(9));
        }
        // The long hand marks the chimes; the short one goes the other way, like the time it takes back.
        bar(center, right, up, front, radius * .74, hour, .62 * small, Blocks.GOLD_BLOCK.defaultBlockState(), act);
        bar(center, right, up, front, radius * .46, slow, .8 * small, Blocks.RAW_GOLD_BLOCK.defaultBlockState(), act);
        cube(center.add(front.scale(.4)), flat, Blocks.GOLD_BLOCK.defaultBlockState(), 1.5 * small, 1.5 * small, .8, LightTexture.FULL_BRIGHT);
        Vec3 edge = hand(over, right, up, radius * .74, hour);
        for (int i = 0; i < 6; i++) {
            // What the hand has just swept.
            double from = hour - (i + 1) * .16 * beat, to = hour - i * .16 * beat;
            light.quad(over, hand(over, right, up, radius * .74, from), hand(over, right, up, radius * .74, to), over, 0xFFD47A, fade * beat * (.5F - i * .07F));
        }
        halo(edge, floor ? 1.2 : 1.6, 0xFFF4C8, fade * beat);
        if (last >= 0) { fire.cracks(over, right, up, radius * .1, radius * ease(last / 5), 13, act.seed, .26, .95, fade); }
    }

    private static Vec3 hand(Vec3 center, Vec3 right, Vec3 up, double radius, double hour) {
        double angle = Math.PI / 6 * hour;
        return center.add(up.scale(Math.cos(angle) * radius)).add(right.scale(Math.sin(angle) * radius));
    }

    private static void bar(Vec3 center, Vec3 right, Vec3 up, Vec3 front, double length, double hour, double width, BlockState metal, Act act) {
        Vec3 way = hand(Vec3.ZERO, right, up, 1, hour);
        Quaternionf turn = Frame.of(center, way.cross(front).normalize(), way).turn;
        int pieces = (int) Math.ceil(length / 1.2);
        for (int i = 0; i < pieces; i++) {
            double t = (i + .5) / pieces, wide = width * (i == pieces - 2 ? 2 : i == pieces - 1 ? .8 : 1);
            cube(center.add(way.scale(length * t)).add(front.scale(.3)), turn, metal, wide, length / pieces, .32, act.lit(13));
        }
    }

    /** Roman numerals drawn with straight strokes, with their feet towards the middle. */
    private static void numeral(Vec3 at, Vec3 up, Vec3 right, Vec3 front, int hour, double size, int color, float fade, float glow) {
        String text = new String[]{"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"}[hour - 1];
        double total = 0;
        for (char letter : text.toCharArray()) { total += letter == 'I' ? .7 : 1.4; }
        double x = -total / 2;
        for (char letter : text.toCharArray()) {
            double wide = letter == 'I' ? .7 : 1.4, middle = x + wide / 2, half = wide * .36;
            double[][] strokes = letter == 'I' ? new double[][]{{0, 0}} : letter == 'V' ? new double[][]{{-half, 0}, {half, 0}} : new double[][]{{-half, half}, {half, -half}};
            for (double[] stroke : strokes) {
                Vec3 a = at.add(right.scale((middle + stroke[0]) * size)).add(up.scale(size * 1.1)), b = at.add(right.scale((middle + stroke[1]) * size)).subtract(up.scale(size * 1.1));
                ink.line(a, b, front, size * .3, color, fade);
                if (glow > 0) { light.line(a, b, front, size * .5, 0xFFD47A, fade * glow); }
            }
            x += wide;
        }
    }

    // ---------- Sovereign Gravity: Fall of the Moon ----------

    private static void moon(Act act, double age) {
        int lands = act.secret.blow(0), breaks = act.secret.blow(1);
        NinthClip.Bone globe = act.bone("luna");
        double size = 6.5, fall = Math.clamp(age / lands, 0, 1), broken = age - breaks;
        Vec3 center = globe.origin(), swell = globe.size();
        warning(act, age, lands, act.color);
        if (age < lands) { pool(act, 4 + 10 * fall, 0x0A0514, (float) (.75 * fall)); }
        if (moon == null) {
            moon = new ArrayList<>();
            int reach = (int) Math.ceil(size);
            for (int x = -reach; x <= reach; x++) {
                for (int y = -reach; y <= reach; y++) {
                    for (int z = -reach; z <= reach; z++) {
                        double far = Math.sqrt(x * x + y * y + z * z);
                        if (far <= size && far > size - 1.35) { moon.add(new Vec3(x, y, z)); }
                    }
                }
            }
        }
        Frame frame = Frame.of(globe);
        int lit = act.lit(10);
        if (broken < 40) {
            for (int i = 0; i < moon.size(); i++) {
                Vec3 cell = moon.get(i);
                boolean crater = false;
                for (int hole = 0; hole < 7; hole++) {
                    Vec3 mouth = new Vec3(signed(hole * 3 + 1), signed(hole * 3 + 2), signed(hole * 3 + 40)).normalize().scale(size);
                    crater |= mouth.distanceTo(cell) < 1.4 + 1.3 * noise(hole + 70);
                }
                BlockState rock = (crater ? noise(i) < .5 ? Blocks.TUFF : Blocks.ANDESITE : noise(i) < .12 ? Blocks.CALCITE : noise(i) < .2 ? Blocks.AMETHYST_BLOCK : Blocks.END_STONE).defaultBlockState();
                if (broken < 0) { cube(frame.at(cell.x * swell.x, cell.y * swell.z, cell.z * swell.y), frame.turn, rock, 1.02 * swell.x, 1.02 * swell.z, 1.02 * swell.y, lit); continue; }
                Vec3 from = frame.at(cell.x, cell.y, cell.z), way = from.subtract(center).normalize();
                Vec3 at = AshFire.fall(from, way.multiply(1, .4, 1).scale(.25 + .45 * noise(i + 3)).add(0, .18 + .3 * noise(i + 5), 0), broken, .024);
                double left = 1 - step(24, 40, broken);
                if (at.y > act.at.y - 1) { cube(at, spin(i, broken), rock, left, left, left, lit); }
            }
        }
        if (broken < 0) {
            halo(center, 11.5 * swell.x, 0x8E5AC4, .55F);
            for (int i = 0; i < 3; i++) {
                NinthClip.Bone orbit = act.bone("orbita." + i);
                double reach = (8.4 + i * 1.3) * orbit.size().x;
                ink.ring(center, orbit.x(), orbit.y(), reach, 0, 60, .3, 0x543078, .9F);
                light.ring(center, orbit.x(), orbit.y(), reach, 0, 60, .22, 0xC79AF0, .9F);
                // A small moon of the moon, so that the turn is seen.
                Vec3 pebble = ArcaneMesh.radial(center, orbit.x(), orbit.y(), reach, i * 2.1);
                cube(pebble, Frame.of(orbit).turn, Blocks.AMETHYST_BLOCK.defaultBlockState(), .9 * swell.x, .9 * swell.x, .9 * swell.x, LightTexture.FULL_BRIGHT);
            }
        }
        for (int i = 0; i < 6 && age < lands; i++) {
            // Weight comes down in rings, always ahead of the moon.
            double down = (age * .045 + i / 6.0) % 1;
            Vec3 at = act.at.add(0, (center.y - act.at.y - 5) * (1 - down) * Math.min(1, age / 20), 0);
            float alpha = (float) (Math.sin(Math.PI * down) * Math.min(1, age / 14));
            ink.ring(at, EAST, SOUTH, 5 + 6 * down, 0, 56, .22, 0x543078, alpha * .8F);
            light.ring(at, EAST, SOUTH, 5 + 6 * down, 0, 56, .16, 0xC79AF0, alpha);
        }
        for (int i = 0; i < 26 && age < lands; i++) {
            double life = (age * .016 + noise(act.seed + i)) % 1, small = .55 * Math.sin(Math.PI * life) * (.5 + noise(i));
            cube(act.polar(3 + 10 * noise(i + 4), noise(i + 8) * TURN, 7 * life * life), spin(i, age * .4), act.soil[i % 6], small, small, small, act.lit(4));
        }
        double hit = age - lands;
        shock(act.at, hit, 22, act.secret.radius, 0x28143E, 0xE4C8FF);
        shock(act.at, broken, 26, act.secret.radius + 9, 0x3A2050, 0xC79AF0);
        debris(act, act.at, hit, 40, 2.2, 0);
        if (hit >= 0) {
            fire.cracks(act.at.add(0, LIFT, 0), EAST, SOUTH, 2, 15 * ease(hit / 6), 16, act.seed, .36, .9, 1 - step(30, 56, hit));
            if (hit < 8) { for (int i = 0; i < 12; i++) { jag(center.add(new Vec3(signed(i), signed(i + 4), signed(i + 8)).normalize().scale(6.9)), center.add(new Vec3(signed(i + 1), signed(i + 5), signed(i + 9)).normalize().scale(6.9)), .5, 6, .16, 0x543078, 0xF0DCFF, 1, i * 7); } }
            halo(act.at.add(0, 4, 0), 18 * ease(hit / 5), 0xE4C8FF, (float) Math.max(0, 1 - hit / 14));
            halo(act.at.add(0, 4, 0), 20 * ease(broken / 5), 0xF8ECFF, broken < 0 ? 0 : (float) Math.max(0, 1 - broken / 12));
        }
    }
}
