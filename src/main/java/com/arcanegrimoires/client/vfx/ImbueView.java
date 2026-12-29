package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Imbue;
import com.arcanegrimoires.net.ImbueCue;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lanzamiento Planetario: the caster pulls a fist covered in stone out of the ground, and the next blow is a scene in which the
 * enemy is driven into the ground. The caster, the stones, the camera and how the enemy goes in and out were animated in Blender
 * (assets/arcane_grimoires/planet). Imbue decides who is hit. The blocks of the world are never touched: every client leaves out of
 * its own terrain the ones that the enemy went through.
 */
public final class ImbueView {
    private static final Map<Integer, Charge> CHARGES = new HashMap<>();
    private static final Map<Integer, Blow> BLOWS = new HashMap<>();
    private static final Map<Integer, Nail> NAILS = new HashMap<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final List<Crack> CRACKS = new ArrayList<>();
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF, SHADE = 0x150A24;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1), UP = new Vec3(0, 1, 0);
    /** As in the Blender file: how many stones the fist takes, where it touches the ground, how far away the enemy is and how tall, and where the caster stops. */
    static final int STONES = 5;
    private static final double FIST_SIDE = -.28, FIST_AHEAD = .62, APART = 2.4, TALL = 1.95, STOP = 1.55;
    private static final float[] SIZES = {.34F, .28F, .4F, .3F, .36F};
    /** The ticks of the blow in which the camera jumps to another place. */
    private static final int[] CUTS = {0, 9, 21};
    /** What covers the fist: where each stone is, from its middle, and its size, in pixels. */
    private static final float[][] SHELL = {{0, 2.4F, 0, 4.3F}, {-2.3F, .5F, .6F, 3.2F}, {2.3F, .3F, -.5F, 3.3F}, {.4F, .1F, -2.4F, 3.2F}, {-.4F, .4F, 2.4F, 3.3F},
            {1.5F, -2.5F, 1.6F, 2.4F}, {-1.6F, -2.6F, -1.5F, 2.5F}};
    private static final int FIRST_CRACK = 0x5B000000;
    private static ClientLevel world;
    private static int nextCrack = FIRST_CRACK;

    private record Look(BlockState top, BlockState under, BlockPos source, double ground) {}
    private record Wave(Vec3 at, float radius, int start) {}
    private record Crack(int id, BlockPos pos, int until) {}

    private ImbueView() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(ImbueCue.ID, (cue, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (world != context.client().level) {
                clear();
                world = context.client().level;
            }
            if (world != null) { accept(cue, ArcaneScene.now()); }
        });
    }

    private static void accept(ImbueCue cue, int tick) {
        var player = world.getEntity(cue.player()) instanceof AbstractClientPlayer caster ? caster : null;
        var charge = CHARGES.get(cue.player());
        switch (cue.kind()) {
            case STATE -> {
                if (player == null) { return; }
                CHARGES.put(cue.player(), new Charge(player, tick - cue.age()));
                if (cue.age() == 0 && clip() != null) { CasterGesture.play(player, new CasterGesture.Strip(clip(), "imbuye", left(player)), tick); }
            }
            case END -> {
                if (charge != null && charge.end < 0) { charge.end = tick; charge.spent = cue.value() > 0; }
                var blow = BLOWS.get(cue.player());
                if (blow != null && tick - blow.start < Imbue.BLOW - 1) { blow.stop(); }
            }
            case BLOW -> {
                if (player == null || clip() == null || !(world.getEntity(cue.target()) instanceof LivingEntity target)) { return; }
                if (charge == null) { CHARGES.put(cue.player(), new Charge(player, tick - 100)); }
                var blow = new Blow(player, target, cue.point(), tick - cue.age());
                BLOWS.put(cue.player(), blow);
                CasterGesture.play(player, blow, blow.start);
            }
            case NAIL -> {
                var known = NAILS.get(cue.target());
                if (known != null && tick - known.start < 10 || !(world.getEntity(cue.target()) instanceof LivingEntity target)) { return; }
                nail(target, cue.point(), player == null ? 0 : player.getYRot(), tick - cue.age());
            }
            case WAVE -> WAVES.add(new Wave(cue.point(), cue.value(), tick));
        }
    }

    private static void nail(LivingEntity target, Vec3 at, float yaw, int start) { NAILS.put(target.getId(), new Nail(target, at, yaw, start)); }

    static boolean visible() { return !CHARGES.isEmpty() || !BLOWS.isEmpty() || !NAILS.isEmpty() || !WAVES.isEmpty(); }

    static void clear() {
        BLOWS.values().forEach(Blow::stop);
        BLOWS.clear();
        CHARGES.clear();
        NAILS.clear();
        WAVES.clear();
        CRACKS.forEach(crack -> Minecraft.getInstance().levelRenderer.destroyBlockProgress(crack.id, crack.pos, -1));
        CRACKS.clear();
        Hollow.tear(ImbueView.class, null, LongSets.EMPTY_SET);
        world = null;
    }

    private static BlenderClip clip() { return BlenderClip.of("planet", "planetario"); }
    private static boolean left(AbstractClientPlayer player) { return player.getMainArm() == HumanoidArm.LEFT; }

    static void tick(ClientLevel level, int tick) {
        if (level != world) { return; }
        CHARGES.entrySet().removeIf(entry -> !(level.getEntity(entry.getKey()) instanceof AbstractClientPlayer player) || !entry.getValue().update(player, tick));
        BLOWS.values().removeIf(blow -> !blow.update(tick));
        var missing = new LongOpenHashSet();
        NAILS.values().removeIf(nail -> {
            if (!nail.update(tick)) { return true; }
            if (nail.open(tick)) { missing.addAll(nail.torn); }
            return false;
        });
        Hollow.tear(ImbueView.class, level, missing);
        WAVES.removeIf(wave -> tick - wave.start > 16);
        CRACKS.removeIf(crack -> {
            if (tick < crack.until) { return false; }
            Minecraft.getInstance().levelRenderer.destroyBlockProgress(crack.id, crack.pos, -1);
            return true;
        });
    }

    /** The same cracks that the game draws. The blocks themselves are never touched. */
    private static void crack(BlockPos pos, int depth, int until) {
        if (depth < 0 || world.getBlockState(pos).isAir()) { return; }
        if (++nextCrack > FIRST_CRACK + 0xFFFFFF) { nextCrack = FIRST_CRACK; }
        Minecraft.getInstance().levelRenderer.destroyBlockProgress(nextCrack, pos, Math.min(depth, 9));
        CRACKS.add(new Crack(nextCrack, pos, until));
    }

    private static Look look(double x, double z, double feet) {
        var pos = LiftView.surface(world, Mth.floor(x), Mth.floor(z), feet);
        if (pos == null) { return new Look(Blocks.STONE.defaultBlockState(), Blocks.STONE.defaultBlockState(), BlockPos.containing(x, feet - .5, z), feet); }
        var state = world.getBlockState(pos);
        var under = world.getBlockState(pos.below());
        return new Look(state, LiftView.solid(under) ? under : state, pos, pos.getY() + state.getShape(world, pos).max(Direction.Axis.Y));
    }

    private static double noise(int n) {
        double wave = Math.sin(n * 12.9898) * 43758.5453;
        return wave - Math.floor(wave);
    }

    private static float ease(float t) { return ProceduralPlayerPose.inOutSine(Mth.clamp(t, 0, 1)); }

    /** From the axes of the clips, where forward is -z, to the world. */
    private static Quaternionf facing(float yaw) { return new Quaternionf().rotationY(-(yaw - 180) * Mth.DEG_TO_RAD); }
    private static Quaternionf turn(float[] to) { return new Quaternionf().rotationZYX(to[BlenderClip.RZ], to[BlenderClip.RY], to[BlenderClip.RX]); }

    // --- The fist ---

    private static final class Charge {
        final int start;
        final Vec3 origin;
        final float yaw;
        final boolean left;
        final Look[] looks = new Look[STONES];
        int end = -1;
        boolean spent;

        Charge(AbstractClientPlayer player, int start) {
            this.start = start;
            origin = player.position();
            yaw = player.yBodyRot;
            left = left(player);
            for (int i = 0; i < STONES; i++) {
                var at = world(place(i));
                looks[i] = look(at.x, at.z, origin.y);
            }
        }

        /** Where a stone comes from, around the fist. */
        private Vec3 place(int i) {
            double angle = Math.TAU * (i + .3) / STONES, out = .62 + .16 * (i % 2);
            return new Vec3(-FIST_SIDE + Math.sin(angle) * out, 0, -FIST_AHEAD - Math.cos(angle) * out);
        }

        private Vec3 world(Vec3 at) { return (left ? at.multiply(-1, 1, 1) : at).yRot(-(yaw - 180) * Mth.DEG_TO_RAD).add(origin); }

        /** From 0 to 1, how much of the shell there is. */
        float grown(float now) {
            float age = now - start, t = Mth.clamp((age - 10.5F) / 4, 0, 1);
            float in = t <= 0 ? 0 : 1 + 2.7F * (t - 1) * (t - 1) * (t - 1) + 1.7F * (t - 1) * (t - 1);
            return end < 0 ? in : in * (1 - ease((now - end) / 6));
        }

        boolean update(AbstractClientPlayer player, int tick) {
            int age = tick - start;
            // The server says when it ends. This is only for the ones that never heard.
            if (end < 0 && age > Imbue.TAKE + Imbue.DURATION + Imbue.SCENE + 20) { end = tick; }
            if (!player.isAlive() || player.isSpectator() || end >= 0 && tick - end > 8) { return false; }
            if (age == 6) {
                var fist = world(new Vec3(-FIST_SIDE, 0, -FIST_AHEAD));
                var look = look(fist.x, fist.z, origin.y);
                if (Math.abs(look.ground - origin.y) < 1.2 && player.onGround()) {
                    LiftView.dust(world, look.top, look.under, new Vec3(fist.x, look.ground + .1, fist.z), 26, .16);
                    LiftView.sound(world, fist, look.top.getSoundType().getBreakSound(), 1, .6F);
                    for (int x = -1; x <= 1; x++) {
                        for (int z = -1; z <= 1; z++) { crack(look.source.offset(x, 0, z), 7 - 3 * (Math.abs(x) + Math.abs(z)) + (int) (noise(x * 7 + z) * 2), tick + 40); }
                    }
                }
            }
            if (end == tick - 1 && age > Imbue.TAKE) {
                // What does not go into the blow falls off.
                var hand = player.position().add(0, player.getBbHeight() * .5, 0).add(Vec3.directionFromRotation(0, player.yBodyRot).yRot(left ? .9F : -.9F).scale(.45));
                for (int i = 0; i < (spent ? 3 : STONES); i++) { LiftView.dust(world, looks[i].top, looks[i].under, hand, 3, .06); }
            }
            return true;
        }

        void render(PoseStack stack, MultiBufferSource buffers, float age) {
            if (age > Imbue.TAKE || age < 5 || end >= 0) { return; }
            var clip = clip();
            var to = new float[BlenderClip.CHANNELS];
            int light = LevelRenderer.getLightColor(world, BlockPos.containing(origin.add(0, .5, 0)));
            for (int i = 0; i < STONES; i++) {
                clip.part("stone_" + i).sample(clip.mark("imbuye") + age, to);
                if (to[BlenderClip.SX] < .06F) { continue; }
                var at = world(place(i).add(to[BlenderClip.X] / 16, 0, to[BlenderClip.Z] / 16));
                LiftView.block(stack, buffers, world, looks[i].top, looks[i].source, new Vec3(at.x, looks[i].ground + to[BlenderClip.Y] / 16, at.z),
                        facing(yaw).mul(turn(to)), new Vector3f(SIZES[i] * to[BlenderClip.SX]), light);
            }
        }
    }

    /** What covers the hand, in the space of the arm. Also through the eyes of the player. */
    public static void fist(AbstractClientPlayer player, PoseStack stack, ModelPart arm, MultiBufferSource buffers, boolean right, int light) {
        var charge = CHARGES.get(player.getId());
        if (charge == null || player.level() != world || right == left(player) || player.isInvisible()) { return; }
        float now = ArcaneScene.now() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), grown = charge.grown(now);
        if (grown <= .02F) { return; }
        float middle = player.getSkin().model() == PlayerSkin.Model.SLIM ? .5F : 1;
        stack.pushPose();
        arm.translateAndRotate(stack);
        BentLimb.of(arm).arcane$fold(stack);
        stack.translate((right ? -middle : middle) / 16, 8.6F / 16, 0);
        shell(stack, buffers, charge, grown, now, light);
        stack.popPose();
    }

    private static void shell(PoseStack stack, MultiBufferSource buffers, Charge charge, float grown, float now, int light) {
        float burst = charge.end >= 0 && charge.spent ? 1 + .8F * Math.min(1, (now - charge.end) / 5) : 1, pulse = .35F + .35F * Mth.sin(now * .16F);
        for (int i = 0; i < SHELL.length; i++) {
            var look = charge.looks[i % STONES];
            var one = SHELL[i];
            // They do not hold still: the gravity between them pulls and lets go.
            float away = (1 + (.05F * pulse + .012F * Mth.sin(now * 1.9F + i * 2)) * 2) * burst;
            LiftView.block(stack, buffers, world, i % 2 == 0 ? look.under : look.top, look.source, new Vec3(one[0], one[1], one[2]).scale(away / 16),
                    LiftView.tumble(i * 1.9F + .05F * Mth.sin(now * .3F + i), i * .8F + .3F), one[3] / 16 * grown, light);
        }
        for (int i = 0; i < 4; i++) {
            double angle = now * .21 + i * Math.TAU / 4, out = (.34 + .04 * Math.sin(now * .13 + i * 2)) * burst;
            var look = charge.looks[i];
            LiftView.block(stack, buffers, world, look.under, look.source, new Vec3(Math.cos(angle) * out, .05 + Math.sin(angle + .7) * .12, Math.sin(angle) * out),
                    LiftView.tumble(now * .2F + i, now * .15F), (.05F + .02F * (i % 2)) * grown, light);
        }
        var mesh = new ArcaneMesh(stack, buffers.getBuffer(RenderType.debugQuads()));
        var tilt = new Vec3(0, .33, 1).normalize();
        mesh.ring(new Vec3(0, .05, 0), EAST, tilt, .3 * burst, now * .12, 20, .045, VIOLET, .85F * grown);
        mesh.ring(new Vec3(0, .05, 0), EAST, tilt, (.3 - .07 * pulse) * burst, -now * .1, 20, .018, PALE, .9F * grown);
        var other = new Vec3(1, -.42, 0).normalize();
        mesh.ring(new Vec3(0, -.04, 0), other, NORTH, .26 * burst, -now * .17, 18, .025, VIOLET, .6F * grown);
    }

    /** Lowers the hand to the ground and brings it back full. With something in the hand the arm is not drawn, so the stones go around that. */
    public static void firstPerson(AbstractClientPlayer player, PoseStack stack, MultiBufferSource buffers, int light, boolean item, boolean right, float swing, float equip, float partial) {
        var charge = CHARGES.get(player.getId());
        if (charge == null || player.level() != world) { return; }
        float now = ArcaneScene.now() + partial, age = now - charge.start;
        if (age < 22) {
            float wind = ease(age / 4) * (1 - ease((age - 4) / 2.5F)), down = ease((age - 4) / 2.5F) * (1 - ease((age - Imbue.TAKE) / 3.5F)), back = ease((age - Imbue.TAKE) / 3) * (1 - ease((age - 17) / 5));
            float shake = down * (age > 7 ? .014F * Mth.sin(age * 5) : 0);
            stack.translate(shake, .22F * wind - .62F * down + .1F * back, .12F * wind - .1F * back);
            stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(14 * wind - 34 * down + 7 * back));
        }
        float grown = item ? charge.grown(now) : 0;
        if (grown <= .02F) { return; }
        int side = right ? 1 : -1;
        stack.pushPose();
        stack.translate(side * (.56F - .4F * Mth.sin(Mth.sqrt(swing) * Mth.PI)), -.54F - .6F * equip + .2F * Mth.sin(Mth.sqrt(swing) * Mth.TWO_PI), -.72F - .2F * Mth.sin(swing * Mth.PI));
        stack.scale(.62F, .62F, .62F);
        shell(stack, buffers, charge, grown, now, light);
        stack.popPose();
    }

    // --- The blow ---

    static Collection<Blow> scenes() { return BLOWS.values(); }

    /** Whether this player can do nothing for now. */
    public static boolean locked(Entity player) {
        if (player == null || BLOWS.isEmpty() && NAILS.isEmpty()) { return false; }
        int now = ArcaneScene.now();
        var blow = BLOWS.get(player.getId());
        var nail = NAILS.get(player.getId());
        return blow != null && now - blow.start < Imbue.BUSY || nail != null && now - nail.start < Imbue.NAILED
                || BLOWS.values().stream().anyMatch(other -> other.target == player && now - other.start < Imbue.BLOW);
    }

    static final class Blow implements CinemaScript, CasterGesture.Motion {
        private final AbstractClientPlayer player;
        private final LivingEntity target;
        private final int start;
        private final Vec3 from, spot, way;
        private final float yaw;
        /** How far away the enemy is, how much taller than the one of the Blender file, how much of the way there is, and how high the caster can go. */
        private final double far, taller, ahead, room, big, bulk, floor;
        private final boolean low, left;
        private final int side;
        private boolean struck, stopped;

        Blow(AbstractClientPlayer player, LivingEntity target, Vec3 spot, int start) {
            this.player = player;
            this.target = target;
            this.spot = spot;
            this.start = start;
            from = player.position();
            var flat = spot.subtract(from).multiply(1, 0, 1);
            far = Math.max(.6, flat.length());
            way = flat.lengthSqr() < .01 ? Vec3.directionFromRotation(0, player.getYRot()) : flat.normalize();
            yaw = (float) (Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG);
            double tall = target.getBbHeight(), wide = target.getBbWidth();
            low = tall < 1.3;
            left = left(player);
            taller = low ? -.5 : tall - TALL;
            ahead = (far - (APART - STOP) - Math.max(0, wide / 2 - .3) * .85) / STOP;
            big = Math.max(1, Math.pow(Math.max(tall, wide * 1.3) / TALL, .8));
            // Next to a ledge the enemy can be lower than the place where the caster lands.
            var lands = spot.add(way.scale(STOP * ahead - far));
            var hit = world.clip(new ClipContext(lands.add(0, 2.4, 0), lands, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            floor = hit.getType() == HitResult.Type.MISS || hit.isInside() ? spot.y : hit.getLocation().y;
            bulk = Math.max(0, Math.min(target.getBoundingBoxForCulling().getXsize() / 2, wide * .75) - .3);
            room = Math.min(above(from), above(spot.lerp(from, .4)));
            side = clear(1) + .5 >= clear(-1) ? 1 : -1;
        }

        private double above(Vec3 at) {
            var up = at.add(0, 1.2, 0);
            var hit = world.clip(new ClipContext(up, up.add(0, 12, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
            return hit.getType() == HitResult.Type.MISS ? 99 : Math.max(0, hit.getLocation().y - at.y - 1.95);
        }

        /** How much the camera sees from that side. */
        private double clear(int side) {
            double free = 0;
            var middle = spot.add(0, 1, 0);
            for (int frame : new int[]{12, 24, 32}) {
                var hit = world.clip(new ClipContext(middle, view("camera", frame, side), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
                free += Math.min(3.5, hit.getLocation().distanceTo(middle));
            }
            return free;
        }

        void stop() {
            stopped = true;
            player.noCulling = false;
        }

        // The caster.
        @Override public BlenderClip clip() { return ImbueView.clip(); }
        @Override public float frame(float age) { return clip().mark(low ? "golpe bajo" : "golpe") + Mth.clamp(age, 0, Imbue.SCENE); }
        @Override public float weight(float age) { return ease(age / 2) * (1 - ease((age - Imbue.SCENE + 4) / 4)); }
        @Override public boolean done(float age) { return stopped || age > Imbue.SCENE; }
        @Override public boolean mirrored() { return left; }
        @Override public boolean whole() { return true; }

        /** How far the caster is from where it really is. */
        Vec3 leap(float age) {
            if (stopped || age <= 0 || age >= Imbue.SCENE) { return Vec3.ZERO; }
            var to = new float[BlenderClip.CHANNELS];
            clip().part("root").sample(frame(age), to);
            float there = ease((age - 8) / 9) * (1 - ease((age - Imbue.BACK) / 9));
            double up = Math.max(0, to[BlenderClip.Y] / 16 + taller * there);
            return way.scale(-to[BlenderClip.Z] / 16 * ahead).add(0, Math.min(up, Math.max(room, Math.min(up, taller + .4))) + (floor - player.getY()) * there, 0);
        }

        boolean update(int tick) {
            int age = tick - start;
            if (stopped || age > Imbue.SCENE || !player.isAlive() || player.isRemoved()) { stop(); return false; }
            // It is somewhere else than the game believes.
            player.noCulling = true;
            if (age < Imbue.BUSY) {
                player.yBodyRot = player.yBodyRotO = yaw;
                player.yHeadRot = player.yHeadRotO = yaw;
                if (player instanceof LocalPlayer own) {
                    var eyes = spot.add(0, Math.max(.2, target.getBbHeight() * .8 - 1), 0).subtract(own.getEyePosition());
                    float pitch = (float) (-Mth.atan2(eyes.y, eyes.horizontalDistance()) * Mth.RAD_TO_DEG);
                    own.setYRot(own.yRotO + Mth.wrapDegrees(yaw - own.yRotO));
                    own.setXRot(pitch);
                    own.yRotO = own.getYRot();
                    own.xRotO = pitch;
                    if (age > Imbue.BACK && age <= Imbue.BACK + 9) { retreat(own); }
                }
            }
            if (age == 8 && player.onGround()) {
                var look = look(from.x, from.z, from.y);
                LiftView.dust(world, look.top, look.under, from.add(0, .05, 0), 18, .2);
            }
            if (age >= Imbue.BLOW && !struck) {
                struck = true;
                var charge = CHARGES.get(player.getId());
                if (charge != null && charge.end < 0) { charge.end = tick; charge.spent = true; }
                nail(target, spot, yaw, start + Imbue.BLOW);
                if (charge != null) {
                    var hand = spot.add(way.scale(-.1)).add(0, Math.max(.4, target.getBbHeight() - .6), 0);
                    for (int i = 0; i < STONES; i++) {
                        double angle = Math.TAU * (i + noise(i + tick)) / STONES, speed = .1 + .08 * noise(i + 9);
                        OrbitView.spill(world, charge.looks[i].top, charge.looks[i].under, charge.looks[i].source, hand, LiftView.tumble(i * 1.7F, i * .9F),
                                new Vec3(Math.sin(angle) * speed, .16 + .1 * noise(i + 3), Math.cos(angle) * speed), .2F, tick);
                    }
                }
            }
            return true;
        }

        /** It jumps back as far as the enemy needs, so that nobody big ends up on top of the camera. */
        private void retreat(LocalPlayer own) {
            double wish = target.getBbWidth() * .5 + target.getBbHeight() * .9 + (bulk > .5 ? 1 : .2);
            double left = Math.min(3, wish - far) - own.position().subtract(from).dot(way.reverse());
            var step = way.scale(-Math.min(left, .4));
            var box = own.getBoundingBox().move(step);
            if (left > .02 && world.noCollision(own, box) && !world.noCollision(own, box.move(0, -1.1, 0))) { own.move(MoverType.SELF, step); }
        }

        // The camera.
        @Override public int caster() { return player.getId(); }
        @Override public float age(float now) { return now - start; }
        @Override public int cameraReturn() { return 38; }
        @Override public int cameraEnd() { return stopped ? 0 : Imbue.SCENE; }

        private Vec3 view(String part, float age, int side) {
            // Nothing is in between one shot and the next.
            int whole = Mth.floor(Mth.clamp(age, 0, Imbue.SCENE));
            float more = age - whole;
            for (int cut : CUTS) { if (whole == cut - 1) { whole--; more++; } }
            var track = clip().part(part);
            float first = clip().mark("golpe") + whole;
            double right = at(track, BlenderClip.X, first, more), up = at(track, BlenderClip.Y, first, more), front = -at(track, BlenderClip.Z, first, more);
            double along = front <= 0 ? front : front <= APART ? front * far / APART : far + (front - APART) * big;
            // Whoever is big would hide the caster, so the camera goes around it, and up to where the blow lands.
            boolean close = whole >= CUTS[1];
            double around = close ? bulk * 1.5 : 0;
            if (close && front > APART) { along += bulk; }
            // Down from a ledge, it stays clear of the wall.
            if (whole >= CUTS[2] && !part.equals("aim")) { along += .9 * Mth.clamp(from.y - spot.y - .4, 0, 2); }
            double high = Mth.clamp((up - .8) / 1.8, 0, 1);
            if (whole >= CUTS[2]) { high = Math.max(high, taller <= 0 ? 0 : part.equals("aim") ? .6 : .45); }
            double higher = Math.min(taller, room) * high;
            var across = new Vec3(-way.z, 0, way.x);
            return from.add(way.scale(along)).add(across.scale(side * (right * big + (part.equals("aim") ? 0 : around)))).add(0, up + higher + (spot.y - from.y) * Mth.clamp(front / APART, 0, 1), 0);
        }

        private static double at(BlenderClip.Track track, int channel, float frame, float more) {
            float a = track.at(channel, frame), b = track.at(channel, frame + 1);
            return (a + (b - a) * more) / 16;
        }

        @Override public ChronostasisCamera.Shot frame(LocalPlayer viewer, BlockGetter level, float partial, float age) {
            var at = view("camera", age, side);
            var to = view("aim", age, side);
            float since = age - Imbue.BLOW;
            double fov = age < CUTS[1] ? 62 : age < CUTS[2] ? 60 - 8 * ease((age - CUTS[1]) / 11) : 62;
            if (since >= 0) {
                double left = Math.exp(-since / 3.2) * Minecraft.getInstance().options.screenEffectScale().get();
                fov -= 9 * left;
                at = at.add(.05 * left * Mth.sin(since * 3.1F), .2 * left * Mth.sin(since * 2.6F), .05 * left * Mth.sin(since * 3.7F));
                to = to.add(0, .24 * left * Mth.sin(since * 2.6F + .6F), 0);
            }
            return SpellCinema.look(level, viewer, age < CUTS[1] ? from.add(0, 1.4, 0) : spot.add(0, 1, 0), at, to, fov, 1);
        }

        void render(ArcaneMesh mesh, float age) {
            // The gravity gathers in the fist while it is up there, and drags the air down with it.
            if (age > 9 && age < Imbue.BLOW) {
                float gather = ease((age - 9) / 6) * (1 - ease((age - 20) / 2));
                var over = from.add(leap(age)).add(way.scale(-.1)).add(0, 1.95, 0);
                for (int i = 0; i < 3; i++) {
                    float run = Mth.frac(age / 7 + i / 3F);
                    mesh.ring(over, EAST, NORTH, .25 + 1.2 * (1 - run), age * .2 + i, 26, .05 * run + .015, i == 0 ? PALE : VIOLET, gather * run * .8F);
                }
            }
            if (age > 19.5F && age < 27) {
                float fall = Mth.clamp((age - 19.5F) / 2.5F, 0, 1), left = 1 - ease((age - 22) / 5);
                for (int i = 0; i < 12; i++) {
                    double angle = Math.TAU * (i + noise(i)) / 12, out = .25 + .7 * noise(i + 5);
                    var low = ArcaneMesh.radial(spot, EAST, NORTH, out, angle).add(0, (TALL + taller) * (1 - fall) + .3 + noise(i + 9), 0);
                    mesh.cross(low.add(0, 2.4 + 1.4 * noise(i + 14), 0), low, .04, i % 3 == 0 ? PALE : VIOLET, left * fall * .75F);
                }
            }
        }
    }

    // --- The enemy ---

    /** The body is dazed: it bends under the blow and does not manage to stand up straight. */
    private record Daze(float age) implements WeightPose.Moment {
        @Override public float frame(BlenderClip clip) { return age < 3 ? age * 1.6F : 7 + 2.2F * Mth.sin((age - 4) * .23F); }
        @Override public float press() { return 0; }
    }

    static WeightPose.Sag sag(LivingEntity entity, float partial) {
        if (NAILS.isEmpty() && BLOWS.isEmpty()) { return null; }
        float now = ArcaneScene.now() + partial;
        var nail = NAILS.get(entity.getId());
        if (nail != null) {
            float age = Math.max(0, now - nail.start);
            var daze = new Daze(age);
            return new WeightPose.Sag(daze, daze, 0, .62F * ease(age / 2) * (1 - ease((age - 37) / 9)), 1 - ease((age - 46) / 8), (entity.getId() & 1) == 0, WeightPose.FOLDER);
        }
        for (var blow : BLOWS.values()) {
            if (blow.target == entity) {
                var daze = new Daze(0);
                return new WeightPose.Sag(daze, daze, 0, 0, ease((now - blow.start) / 8), (entity.getId() & 1) == 0, WeightPose.FOLDER);
            }
        }
        return null;
    }

    /** How deep someone is in the ground, in blocks. */
    static float sunk(Entity entity, float partial) {
        var nail = entity == null ? null : NAILS.get(entity.getId());
        return nail == null ? 0 : (float) Math.max(0, -nail.pose(ArcaneScene.now() - nail.start + partial)[BlenderClip.Y] / 16 * nail.depth);
    }

    /** On its way back to the eyes of the player, the camera would go through the head. */
    public static boolean inside(Entity entity) {
        var blow = BLOWS.isEmpty() || entity != Minecraft.getInstance().player ? null : BLOWS.get(entity.getId());
        if (blow == null || ArcaneScene.now() - blow.start < blow.cameraReturn()) { return false; }
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(entity.getEyePosition()) < 1.7;
    }

    /** Puts whoever is somewhere else than the game believes where it belongs. @return whether it is in the ground */
    public static boolean move(Entity entity, PoseStack stack, float partial) {
        if (BLOWS.isEmpty() && NAILS.isEmpty() || entity.level() != world) { return false; }
        float now = ArcaneScene.now() + partial;
        var blow = BLOWS.get(entity.getId());
        if (blow != null) {
            var leap = blow.leap(now - blow.start);
            stack.translate(leap.x, leap.y, leap.z);
        }
        var nail = NAILS.get(entity.getId());
        if (nail == null || clip() == null) { return false; }
        var to = nail.pose(now - nail.start);
        stack.translate(0, to[BlenderClip.Y] / 16 * nail.depth, 0);
        var around = facing(nail.yaw);
        stack.mulPose(new Quaternionf(around).mul(turn(to)).mul(around.conjugate(new Quaternionf())));
        stack.scale(to[BlenderClip.SX], to[BlenderClip.SY], to[BlenderClip.SZ]);
        return true;
    }

    /** Whether the shadow of this entity would be where it is not. */
    public static boolean away(Entity entity) { return BLOWS.containsKey(entity.getId()); }

    /** Whether someone went through this block. */
    static boolean open(BlockPos pos) {
        if (NAILS.isEmpty()) { return false; }
        for (var nail : NAILS.values()) { if (nail.torn.contains(pos.asLong()) && nail.open(ArcaneScene.now())) { return true; } }
        return false;
    }

    private static final class Nail {
        /** Tick in which the last of it goes back to its place. */
        private static final int SHUT = 48, GONE = 58;
        /** @param out away from the hole @param delay ticks that the blow takes to reach it */
        private record Piece(Look look, Vec3 at, Vec3 out, float size, float delay, int seed) {}

        final LivingEntity target;
        final Vec3 spot;
        final float yaw;
        final int start;
        final double depth;
        final LongOpenHashSet torn = new LongOpenHashSet();
        private final List<Look> holes = new ArrayList<>();
        private final List<Piece> rim = new ArrayList<>(), hop = new ArrayList<>();
        private boolean begun;

        Nail(LivingEntity target, Vec3 spot, float yaw, int start) {
            this.target = target;
            this.spot = spot;
            this.yaw = yaw;
            this.start = start;
            depth = Math.min(1, target.getBbHeight() * .72);
            dig(Math.min(target.getBbWidth(), 6) / 2 + .04);
        }

        private void dig(double half) {
            int west = Mth.floor(spot.x - half), east = Mth.floor(spot.x + half), north = Mth.floor(spot.z - half), south = Mth.floor(spot.z + half);
            for (int x = west; x <= east; x++) {
                for (int z = north; z <= south; z++) {
                    var pos = LiftView.surface(world, x, z, spot.y);
                    if (pos == null || Math.abs(pos.getY() + 1 - spot.y) > 1.01) { continue; }
                    var look = look(x + .5, z + .5, spot.y);
                    holes.add(look);
                    torn.add(pos.asLong());
                    var cover = world.getBlockState(pos.above());
                    if (cover.getRenderShape() == RenderShape.MODEL && !cover.blocksMotion() && cover.getFluidState().isEmpty() && !cover.isAir()) {
                        torn.add(pos.above().asLong());
                        if (world.getBlockState(pos.above(2)).is(cover.getBlock())) { torn.add(pos.above(2).asLong()); }
                    }
                    if (look.ground - depth < pos.getY() - .1 && LiftView.solid(world.getBlockState(pos.below()))) { torn.add(pos.below().asLong()); }
                }
            }
            for (int x = west - 3; x <= east + 3; x++) {
                for (int z = north - 3; z <= south + 3; z++) {
                    var out = new Vec3(x < west ? x - west : x > east ? x - east : 0, 0, z < north ? z - north : z > south ? z - south : 0);
                    double away = out.length();
                    var pos = away == 0 || away > 3.3 ? null : LiftView.surface(world, x, z, spot.y);
                    if (pos == null) { continue; }
                    var look = look(x + .5, z + .5, spot.y);
                    // Next to a step or a wall, the ground up there or down there does not notice.
                    double step = Math.abs(look.ground - spot.y);
                    if (step > 1.6) { continue; }
                    var way = out.normalize();
                    int seed = x * 31 + z * 17;
                    hop.add(new Piece(look, Vec3.atCenterOf(pos), way, 1, (float) (away - 1) * 1.3F, seed));
                    if (away >= 2 || step > .6 || holes.isEmpty()) { continue; }
                    // Pieces of the ground that it pushed aside.
                    var across = new Vec3(-way.z, 0, way.x);
                    var edge = new Vec3(x + .5, look.ground, z + .5).subtract(out.x * .42, 0, out.z * .42);
                    for (int k = 0; k < (away > 1.1 ? 1 : 2); k++) {
                        float size = .3F + .2F * (float) noise(seed + k);
                        rim.add(new Piece(k == 0 ? look : holes.get(Math.floorMod(seed, holes.size())), edge.add(across.scale(away > 1.1 ? 0 : (k - .5) * .55 + .16 * (noise(seed + k + 5) - .5))), way, size, 0, seed + k * 3));
                    }
                }
            }
        }

        boolean open(int tick) { return tick >= start && tick - start < SHUT; }

        float[] pose(float age) {
            var to = new float[BlenderClip.CHANNELS];
            var clip = clip();
            if (clip != null) { clip.part("victim").sample(clip.mark("clavado") + Mth.clamp(age, 0, 60), to); }
            return to;
        }

        boolean update(int tick) {
            int age = tick - start;
            if (age < 0) { return true; }
            if (!begun) {
                begun = true;
                for (var hole : holes) { LiftView.dust(world, hole.top, hole.under, new Vec3(hole.source.getX() + .5, hole.ground + .1, hole.source.getZ() + .5), 16, .22); }
                for (var piece : rim) { LiftView.dust(world, piece.look.top, piece.look.under, piece.at.add(0, .1, 0), 4, .16); }
                if (!holes.isEmpty()) { LiftView.sound(world, spot, holes.getFirst().top.getSoundType().getBreakSound(), 1.5F, .5F); }
                for (var piece : hop) { if (piece.delay < 2) { crack(piece.look.source, 6 - (int) (piece.delay * 2.4F) + (int) (2 * noise(piece.seed)), start + 56); } }
            }
            if (!holes.isEmpty()) {
                var hole = holes.get(world.random.nextInt(holes.size()));
                var at = new Vec3(hole.source.getX() + .5, hole.ground + .05, hole.source.getZ() + .5);
                if (age == 21 || age == 27) { LiftView.dust(world, hole.top, hole.under, at, 6, .1); LiftView.sound(world, spot, hole.under.getSoundType().getHitSound(), .7F, .6F); }
                if (age == 40 || age == 43 || age == SHUT) { LiftView.dust(world, hole.top, hole.under, at, 12, .16); LiftView.sound(world, spot, hole.top.getSoundType().getBreakSound(), .8F, .7F); }
            }
            return age <= GONE + 2;
        }

        void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, float age) {
            if (age < 0) { return; }
            int light = LevelRenderer.getLightColor(world, BlockPos.containing(spot.add(0, .5, 0)));
            for (var piece : hop) {
                float t = (age - .5F - piece.delay) / 7;
                if (t <= 0 || t >= 1) { continue; }
                double up = Mth.sin(t * Mth.PI) * .3 / (1 + piece.delay * .55);
                LiftView.block(stack, buffers, world, piece.look.top, piece.look.source, piece.at.add(0, up - .004, 0), lean(piece.out, (float) up * .55F), 1, light);
            }
            float shown = ease(age / 2.5F) * (1 - ease((age - SHUT + 3) / 8));
            for (var piece : rim) {
                if (shown <= .02F) { break; }
                float push = shown + .22F * Mth.sin(Mth.clamp(age / 6, 0, 1) * Mth.PI) * (age < 6 ? 1 : 0);
                var at = piece.at.add(piece.out.scale(.18 * push)).add(0, piece.size * (.42 * push - .5), 0);
                LiftView.block(stack, buffers, world, piece.look.top, piece.look.source, at, lean(piece.out, (.45F + .4F * (float) noise(piece.seed + 8)) * push).mul(new Quaternionf().rotationY(piece.seed * 1.3F)), piece.size, light);
            }
            // The blow runs over the ground.
            for (int i = 0; i < 3; i++) {
                float run = (age - i * 1.8F) / 10;
                if (run <= 0 || run >= 1) { continue; }
                mesh.ring(spot.add(0, .1 + i * .06, 0), EAST, NORTH, .5 + 5.2 * ProceduralPlayerPose.outCubic(run), i, 44, .36 * (1 - run) + .03, i == 1 ? PALE : VIOLET, .9F * (1 - run));
            }
            // What keeps it there.
            float held = ease(age / 4) * (1 - ease((age - 36) / 6));
            if (held > .02F) {
                double reach = target.getBbWidth() * .5 + .45, top = target.getBbHeight() + .6;
                for (int i = 0; i < 12; i++) {
                    double lane = noise(i * 17 + 3), turns = age / (6 + 4 * lane) + noise(i * 5), run = turns % 1, angle = Math.TAU * (i + noise(i * 31 + (int) turns)) / 12;
                    var foot = ArcaneMesh.radial(spot, EAST, NORTH, reach * (.75 + .5 * lane), angle);
                    double low = Math.max(.05, top * (1 - run * run));
                    mesh.cross(foot.add(0, Math.min(top + .3, low + .3 + .4 * run), 0), foot.add(0, low, 0), .022, i % 3 == 0 ? PALE : VIOLET, held * (float) Math.sin(Math.PI * run) * .6F);
                }
                for (int i = 0; i < 2; i++) {
                    double run = (age / 17 + i * .5) % 1;
                    mesh.ring(spot.add(0, top * (1 - run * run) + .05, 0), EAST, NORTH, reach * (1.2 - .2 * run), age * .05 + i * 2, 28, .035 + .03 * run, VIOLET, held * (float) Math.min(1, run * 5) * .5F);
                }
            }
        }

        private static Quaternionf lean(Vec3 out, float angle) { return new Quaternionf().rotationAxis(angle, (float) out.z, 0, (float) -out.x); }
    }

    // --- Drawing ---

    /** @param mesh draws both sides */
    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, ClientLevel level, Vec3 eye, int tick, float partial) {
        if (level != world || clip() == null) { return; }
        for (var charge : CHARGES.values()) { if (charge.origin.distanceToSqr(eye) < 64 * 64) { charge.render(stack, buffers, tick - charge.start + partial); } }
        for (var blow : BLOWS.values()) { if (blow.spot.distanceToSqr(eye) < 96 * 96) { blow.render(mesh, tick - blow.start + partial); } }
        for (var nail : NAILS.values()) { if (nail.spot.distanceToSqr(eye) < 96 * 96) { nail.render(stack, buffers, mesh, tick - nail.start + partial); } }
        for (var wave : WAVES) {
            for (int i = 0; i < 3; i++) {
                float run = (tick - wave.start + partial - i * 2) / 11;
                if (run <= 0 || run >= 1) { continue; }
                mesh.ring(wave.at.add(0, .12 + i * .07, 0), EAST, NORTH, .3 + wave.radius * ProceduralPlayerPose.outCubic(run), i, 56, .3 * (1 - run) + .04, i == 1 ? PALE : VIOLET, .85F * (1 - run));
            }
        }
    }

    /** The blow is felt nearby. */
    static Vec3 shake(Vec3 viewer, float time) {
        var out = Vec3.ZERO;
        for (var nail : NAILS.values()) {
            float since = time - nail.start;
            double near = 1 - viewer.distanceTo(nail.spot) / 24;
            if (since < 0 || since > 10 || near <= 0) { continue; }
            float left = 1 - since / 10;
            out = out.add(Mth.sin(since * 3.1F) * .7 * left * near, Mth.sin(since * 2.5F) * 1.6 * left * left * near, 0);
        }
        return out;
    }
}
