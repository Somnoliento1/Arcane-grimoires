package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.AshMageEntity;
import com.arcanegrimoires.magic.CorruptedMageEntity;
import com.arcanegrimoires.magic.ElementalMageEntity;
import com.arcanegrimoires.magic.StoneMageEntity;
import com.arcanegrimoires.magic.ThunderMageEntity;
import com.arcanegrimoires.net.MageCue;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/** The fire, the stones and the sparks around the corrupted mages, and those spells of theirs no player casts. */
public final class MageView {
    private static final double FAR = 72 * 72;
    private static final int WHIP_LIFE = 11, BURST_LIFE = 26, CINDER_LIFE = 14, DISCHARGE_LIFE = 10, FALL = 18;
    /** Ticks an empty anchor takes to come back, and one that drags someone. */
    private static final int REEL = 7, HAUL = CorruptedMageEntity.PULLED - CorruptedMageEntity.PULL;

    /** Where the flame of the head and the palm were in the last frame. */
    private record Joints(Vec3 head, Vec3 palm) {}

    private static final class Moment {
        final MageCue cue;
        final int start;
        /** For a cinder and an anchor, where and when it stopped. */
        Vec3 end;
        int ended = -1;
        /** For an anchor, whom it caught, or -1, and how long it waits until he pulls. */
        int caught = -1, wait;

        Moment(MageCue cue, int start) {
            this.cue = cue;
            this.start = start;
        }

        boolean over() {
            int age = tick - start;
            return switch (cue.kind()) {
                case CINDER -> ended >= 0 ? tick - ended > CINDER_LIFE : age > cue.ticks() + 2;
                case WHIP -> age > WHIP_LIFE;
                case METEOR -> age > cue.ticks() + BURST_LIFE;
                case AIM -> age > cue.ticks();
                case DISCHARGE -> age > DISCHARGE_LIFE;
                case ANCHOR_AIM -> age > cue.ticks() + 6;
                case ANCHOR -> ended >= 0 ? tick - ended > wait + (caught >= 0 ? HAUL + 3 : REEL) : age > cue.ticks() + REEL;
                case TENTACLE -> age > cue.ticks() + TideView.TENTACLE_REST;
                case WAVE -> age > cue.ticks() + TideView.WAVE_FADE;
                case GEYSER -> age > TideView.GEYSER_LIFE;
                case CINDER_HIT, ANCHOR_HIT -> true;
            };
        }
    }

    private static final List<Moment> MOMENTS = new ArrayList<>();
    private static final Map<Integer, Joints> JOINTS = new HashMap<>();
    /** What each mage is casting and since when. */
    private static final Map<Integer, int[]> CASTS = new HashMap<>();
    private static final Map<Integer, StoneProp[]> SHELLS = new HashMap<>();
    private static MultiBufferSource.BufferSource solids, inks, lights;
    private static ClientLevel world;
    private static int tick;

    private MageView() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MageCue.ID, (cue, context) -> {
            select(context.client().level);
            if (world != null) { hear(cue); }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            select(client.level);
            if (world == null || client.isPaused()) { return; }
            tick++;
            MOMENTS.removeIf(Moment::over);
            for (var entity : world.entitiesForRendering()) {
                if (!(entity instanceof ElementalMageEntity mage)) { continue; }
                var cast = CASTS.get(mage.getId());
                if (cast == null || cast[0] != mage.casting()) { CASTS.put(mage.getId(), new int[]{mage.casting(), tick}); }
            }
            if (tick % 40 == 0) {
                SHELLS.keySet().removeIf(id -> world.getEntity(id) == null);
                CASTS.keySet().removeIf(id -> world.getEntity(id) == null);
            }
        });
        WorldRenderEvents.AFTER_ENTITIES.register(MageView::shells);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(MageView::render);
    }

    private static void hear(MageCue cue) {
        switch (cue.kind()) {
            case CINDER_HIT -> {
                for (var moment : MOMENTS) {
                    if (moment.cue.kind() == MageCue.Kind.CINDER && moment.cue.mage() == cue.mage() && moment.cue.id() == cue.id() && moment.ended < 0) {
                        moment.end = cue.point();
                        moment.ended = tick;
                    }
                }
                return;
            }
            case ANCHOR_HIT -> {
                for (var moment : MOMENTS) {
                    if (moment.cue.kind() == MageCue.Kind.ANCHOR && moment.cue.mage() == cue.mage() && moment.ended < 0) {
                        moment.end = cue.point();
                        moment.ended = tick;
                        moment.caught = cue.id();
                        moment.wait = cue.ticks();
                    }
                }
                return;
            }
            // Only the last place he aimed at counts.
            case AIM, DISCHARGE -> MOMENTS.removeIf(moment -> moment.cue.kind() == MageCue.Kind.AIM && moment.cue.mage() == cue.mage());
            default -> {}
        }
        if (MOMENTS.size() < 128) { MOMENTS.add(new Moment(cue, tick)); }
    }

    private static void select(ClientLevel level) {
        if (level == world) { return; }
        MOMENTS.clear();
        JOINTS.clear();
        SHELLS.clear();
        CASTS.clear();
        world = level;
        tick = 0;
    }

    /** The renderer tells where the locator bones ended up, from his feet. */
    public static void joints(ElementalMageEntity mage, float partial, Vec3 head, Vec3 palm) {
        Vec3 feet = mage.getPosition(partial);
        JOINTS.put(mage.getId(), new Joints(feet.add(head), feet.add(palm)));
    }

    /** An anchor in the air: where its ring is and where its flukes point to. */
    public record Flight(Vec3 ring, Vec3 way) {}

    /** The anchor this mage has thrown, or nothing if it is in his hand. */
    public static Flight anchor(ElementalMageEntity mage, float partial) {
        if (!(mage instanceof CorruptedMageEntity) || mage.casting() != CorruptedMageEntity.ANCHOR) { return null; }
        for (var moment : MOMENTS) {
            if (moment.cue.kind() == MageCue.Kind.ANCHOR && moment.cue.mage() == mage.getId()) { return flight(moment, partial); }
        }
        return null;
    }

    private static Flight flight(Moment moment, float partial) {
        MageCue cue = moment.cue;
        double age = tick - moment.start + partial;
        Vec3 hand = palm(cue.mage(), partial), way = cue.other().normalize();
        if (hand == null) { hand = cue.point(); }
        Vec3 far = cue.point().add(cue.other().scale(Math.min(age, cue.ticks())));
        double back = (age - cue.ticks()) / REEL;
        if (moment.ended >= 0) {
            double since = tick - moment.ended + partial - moment.wait;
            far = moment.end;
            back = since / REEL;
            var victim = moment.caught < 0 ? null : world.getEntity(moment.caught);
            if (victim != null) {
                far = victim.getPosition(partial).add(0, victim.getBbHeight() * .55, 0);
                back = (since - HAUL) / 3;
            }
            Vec3 taut = far.subtract(hand);
            if (taut.lengthSqr() > .3) { way = taut.normalize(); }
        }
        // What the clue tells is where the flukes are: the ring goes behind.
        Vec3 ring = far.subtract(way.scale(.35));
        double t = smooth(Mth.clamp(back, 0, 1));
        return new Flight(ring.lerp(hand, t), way);
    }

    /** An estimate if he was not drawn in this frame, as when he is behind the player. */
    private static Vec3 palm(int mage, float partial) {
        var joints = JOINTS.get(mage);
        if (joints != null) { return joints.palm; }
        return world.getEntity(mage) instanceof ElementalMageEntity caster
                ? caster.getPosition(partial).add(Vec3.directionFromRotation(0, caster.yBodyRot).scale(.9)).add(0, 1.6, 0) : null;
    }

    private static List<ElementalMageEntity> mages(Vec3 eye) {
        var found = new ArrayList<ElementalMageEntity>();
        for (var entity : world.entitiesForRendering()) {
            if (entity instanceof ElementalMageEntity mage && mage.isAlive() && !mage.isInvisible() && mage.distanceToSqr(eye) < FAR) { found.add(mage); }
        }
        return found;
    }

    // ---------- the stones that take the blows ----------
    private static void shells(WorldRenderContext context) {
        if (world == null || context.world() != world || context.matrixStack() == null || context.consumers() == null) { return; }
        Vec3 eye = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(true), time = tick + partial;
        for (var mage : mages(eye)) {
            if (!(mage instanceof StoneMageEntity stone) || stone.shell() <= 0) { continue; }
            var props = SHELLS.computeIfAbsent(mage.getId(), id -> {
                var made = new StoneProp[StoneMageEntity.STONES];
                int tint = StoneProp.tint(Blocks.STONE.defaultBlockState());
                for (int i = 0; i < made.length; i++) { made[i] = new StoneProp(StoneProp.Shape.BOULDER, tint).play("fly", true, 0); }
                return made;
            });
            int light = LevelRenderer.getLightColor(world, BlockPos.containing(mage.position().add(0, 1.5, 0)));
            PoseStack stack = context.matrixStack();
            for (int i = 0; i < Math.min(stone.shell(), props.length); i++) {
                Vec3 at = shellStone(mage.getPosition(partial), i, time);
                stack.pushPose();
                stack.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
                stack.mulPose(Axis.YP.rotation(time * .09F + i * 2));
                stack.scale(.46F, .46F, .46F);
                props[i].render(stack, context.consumers(), time, light);
                stack.popPose();
            }
        }
    }

    private static Vec3 shellStone(Vec3 feet, int index, double time) {
        double angle = time * .085 + index * TURN / StoneMageEntity.STONES;
        return feet.add(Math.cos(angle) * 1.45, 1.15 + .3 * Math.sin(time * .07 + index * 2.1), Math.sin(angle) * 1.45);
    }

    // ---------- light ----------
    private static void render(WorldRenderContext context) {
        if (world == null || context.world() != world || context.matrixStack() == null) { return; }
        Vec3 eye = context.camera().getPosition();
        var mages = mages(eye);
        if (MOMENTS.isEmpty() && mages.isEmpty()) { return; }
        if (solids == null) {
            solids = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
            inks = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
            lights = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
        }
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(true), time = tick + partial;
        PoseStack stack = context.matrixStack();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        var ash = new AshFire(stack, type -> type == PIGMENT ? inks.getBuffer(type) : type == LIGHT ? lights.getBuffer(type) : solids.getBuffer(type), eye);
        var water = new TideView(ash, world, time);
        var storm = new CrimsonBolt(ash.light, ash.pigment, ash.solid, eye, time);
        for (var mage : mages) {
            var joints = JOINTS.get(mage.getId());
            // Out of sight.
            if (joints == null) { continue; }
            if (mage instanceof AshMageEntity) { burn(ash, mage, joints, time); }
            else if (mage instanceof CorruptedMageEntity drowned) {
                var cast = CASTS.get(mage.getId());
                water.soak(drowned, mage.getPosition(partial), joints.head, joints.palm, cast == null ? 0 : time - cast[1]);
            } else if (mage instanceof ThunderMageEntity) { charge(storm, mage, joints, partial, time); }
        }
        for (var moment : MOMENTS) {
            MageCue cue = moment.cue;
            if (cue.kind() != MageCue.Kind.AIM && cue.point().distanceToSqr(eye) > FAR) { continue; }
            double age = time - moment.start;
            switch (cue.kind()) {
                case CINDER -> cinder(ash, moment, age, time);
                case WHIP -> whip(ash, cue, age, partial);
                case METEOR -> meteor(ash, cue, age, time);
                case AIM -> aim(storm, ash, cue, age, partial, time);
                case DISCHARGE -> discharge(storm, cue, age);
                case ANCHOR_AIM -> water.aim(cue.point(), cue.other(), age, cue.ticks());
                case ANCHOR -> haul(water, moment, age, partial);
                case TENTACLE -> water.tentacle(cue.point(), cue.other(), age, cue.ticks(), cue.mage() * 7 + cue.id() * 31);
                case WAVE -> water.wave(cue.point(), cue.other(), age, cue.ticks(), cue.mage());
                case GEYSER -> water.geyser(cue.point(), age, cue.mage() * 5);
                default -> {}
            }
        }
        solids.endBatch();
        inks.endBatch();
        lights.endBatch();
        stack.popPose();
        JOINTS.clear();
    }

    // ---------- Abyssal Tides ----------
    private static void haul(TideView water, Moment moment, double age, float partial) {
        if (!(world.getEntity(moment.cue.mage()) instanceof CorruptedMageEntity mage) || mage.casting() != CorruptedMageEntity.ANCHOR) { return; }
        Vec3 hand = palm(mage.getId(), partial);
        var flight = flight(moment, partial);
        boolean pulled = moment.ended >= 0 && tick + partial - moment.ended > moment.wait;
        water.chain(hand, flight.ring, moment.ended < 0 ? .1 : pulled ? 0 : moment.caught < 0 ? .5 : .25);
        if (moment.ended < 0 && age <= moment.cue.ticks()) { water.trail(flight.ring.add(flight.way.scale(.6)), flight.way, age); }
        if (moment.ended >= 0) { water.caught(moment.end, tick + partial - moment.ended, mage.getId()); }
    }

    // ---------- Ash Flame ----------
    private static void burn(AshFire ash, ElementalMageEntity mage, Joints joints, double time) {
        int seed = mage.getId() * 7;
        boolean calling = mage.casting() == AshMageEntity.METEOR;
        for (int i = 0; i < 4; i++) {
            double angle = i * TURN / 4 + .6;
            Vec3 root = joints.head.add(Math.cos(angle) * .13, -.04, Math.sin(angle) * .13);
            ash.tongue(root, UP, (calling ? .62 : .42) * (.8 + .4 * noise(seed + i)), .2, seed + i, time * .9, .84, .9);
        }
        for (int i = 0; i < 4; i++) {
            double rise = Mth.frac(time * .022 + noise(seed + i));
            Vec3 at = joints.head.add(.45 * signed(seed + i + 9), -.9 + 2 * rise, .45 * signed(seed + i + 20));
            ash.ember(at, .022 * (1 - rise), .85 - .4 * rise, 1 - rise);
        }
        if (mage.casting() < 0) { return; }
        double size = calling ? .85 : .5;
        for (int i = 0; i < 5; i++) {
            ash.tongue(joints.palm, UP.add(.45 * signed(seed + i), 0, .45 * signed(seed + i + 5)), size * (.7 + .5 * noise(seed + i + 3)), .24 * size + .1, seed + i + 30, time * 1.4, .92, .9);
        }
        ash.glow(joints.palm, .28 + .2 * size, .85, .7);
    }

    private static void cinder(AshFire ash, Moment moment, double age, double time) {
        MageCue cue = moment.cue;
        double speed = cue.other().length();
        if (speed < .01) { return; }
        Vec3 axis = cue.other().scale(1 / speed);
        double reach = Math.min(speed * age, speed * cue.ticks());
        if (moment.end != null) { reach = Math.min(reach, Math.max(0, moment.end.subtract(cue.point()).dot(axis))); }
        int seed = cue.id() * 53;
        for (int i = 0; i * .5 < reach; i++) {
            double old = (speed * age - i * .5) / speed, life = old / 11;
            if (life < .08 || life >= 1) { continue; }
            Vec3 at = cue.point().add(axis.scale(i * .5)).add(signed(seed + i) * .015 * old, .012 * old, signed(seed + i + 1) * .015 * old);
            ash.puff(at, .1 + .018 * old, seed + i, .6 - .1 * old, .3 * (1 - life));
            if (i % 2 == 0) { ash.ember(at.add(0, -.004 * old * old, 0), .026 * (1 - life), .9 - .5 * life, 1 - life); }
        }
        if (moment.ended >= 0) {
            double since = time - moment.ended, bloom = ease(since / 4), fade = 1 - smooth(since / 7);
            ash.crown(moment.end, perpendicular(axis), perpendicular(axis).cross(axis), axis.scale(-1), .08 + .3 * bloom, 7, .6 * fade, .24 * fade, 1, time * 1.5, .92, fade);
            ash.glow(moment.end, .3 + .4 * bloom, .9, fade * fade);
            for (int i = 0; i < 4; i++) { ash.puff(moment.end.add(.3 * signed(seed + i) * bloom, .1 + .03 * since, .3 * signed(seed + i + 7) * bloom), .16 + .2 * bloom, seed + i, .7 - .1 * since, .45 * Math.max(0, 1 - since / CINDER_LIFE)); }
            return;
        }
        if (age > cue.ticks()) { return; }
        Vec3 at = cue.point().add(axis.scale(reach)), u = perpendicular(axis), v = axis.cross(u);
        double grown = ease((age + .5) / 2);
        ash.strip(t -> at.add(axis.scale(.15 - 1.35 * grown * t)).add(u.scale(.07 * t * Math.sin(t * 8 - time))), 8,
                t -> .42 * Math.pow(1 - t, .7) * Math.min(1, .5 + t * 3), t -> .94 - .6 * t, t -> (1 - t * t) * .95);
        for (int i = 0; i < 3; i++) {
            Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, v, .16, i * TURN / 3 + time * .4);
            ash.tongue(at.add(out.scale(.5)), axis.scale(-1).add(out), .75 * grown, .17, seed + i, time * 1.7, .88, .9);
        }
        ash.slag(at, .24, seed, time * .4, .8);
        ash.glow(at, .34, .85, .75);
    }

    /** It opens from his right and crosses in front of him, with the tip always late. */
    private static void whip(AshFire ash, MageCue cue, double age, float partial) {
        Vec3 way = cue.other(), right = new Vec3(-way.z, 0, way.x), hub = cue.point().add(0, 1.15, 0), palm = palm(cue.mage(), partial);
        Vec3 hand = palm == null ? hub : palm;
        double fade = 1 - smooth((age - 5) / (WHIP_LIFE - 5)), reach = AshMageEntity.WHIP_REACH * ease((age + 1) / 3);
        double sweep = 1.45 - 2.9 * smooth(age / 5.5);
        for (int echo = 0; echo < 4; echo++) {
            double lag = echo * .2, dim = fade * (1 - echo * .24);
            ash.strip(t -> {
                double angle = Math.min(1.5, sweep + lag + .75 * t * t), far = .35 + (reach - .35) * t;
                Vec3 at = hub.add(way.scale(Math.cos(angle) * far)).add(right.scale(Math.sin(angle) * far)).add(0, .35 * Math.sin(t * 5 + age * .8) * t - .25 * t, 0);
                return hand.lerp(at, smooth(Math.min(1, t * 2.6)));
            }, 18, t -> .16 + .34 * t * (1.05 - t) * 4, t -> .98 - .25 * t - lag * .5, t -> dim * Math.min(1, (1.02 - t) * 6));
        }
        for (int i = 0; i < 16; i++) {
            double angle = 1.4 - 2.8 * noise(i), birth = 5.5 * noise(i), old = age - birth;
            if (old < 0) { continue; }
            Vec3 out = way.scale(Math.cos(angle)).add(right.scale(Math.sin(angle)));
            Vec3 at = fall(hub.add(out.scale(1.8 + 2.4 * noise(i + 5))), out.scale(.09).add(0, .05, 0), old, .012);
            ash.ember(at, .035, .9 - old * .07, Math.max(0, 1 - old / 8));
        }
    }

    private static void meteor(AshFire ash, MageCue cue, double age, double time) {
        Vec3 ground = cue.point().add(0, .04, 0);
        double radius = cue.other().x, height = cue.other().y, left = cue.ticks() - age;
        int seed = Mth.floor(ground.x * 13 + ground.z * 7);
        if (left > 0) {
            double full = age / cue.ticks(), open = Math.min(1, age / 4);
            ash.seal(ground, EAST, SOUTH, radius, age * 2.4, open);
            // The mark fills up: when it reaches the edge, the rock is there.
            ash.shock(ground.add(0, .02, 0), EAST, SOUTH, radius * full, .7, .5 + .4 * full, .85 * open);
            ash.shock(ground.add(0, .02, 0), EAST, SOUTH, radius, .16, .62, open);
            for (int i = 0; i < 8; i++) {
                double angle = i * TURN / 8 + age * .06;
                ash.tongue(ArcaneMesh.radial(ground, EAST, SOUTH, radius, angle), UP, .25 + .4 * full, .2, seed + i, time, .75, open);
            }
            if (left > FALL) { return; }
            double t = 1 - left / FALL;
            Vec3 slant = new Vec3(.28 * signed(seed), 1, .28 * signed(seed + 1)).normalize();
            Vec3 at = ground.add(slant.scale(height * (1 - t * t) + .5)), u = perpendicular(slant), v = slant.cross(u);
            double length = 1.2 + 3.2 * t, big = ease(t * 4);
            ash.strip(k -> at.add(slant.scale(-.5 + length * k)).add(u.scale(.2 * k * Math.sin(k * 7 - time))), 10,
                    k -> 1.7 * big * Math.pow(1 - k, .7) * Math.min(1, .5 + k * 3), k -> .92 - .6 * k, k -> (1 - k * k) * .95);
            for (int i = 0; i < 7; i++) {
                double turn = i * TURN / 7 + time * .25;
                Vec3 out = ArcaneMesh.radial(Vec3.ZERO, u, v, .5 * big, turn);
                ash.tongue(at.add(out).subtract(slant.scale(.2)), slant.add(out.scale(.25)), length * .75, .5 * big, seed + i, time * 1.6, .88, .9);
            }
            ash.slag(at, 1.15 * big, seed, time * .2, .6);
            for (int i = 0; i < 4; i++) { ash.slag(at.add(ArcaneMesh.radial(Vec3.ZERO, u, v, .48 * big, i * TURN / 4 + time * .2)), .55 * big, seed + 9 + i, time * .3 + i, .7); }
            for (int i = 1; i < 9; i++) {
                double behind = i * .55;
                ash.puff(at.add(slant.scale(behind + .8)).add(.25 * signed(seed + i), 0, .25 * signed(seed + i + 3)), .3 + .07 * i, seed + i, .5 - .05 * i, .5 * t * (1 - i / 9.0));
            }
            ash.glow(at, 1.25 * big, .82, .7);
            return;
        }
        double since = -left, bloom = ease(since / 7), fade = 1 - smooth(since / 11), rest = 1 - since / BURST_LIFE;
        ash.scorch(ground, EAST, SOUTH, radius * (.7 + .3 * bloom), seed, .85 * smooth(rest * 2.5));
        ash.cracks(ground.add(0, .015, 0), EAST, SOUTH, .2, radius * (.5 + .5 * bloom), 9, seed, .14, .95 * rest, smooth(rest * 2));
        for (int i = 0; i < 14; i++) {
            Vec3 at = ArcaneMesh.radial(ground, EAST, SOUTH, radius * (.25 + .7 * bloom) * (.5 + .5 * noise(seed + i)), i * GOLDEN).add(0, .3 + since * .05 * (1 + noise(i)), 0);
            ash.puff(at, .4 + .6 * bloom, seed + i, .85 - since * .08, .6 * rest);
        }
        ash.shock(ground.add(0, .06, 0), EAST, SOUTH, .3 + (radius + .4) * bloom, .9, .7, fade);
        ash.crown(ground, EAST, SOUTH, UP, radius * (.2 + .6 * bloom), 14, 2 * fade + .05, .7 * fade + .03, .4 + .7 * bloom, time * 1.5, .94, fade);
        for (int i = 0; i < 5; i++) { ash.tongue(ground, UP.add(.3 * signed(seed + i), 0, .3 * signed(seed + i + 4)), 3 * fade * (.4 + .6 * bloom), .95 * fade, seed + i, time * 1.4, 1, fade); }
        ash.glow(ground.add(0, .7, 0), 1.2 + bloom, .95, fade * fade);
        for (int i = 0; i < 16; i++) {
            double lift = .2 + .16 * noise(seed + i), land = lift / .017, air = Math.min(since, land);
            Vec3 speed = ArcaneMesh.radial(new Vec3(0, lift, 0), EAST, SOUTH, .1 + .12 * noise(seed + i * 3), i * GOLDEN);
            ash.slag(fall(ground, speed, air, .017).add(0, .08, 0), (.16 + .2 * noise(i)) * smooth(rest * 2.2), seed + i, air * .4, .85 * rest);
        }
    }

    // ---------- Crimson Lightning ----------
    private static void charge(CrimsonBolt storm, ElementalMageEntity mage, Joints joints, float partial, double time) {
        Vec3 feet = mage.getPosition(partial);
        long seed = mage.getId() * 977L + storm.beat;
        if (CrimsonBolt.chance(seed) < .4) { storm.crackle(feet.add(0, .2, 0), .5, 2, seed, 1, .008, .7F); }
        if (mage.casting() < 0) { return; }
        boolean calling = mage.casting() == ThunderMageEntity.STORM;
        storm.flare(joints.palm, calling ? .75 : .6, CrimsonBolt.CRIMSON, .8F);
        storm.flare(joints.palm, .22, CrimsonBolt.HOT, .9F);
        for (int i = 0; i < 3; i++) {
            Vec3 out = new Vec3(CrimsonBolt.noise(seed + i * 5), CrimsonBolt.noise(seed + i * 5 + 1), CrimsonBolt.noise(seed + i * 5 + 2)).normalize();
            storm.bolt(joints.palm, joints.palm.add(out.scale(.45 + (calling ? .5 : .2) * CrimsonBolt.chance(seed + i))), seed + i, .013, .3, .9F, 0);
        }
        if (calling) { storm.bolt(joints.palm, joints.palm.add(.8 * CrimsonBolt.noise(seed + 40), 2.6, .8 * CrimsonBolt.noise(seed + 41)), seed + 50, .02, .22, .85F, 2); }
    }

    /** A thin thread shows where the discharge will go. When it stops following, it is time to step aside. */
    private static void aim(CrimsonBolt storm, AshFire mesh, MageCue cue, double age, float partial, double time) {
        Vec3 palm = palm(cue.mage(), partial);
        if (palm == null || !(world.getEntity(cue.mage()) instanceof ThunderMageEntity mage) || mage.casting() != ThunderMageEntity.BOLT) { return; }
        double left = cue.ticks() - age;
        boolean locked = left < 5;
        Vec3 way = cue.other().subtract(palm).normalize();
        double reach = Math.min(ThunderMageEntity.BOLT_RANGE, cue.other().distanceTo(palm) + (locked ? 6 : 0));
        Vec3 end = palm.add(way.scale(reach));
        Vec3 side = way.cross(mesh.eye.subtract(palm.lerp(end, .5))).normalize();
        double width = locked ? .05 + .02 * Math.sin(time * 4) : .022;
        CrimsonBolt.edge(mesh.pigment, palm, side, width * 2.2, end, side, width * 2.2, CrimsonBolt.DEEP, locked ? .8F : .5F);
        CrimsonBolt.edge(mesh.light, palm, side, width * 1.4, end, side, width * 1.4, locked ? CrimsonBolt.ROSE : CrimsonBolt.CRIMSON, .95F);
        if (locked) { storm.bolt(palm, end, cue.mage() * 31L + storm.beat, .01, .03, .6F, 0); }
    }

    private static void discharge(CrimsonBolt storm, MageCue cue, double age) {
        var joints = JOINTS.get(cue.mage());
        Vec3 from = joints != null && joints.palm.distanceToSqr(cue.point()) < 4 ? joints.palm : cue.point(), to = cue.other();
        float alpha = (float) (1 - smooth(age / DISCHARGE_LIFE));
        long seed = cue.mage() * 131L + storm.beat;
        Vec3 way = to.subtract(from).normalize();
        storm.ray(from, to, .34 * alpha, .34 * alpha, CrimsonBolt.CRIMSON, .7F * alpha, .5F * alpha);
        storm.bolt(from, to, seed, .075 * alpha, .05, alpha, 5);
        storm.bolt(from, to, seed + 77, .035 * alpha, .1, .8F * alpha, 3);
        storm.flare(from, 1.1 * alpha + .1, CrimsonBolt.CRIMSON, alpha);
        storm.flare(to, 1.7 * alpha + .1, CrimsonBolt.CRIMSON, alpha);
        storm.flare(to, .5 * alpha + .05, CrimsonBolt.HOT, alpha);
        storm.sparks(to, way.scale(-1), (float) age, DISCHARGE_LIFE, cue.mage() * 17L, 14, .22);
    }
}
