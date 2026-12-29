package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.StoneOrbit;
import com.arcanegrimoires.net.OrbitCue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Órbita Defensiva: six blocks that look like the ground around the caster come out of it and go around. The one that is
 * nearest to a hit gets in the way and breaks, and the others can be thrown. How they come out, float and shake, and what the
 * caster does meanwhile, was animated in Blender (assets/arcane_grimoires/orbit). StoneOrbit decides which stone does what.
 */
public final class OrbitView {
    private static final Map<Integer, OrbitView> ORBITS = new HashMap<>();
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final List<Rubble> RUBBLE = new ArrayList<>();
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1);
    /** Edges of the blocks, as in the Blender file. */
    private static final float[] SIZES = {.5F, .42F, .47F, .53F, .4F, .45F};
    private static final float TILT = .2F, CLEAR = .32F;
    /** Ticks of trembling before the end, and how long a stone takes to get in front of a hit. */
    private static final int WARNING = 44, REACT = 2;
    private static ClientLevel world;

    private record Look(BlockState top, BlockState under, BlockPos source) {}

    private final long sequence;
    private final int start;
    private final Look[] looks = new Look[StoneOrbit.STONES];
    /** How much higher the ground is where each stone comes from than under the caster. */
    private final double[] ground = new double[StoneOrbit.STONES];
    private final double[] goals = StoneOrbit.places();
    private double[] places = goals.clone(), oldPlaces = goals.clone();
    private int left;
    private Vec3 drift = Vec3.ZERO, oldDrift = Vec3.ZERO;
    private Vec3 origin = Vec3.ZERO;

    private OrbitView(OrbitCue cue, int start, Vec3 origin) {
        sequence = cue.sequence();
        this.start = start;
        this.origin = origin;
        left = cue.left();
        StoneOrbit.spread(goals, left);
        System.arraycopy(goals, 0, places, 0, places.length);
        System.arraycopy(goals, 0, oldPlaces, 0, places.length);
        for (int i = 0; i < looks.length; i++) { sample(i); }
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(OrbitCue.ID, (cue, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (world != context.client().level) {
                clear();
                world = context.client().level;
            }
            if (world != null && world.getEntity(cue.player()) instanceof AbstractClientPlayer player) { accept(cue, player, ArcaneScene.now()); }
        });
    }

    static boolean visible() { return !ORBITS.isEmpty() || !SHOTS.isEmpty() || !RUBBLE.isEmpty(); }

    static void clear() {
        ORBITS.clear();
        SHOTS.clear();
        RUBBLE.clear();
        world = null;
    }

    private static void accept(OrbitCue cue, AbstractClientPlayer player, int tick) {
        int stone = Mth.clamp(cue.value(), 0, StoneOrbit.STONES - 1);
        if (cue.kind() == OrbitCue.Kind.STATE) {
            var orbit = new OrbitView(cue, tick - cue.value(), player.position());
            ORBITS.put(cue.player(), orbit);
            if (cue.value() == 0) { gesture(player, "arranca", false, tick); }
            return;
        }
        if (cue.kind() == OrbitCue.Kind.THROW || cue.kind() == OrbitCue.Kind.HIT) {
            for (var shot : SHOTS) {
                if (shot.player != cue.player() || shot.sequence != cue.sequence() || shot.stone != stone) { continue; }
                if (cue.kind() == OrbitCue.Kind.THROW) { shot.launch(cue, tick); }
                else { shot.end = cue.point(); }
            }
            return;
        }
        var orbit = ORBITS.get(cue.player());
        if (orbit == null || orbit.sequence != cue.sequence()) { return; }
        var from = orbit.place(player, stone, tick, 1);
        if (cue.kind() == OrbitCue.Kind.GUARD) {
            SHOTS.add(Shot.guard(cue, orbit.looks[stone], stone, from, orbit.turn(stone, tick, 1), tick));
            var side = cue.point().yRot((player.yBodyRot - 180) * Mth.DEG_TO_RAD);
            gesture(player, "cubre", side.x > 0, tick);
        } else if (cue.kind() == OrbitCue.Kind.DRAW) {
            SHOTS.add(Shot.draw(cue, orbit.looks[stone], stone, from, orbit.turn(stone, tick, 1), tick));
            // One hand after the other, and the first one is the one that it is used to.
            boolean second = Integer.bitCount(cue.left()) % 2 == 0;
            gesture(player, "lanza", player.getMainArm() == HumanoidArm.LEFT != second, tick);
        } else {
            for (int i = 0; i < StoneOrbit.STONES; i++) {
                if ((cue.left() >> i & 1) != 0) { orbit.drop(player, i, tick); }
            }
            ORBITS.remove(cue.player());
            return;
        }
        orbit.left = cue.left();
        StoneOrbit.spread(orbit.goals, orbit.left);
    }

    static void tick(ClientLevel level, int tick) {
        GESTURES.values().removeIf(gesture -> gesture.done(tick));
        if (level != world) { return; }
        ORBITS.entrySet().removeIf(entry -> !(level.getEntity(entry.getKey()) instanceof AbstractClientPlayer player)
                || !entry.getValue().update(player, tick));
        SHOTS.removeIf(shot -> shot.update(tick));
        RUBBLE.removeIf(rubble -> rubble.update(tick));
    }

    private boolean update(AbstractClientPlayer player, int tick) {
        int age = tick - start;
        // The server says when it ends. This is only for the ones that never heard.
        if (age > StoneOrbit.DURATION + 40 || !player.isAlive() || player.isSpectator()) { return false; }
        oldPlaces = places.clone();
        for (int i = 0; i < places.length; i++) { places[i] += Math.IEEEremainder(goals[i] - places[i], Math.TAU) * .2; }
        var moved = new Vec3(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo);
        oldDrift = drift;
        drift = drift.lerp(moved.lengthSqr() > 9 ? Vec3.ZERO : moved, .3);
        var clip = clip();
        if (age <= StoneOrbit.RISE && clip != null) {
            for (int i = 0; i < StoneOrbit.STONES; i++) {
                var at = place(player, i, tick, 0);
                double surface = origin.y + ground[i], before = at.y - (place(player, i, tick, 1).y - at.y);
                float edge = SIZES[i] * .5F;
                if (age > 2 && age < 9 && (age + i) % 3 == 0) { LiftView.dust(world, looks[i].top, looks[i].under, new Vec3(at.x, surface + .05, at.z), 2, .1); }
                if (before - edge <= surface - .12 && at.y - edge > surface - .12) {
                    LiftView.dust(world, looks[i].top, looks[i].under, new Vec3(at.x, surface + .08, at.z), 16, .17);
                    LiftView.sound(world, at, looks[i].top.getSoundType().getBreakSound(), .75F, .55F + .04F * i);
                }
            }
        }
        int remaining = StoneOrbit.DURATION - age;
        if (remaining > 0 && remaining <= WARNING && remaining % Math.max(4, remaining / 5) == 0) {
            int i = tick % StoneOrbit.STONES;
            if ((left >> i & 1) != 0) {
                var at = place(player, i, tick, 1);
                LiftView.dust(world, looks[i].top, looks[i].under, at, 3, .08);
                LiftView.sound(world, at, looks[i].top.getSoundType().getHitSound(), .5F, .6F);
            }
        }
        return true;
    }

    /** Each stone looks like the ground that it comes from. Cast in mid-air, they come from whatever is further below. */
    private void sample(int i) {
        double angle = StoneOrbit.places()[i] + (StoneOrbit.TURNED * .08);
        var pos = BlockPos.containing(origin.x + Math.sin(angle) * 1.95, origin.y + 1.2, origin.z - Math.cos(angle) * 1.95).mutable();
        looks[i] = new Look(Blocks.STONE.defaultBlockState(), Blocks.STONE.defaultBlockState(), pos.immutable());
        for (int depth = 0; depth < 48 && pos.getY() >= world.getMinBuildHeight(); depth++, pos.move(0, -1, 0)) {
            var state = world.getBlockState(pos);
            if (!LiftView.solid(state)) { continue; }
            var next = world.getBlockState(pos.below());
            looks[i] = new Look(state, LiftView.solid(next) ? next : state, pos.immutable());
            double top = pos.getY() + state.getShape(world, pos).max(net.minecraft.core.Direction.Axis.Y);
            ground[i] = Mth.clamp(top - origin.y, -3, 1);
            return;
        }
    }

    // --- Where everything is ---

    private static BlenderClip clip() { return BlenderClip.of("orbit", "orbita"); }

    /** What the Blender file says about a stone, from its place in a ring that does not turn. */
    private static float[] channels(BlenderClip clip, int stone, float age) {
        var track = clip.part("stone_" + stone);
        var out = new float[BlenderClip.CHANNELS];
        if (age < StoneOrbit.RISE) {
            track.sample(clip.mark("arranca") + Math.max(0, age), out);
            return out;
        }
        int turn = clip.mark("gira fin") - clip.mark("gira"), shake = clip.mark("tiembla fin") - clip.mark("tiembla");
        track.sample(clip.mark("gira") + (age - StoneOrbit.RISE) % turn, out);
        float doom = Mth.clamp(1 - (StoneOrbit.DURATION - age) / WARNING, 0, 1);
        if (doom > 0) {
            var shaken = new float[BlenderClip.CHANNELS];
            var still = new float[BlenderClip.CHANNELS];
            track.sample(clip.mark("tiembla") + age % shake, shaken);
            track.sample(clip.mark("gira"), still);
            for (int i = 0; i < out.length; i++) { out[i] += (shaken[i] - still[i]) * doom; }
        }
        return out;
    }

    private static double turned(BlenderClip clip, float age) {
        return age < StoneOrbit.RISE ? -clip.part("ring").at(BlenderClip.RY, clip.mark("arranca") + Math.max(0, age)) : StoneOrbit.turned(age);
    }

    private double angle(BlenderClip clip, float[] channels, int stone, float age, float partial) {
        double home = Math.TAU * stone / StoneOrbit.STONES;
        double x = Math.sin(home) * StoneOrbit.RADIUS + channels[BlenderClip.X] / 16, z = -Math.cos(home) * StoneOrbit.RADIUS + channels[BlenderClip.Z] / 16;
        double place = oldPlaces[stone] + Math.IEEEremainder(places[stone] - oldPlaces[stone], Math.TAU) * partial;
        return place + turned(clip, age) + Math.IEEEremainder(Mth.atan2(x, -z) - home, Math.TAU);
    }

    /** @return where a stone is now, in the world */
    private Vec3 place(AbstractClientPlayer player, int stone, int tick, float partial) {
        var clip = clip();
        var feet = player.getPosition(partial);
        if (clip == null) { return feet.add(0, 1, 0); }
        float age = tick - start + partial, risen = ProceduralPlayerPose.inOutSine((age - 9) / 12);
        var channels = channels(clip, stone, age);
        double home = Math.TAU * stone / StoneOrbit.STONES, angle = angle(clip, channels, stone, age, partial);
        double radius = Math.hypot(Math.sin(home) * StoneOrbit.RADIUS + channels[BlenderClip.X] / 16, -Math.cos(home) * StoneOrbit.RADIUS + channels[BlenderClip.Z] / 16);
        // The plane of the ring leans, and the way it leans slowly goes around too. They have weight, so they trail behind the caster.
        double height = StoneOrbit.HEIGHT + channels[BlenderClip.Y] / 16 + (TILT * Math.sin(angle - age * .035) - (ownEyes(player) ? CLEAR : 0)) * risen;
        var anchor = origin.add(0, ground[stone], 0).lerp(feet.subtract(oldDrift.lerp(drift, partial).scale(1.3)), risen);
        return anchor.add(Math.sin(angle) * radius, height, -Math.cos(angle) * radius);
    }

    /** Whoever looks out from the middle of the ring needs to see over it. */
    private static boolean ownEyes(AbstractClientPlayer player) {
        var client = Minecraft.getInstance();
        return client.getCameraEntity() == player && client.options.getCameraType().isFirstPerson();
    }

    private Quaternionf turn(int stone, int tick, float partial) {
        var clip = clip();
        if (clip == null) { return new Quaternionf(); }
        float age = tick - start + partial;
        var channels = channels(clip, stone, age);
        double turned = angle(clip, channels, stone, age, partial) - Math.TAU * stone / StoneOrbit.STONES;
        return new Quaternionf().rotationY((float) -turned).mul(new Quaternionf().rotationZYX(channels[BlenderClip.RZ], channels[BlenderClip.RY], channels[BlenderClip.RX]));
    }

    private void drop(AbstractClientPlayer player, int stone, int tick) {
        var at = place(player, stone, tick, 0);
        var speed = place(player, stone, tick, 1).subtract(at).scale(.7);
        RUBBLE.add(new Rubble(looks[stone], at, turn(stone, tick, 0), new Vec3(speed.x, Math.min(speed.y, 0), speed.z), SIZES[stone], tick, true));
    }

    // --- The caster ---

    private static final Map<Integer, Gesture> GESTURES = new HashMap<>();

    /** @param before what it was doing, to go from one to the other */
    private record Gesture(String name, boolean mirrored, int start, Gesture before) {
        int length() {
            var clip = clip();
            return clip == null ? 0 : clip.mark(name + " fin") - clip.mark(name);
        }
        boolean done(int tick) { return tick - start > length(); }
        float weight(float age) { return ProceduralPlayerPose.inOutSine(age / 2.5F) * (1 - ProceduralPlayerPose.inOutSine((age - length() + 4) / 4)); }
        float[] at(String part, float age) {
            var clip = clip();
            var out = new float[BlenderClip.CHANNELS];
            clip.part(mirrored ? BlenderClip.opposite(part) : part).sample(clip.mark(name) + Mth.clamp(age, 0, length()), out);
            if (mirrored) { for (int i : new int[]{BlenderClip.X, BlenderClip.RY, BlenderClip.RZ}) { out[i] = -out[i]; } }
            return out;
        }
    }

    private static void gesture(AbstractClientPlayer player, String name, boolean mirrored, int tick) {
        var before = GESTURES.get(player.getId());
        GESTURES.put(player.getId(), new Gesture(name, mirrored, tick, before == null || before.done(tick) ? null : new Gesture(before.name, before.mirrored, before.start, null)));
    }

    private static Gesture gesture(Player player) {
        return player.isSpectator() || player.isSleeping() || player.isPassenger() || player.isFallFlying() || player.isSwimming() || clip() == null ? null : GESTURES.get(player.getId());
    }

    /** How busy the caster's upper body is with the stones. */
    static float gesture(Player player, float partial) {
        var gesture = gesture(player);
        return gesture == null ? 0 : weight(gesture, partial);
    }

    private static float weight(Gesture gesture, float partial) {
        float now = ArcaneScene.now() + partial, weight = Mth.clamp(gesture.weight(now - gesture.start), 0, 1);
        return gesture.before == null ? weight : Math.max(weight, Mth.clamp(gesture.before.weight(now - gesture.before.start), 0, 1) * (1 - ProceduralPlayerPose.inOutSine((now - gesture.start) / 2.5F)));
    }

    private static float[] sample(Gesture gesture, String part, float now) {
        var out = gesture.at(part, now - gesture.start);
        if (gesture.before == null) { return out; }
        float mix = ProceduralPlayerPose.inOutSine((now - gesture.start) / 2.5F);
        if (mix < 1) {
            var old = gesture.before.at(part, now - gesture.before.start);
            BlenderClip.nearest(old, out[BlenderClip.RX], out[BlenderClip.RY], out[BlenderClip.RZ]);
            for (int i = 0; i < out.length; i++) { out[i] = Mth.lerp(mix, old[i], out[i]); }
        }
        return out;
    }

    /** The legs only take part when they have nothing better to do. */
    private static float planted(Player player, float partial) {
        return player.onGround() && !player.isCrouching() ? 1 - Mth.clamp(player.walkAnimation.speed(partial) * 2.4F, 0, 1) : 0;
    }

    static void root(Player player, PoseStack stack, float partial) {
        var gesture = gesture(player);
        if (gesture == null) { return; }
        var hips = sample(gesture, "hips", ArcaneScene.now() + partial);
        stack.translate(0, hips[BlenderClip.Y] / 16 * weight(gesture, partial) * planted(player, partial), 0);
    }

    public static void pose(HumanoidModel<?> model, Player player, float partial) {
        var gesture = gesture(player);
        if (gesture == null) { return; }
        var clip = clip();
        float now = ArcaneScene.now() + partial, weight = weight(gesture, partial), legs = weight * planted(player, partial);
        // The hips move back and forth too, but the model turns around the feet, so the torso takes it.
        LiftView.limb(model.rightLeg, sample(gesture, "right_leg", now), clip.part("right_leg"), legs);
        LiftView.limb(model.leftLeg, sample(gesture, "left_leg", now), clip.part("left_leg"), legs);
        LiftView.limb(model.body, sample(gesture, "body", now), clip.part("body"), weight);
        if (!GrimoireCarryLayer.hasShield(player, true)) { LiftView.limb(model.rightArm, sample(gesture, "right_arm", now), clip.part("right_arm"), weight); }
        if (!GrimoireCarryLayer.hasShield(player, false)) { LiftView.limb(model.leftArm, sample(gesture, "left_arm", now), clip.part("left_arm"), weight); }
        var head = sample(gesture, "head", now);
        var rest = model.head.getInitialPose();
        model.head.x += (head[BlenderClip.X] - rest.x) * weight;
        model.head.y += (head[BlenderClip.Y] - rest.y) * weight;
        model.head.z += (head[BlenderClip.Z] - rest.z) * weight;
        model.head.xRot += head[BlenderClip.RX] * weight * .6F;
        model.head.yRot += head[BlenderClip.RY] * weight * .6F;
        model.head.zRot += head[BlenderClip.RZ] * weight * .6F;
    }

    // --- Stones on their own ---

    /** A stone that left the ring, to stop a hit or to be thrown. */
    private static final class Shot {
        final int player, stone, start;
        final long sequence;
        final Look look;
        final Vec3 from;
        final Quaternionf turn;
        /** Where it stops the hit, from the feet of the caster. */
        final Vec3 guard;
        Vec3 launched, speed = Vec3.ZERO, end;
        int launchedAt;

        private Shot(OrbitCue cue, Look look, int stone, Vec3 from, Quaternionf turn, Vec3 guard, int tick) {
            player = cue.player();
            sequence = cue.sequence();
            this.look = look;
            this.stone = stone;
            this.from = from;
            this.turn = turn;
            this.guard = guard;
            start = tick;
        }

        static Shot guard(OrbitCue cue, Look look, int stone, Vec3 from, Quaternionf turn, int tick) { return new Shot(cue, look, stone, from, turn, cue.point(), tick); }
        static Shot draw(OrbitCue cue, Look look, int stone, Vec3 from, Quaternionf turn, int tick) { return new Shot(cue, look, stone, from, turn, null, tick); }

        void launch(OrbitCue cue, int tick) {
            launched = cue.point();
            speed = cue.way();
            launchedAt = tick;
        }

        Vec3 at(int tick, float partial) {
            if (launched != null) { return launched.add(speed.scale(tick - launchedAt + partial)); }
            if (!(world.getEntity(player) instanceof AbstractClientPlayer caster)) { return from; }
            float age = tick - start + partial;
            var feet = caster.getPosition(partial);
            if (guard != null) { return from.lerp(feet.add(guard), ProceduralPlayerPose.outCubic(age / REACT)); }
            var look = caster.getViewVector(partial);
            var right = Vec3.directionFromRotation(0, caster.getViewYRot(partial)).yRot(-Mth.HALF_PI);
            var goal = StoneOrbit.hand(caster.getEyePosition(partial), look, right).subtract(look.scale(.35 * Mth.sin(Mth.PI * Mth.clamp(age / StoneOrbit.WINDUP, 0, 1))));
            return from.lerp(goal, ProceduralPlayerPose.inOutSine(age / StoneOrbit.WINDUP));
        }

        Quaternionf turn(int tick, float partial) {
            float age = tick - start + partial;
            var axis = speed.lengthSqr() < 1E-4 ? NORTH : speed.normalize();
            return new Quaternionf().rotationAxis(launched == null ? 0 : age * .5F, (float) -axis.z, 0, (float) axis.x).mul(turn);
        }

        /** @return whether nothing is left of it */
        boolean update(int tick) {
            if (guard != null) {
                if (tick - start < REACT) { return false; }
                burst(at(tick, 0), guard.multiply(1, 0, 1).normalize().scale(.1).add(0, .06, 0), tick);
                return true;
            }
            if (end != null) {
                burst(end, speed.scale(-.05).add(0, .08, 0), tick);
                return true;
            }
            boolean lost = launched == null ? tick - start > 12 : tick - launchedAt >= Math.ceil(StoneOrbit.RANGE / StoneOrbit.SPEED);
            if (lost) {
                burst(at(tick, 0), speed.scale(.2), tick);
                return true;
            }
            if (launched != null && (tick - start) % 2 == 0) { LiftView.dust(world, look.top, look.under, at(tick, 0), 1, .05); }
            return false;
        }

        private void burst(Vec3 at, Vec3 way, int tick) {
            LiftView.dust(world, look.top, look.under, at, 18, .2);
            LiftView.sound(world, at, look.top.getSoundType().getBreakSound(), 1, .7F);
            RUBBLE.add(new Rubble(look, at, turn(tick, 0), way, SIZES[stone], tick, false));
        }
    }

    /** What is left of a stone: eight pieces that fly apart. The ones that drop at the end stay whole until they find the ground. */
    private static final class Rubble {
        static final int LIFE = 16;
        final Look look;
        final Quaternionf turn;
        final float size;
        /** How hard it breaks. */
        float force = 1;
        Vec3 at, old, speed;
        boolean whole;
        int start;
        double floor;

        Rubble(Look look, Vec3 at, Quaternionf turn, Vec3 speed, float size, int tick, boolean whole) {
            this.look = look;
            this.at = old = at;
            this.turn = turn;
            this.speed = speed;
            this.size = size;
            this.whole = whole;
            start = tick;
            floor = floor(at);
        }

        private static double floor(Vec3 at) {
            var hit = world.clip(new ClipContext(at, at.add(0, -24, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
            return hit.getType() == HitResult.Type.MISS ? -1E6 : hit.getLocation().y;
        }

        boolean update(int tick) {
            old = at;
            if (!whole) { return tick - start > LIFE; }
            speed = speed.add(0, -.055, 0);
            at = at.add(speed);
            if (at.y - size * .4 <= floor || tick - start > 50) {
                at = new Vec3(at.x, Math.max(at.y, floor + size * .45), at.z);
                old = at;
                whole = false;
                start = tick;
                speed = new Vec3(speed.x * .4, .05, speed.z * .4);
                force = .4F;
                LiftView.dust(world, look.top, look.under, at, 12, .16);
                LiftView.sound(world, at, look.top.getSoundType().getBreakSound(), .6F, .75F);
            }
            return false;
        }

        void render(PoseStack stack, MultiBufferSource buffers, int tick, float partial) {
            int light = LevelRenderer.getLightColor(world, BlockPos.containing(at.x, at.y + .1, at.z));
            float age = tick - start + partial;
            if (whole) {
                LiftView.block(stack, buffers, world, look.top, look.source, old.lerp(at, partial), new Quaternionf().rotationX(age * .12F).mul(turn), size, light);
                return;
            }
            float piece = size * .5F * (1 - ProceduralPlayerPose.inOutSine((age - 5) / (LIFE - 5)));
            if (piece < .02F) { return; }
            for (int i = 0; i < 8; i++) {
                var corner = turn.transform(new org.joml.Vector3f((i & 1) - .5F, (i >> 1 & 1) - .5F, (i >> 2 & 1) - .5F));
                double apart = size * .5 + (.08 + .02 * (i % 3)) * force * age;
                double y = at.y + corner.y * apart + speed.y * age - .02 * age * age;
                float spin = age * (.14F + .05F * (i % 5)) * (i % 2 * 2 - 1);
                LiftView.block(stack, buffers, world, (i & 2) != 0 ? look.top : look.under, look.source,
                        new Vec3(at.x + corner.x * apart + speed.x * age, Math.max(y, floor + piece * .5), at.z + corner.z * apart + speed.z * age),
                        LiftView.tumble(spin, spin * .7F).mul(turn), piece, light);
            }
        }
    }

    // --- Drawing ---

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, ClientLevel level, Vec3 eye, int tick, float partial) {
        if (level != world || clip() == null) { return; }
        ORBITS.forEach((id, orbit) -> {
            if (level.getEntity(id) instanceof AbstractClientPlayer player && player.distanceToSqr(eye) < 96 * 96) { orbit.draw(stack, buffers, mesh, player, tick, partial); }
        });
        for (var shot : SHOTS) {
            if (shot.from.distanceToSqr(eye) > 120 * 120) { continue; }
            var at = shot.at(tick, partial);
            boulder(stack, buffers, shot.look, at, shot.turn(tick, partial), SIZES[shot.stone], (tick + partial) * .3F, shot.speed, 1, at.y);
            if (shot.launched != null) {
                // The gravity that pushes it: a tail, and rings that it leaves behind.
                var way = shot.speed.normalize();
                float age = tick - shot.launchedAt + partial;
                double tail = Math.min(age * StoneOrbit.SPEED, 2.6);
                mesh.cross(at, at.subtract(way.scale(tail * .45)), .2, PALE, .5F);
                mesh.cross(at.subtract(way.scale(tail * .45)), at.subtract(way.scale(tail)), .1, VIOLET, .4F);
                var side = Math.abs(way.y) > .95 ? EAST : way.cross(new Vec3(0, 1, 0)).normalize();
                var up = side.cross(way);
                // Up close the first one would fill the view.
                boolean own = level.getEntity(shot.player) instanceof AbstractClientPlayer player && ownEyes(player);
                for (int i = own ? 1 : 0; i < 4; i++) {
                    float born = i * 2, older = age - born;
                    if (older < 0 || older > 9) { continue; }
                    mesh.ring(shot.launched.add(way.scale(born * StoneOrbit.SPEED)), side, up, .28 + .065 * older, older * .1, 18, .05, i % 2 == 0 ? PALE : VIOLET, .8F * (1 - older / 9));
                }
            }
        }
        for (var rubble : RUBBLE) {
            if (rubble.at.distanceToSqr(eye) < 96 * 96) { rubble.render(stack, buffers, tick, partial); }
        }
    }

    private void draw(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, AbstractClientPlayer player, int tick, float partial) {
        float age = tick - start + partial, time = age * .3F;
        for (int i = 0; i < StoneOrbit.STONES; i++) {
            if ((left >> i & 1) == 0) { continue; }
            var at = place(player, i, tick, partial);
            float out = ProceduralPlayerPose.inOutSine((age - 9 - i * .8F) / 8);
            boulder(stack, buffers, looks[i], at, turn(i, tick, partial), SIZES[i], time + i * 2, oldDrift.lerp(drift, partial), out, Math.max(at.y, origin.y + ground[i]));
            // Until they come out, the gravity closes in around each one.
            float grip = age / (8 + i * .8F);
            if (grip < 1) {
                var spot = new Vec3(at.x, origin.y + ground[i] + .04, at.z);
                for (int k = 0; k < 2; k++) {
                    float run = Mth.frac(grip * 1.6F + k * .5F);
                    mesh.ring(spot, EAST, NORTH, .85 - .5 * run, time * (k * 2 - 1), 18, .06, k == 0 ? PALE : VIOLET, .85F * Mth.sin(Mth.PI * run));
                }
            }
            // The tail follows the way that the stone came.
            Vec3 before = at;
            for (int k = 1; k <= 7; k++) {
                float back = Math.max(9 + i * .8F, age - k * .62F);
                int whole = (int) Math.floor(back);
                var next = place(player, i, start + whole, back - whole).add(player.getPosition(partial).subtract(player.getPosition(back - whole)).scale(ProceduralPlayerPose.inOutSine((back - 9) / 12)));
                mesh.cross(before, next, .19 * (1 - k / 8F), k < 3 ? PALE : VIOLET, out * .75F * (1 - k / 8F));
                before = next;
            }
        }
    }

    /** A block, and the bits of ground that were torn out with it and go around it. @param lit height at which the light is taken, since inside the ground there is none */
    private static void boulder(PoseStack stack, MultiBufferSource buffers, Look look, Vec3 at, Quaternionf turn, float size, float time, Vec3 motion, float loose, double lit) {
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(at.x, lit + .2, at.z));
        LiftView.block(stack, buffers, world, look.top, look.source, at, turn, size, light);
        if (loose <= 0) { return; }
        for (int i = 0; i < 3; i++) {
            float bit = (.08F + .035F * i) * loose, around = time * (.45F + .12F * i) + i * 2.1F;
            var spot = new org.joml.Vector3f(Mth.cos(around), .35F * Mth.sin(around * 1.3F + i), Mth.sin(around)).mul(size * (.78F + .1F * i));
            var trail = motion.scale(-.25 * (i + 1));
            LiftView.block(stack, buffers, world, look.under, look.source, at.add(spot.x + trail.x, spot.y + trail.y, spot.z + trail.z), LiftView.tumble(around, around * .7F), bit, light);
        }
    }
}
