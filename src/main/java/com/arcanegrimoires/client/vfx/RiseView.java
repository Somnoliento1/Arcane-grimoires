package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.RaisedGround;
import com.arcanegrimoires.magic.RaisedGround.Rider;
import com.arcanegrimoires.magic.Weight;
import com.arcanegrimoires.net.RiseCue;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Inversión de Gravedad: a piece of ground that breaks loose with the enemies on top, shoots splinters at them from below and is
 * thrown back into its hole. It is put together with the blocks that are really there, so at both ends it looks like the ground
 * itself. How it shudders, curls up and settles, and what the caster does, was animated in Blender (assets/arcane_grimoires/inversion).
 */
public final class RiseView {
    private static final Map<Long, RiseView> GROUNDS = new LinkedHashMap<>();
    /** Who is on top of what. */
    private static final Map<Integer, RiseView> RIDERS = new HashMap<>();
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF, SHADE = 0x150A20;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1);
    static final String[] TRACKS = {"center", "edge_0", "edge_1", "edge_2", "edge_3", "edge_4", "edge_5", "edge_6", "edge_7",
            "under_0", "under_1", "under_2", "under_3", "under_4", "tip"};
    private static final int CENTER = 0, EDGE = 1, UNDER = 9, TIP = 14;
    /** How long each splinter is seen, how many kinds of flight there are, and how many hit at the same time. One leaves on every tick. */
    static final int SHOWN = 15, KINDS = 3, VOLLEY = 3;
    private static final float SPLINTER = .2F;
    /** Tick in which the blocks begin to come off. */
    private static final int TEAR = 3;
    private static ClientLevel world;

    /** @param at its middle, from the middle of the ground that comes up @param delay ticks that the blow takes to reach it */
    private record Piece(BlockState look, BlockPos source, Vec3 at, float size, int track, float delay) {}
    /** Where a block was torn out. @param top height of the ground there */
    private record Hole(BlockState under, BlockPos source, Vec3 at, boolean rim) {}

    private final RiseCue cue;
    private final int start;
    private final List<Rider> riders;
    private final List<Piece> pieces = new ArrayList<>(), wave = new ArrayList<>();
    private final List<Hole> holes = new ArrayList<>();
    /** The blocks that went up, which are missing from the ground in the meantime. */
    private final LongOpenHashSet torn = new LongOpenHashSet();
    private final Vec3 middle;
    private double radius;
    /** How high the splinters of each enemy can fly before there is a ceiling. */
    private final double[] roofs;
    private int fall;

    private RiseView(RiseCue cue, int start) {
        this.cue = cue;
        this.start = start;
        riders = cue.riders();
        fall = cue.fall();
        middle = riders.stream().map(Rider::spot).reduce(Vec3.ZERO, Vec3::add).scale(1. / riders.size());
        roofs = riders.stream().mapToDouble(rider -> {
            var from = rider.spot().add(0, .6, 0);
            var hit = world.clip(new ClipContext(from, from.add(0, cue.lift() + 12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            return hit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : hit.getLocation().y;
        }).toArray();
        dig();
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RiseCue.ID, (cue, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (world != context.client().level) {
                clear();
                world = context.client().level;
            }
            if (world != null && !cue.riders().isEmpty()) { accept(cue, ArcaneScene.now()); }
        });
    }

    private static void accept(RiseCue cue, int tick) {
        var known = GROUNDS.get(cue.id());
        if (known != null) {
            known.fall = tick - known.start;
            return;
        }
        var ground = new RiseView(cue, tick - cue.age());
        GROUNDS.put(cue.id(), ground);
        for (var rider : cue.riders()) { RIDERS.put(rider.entity(), ground); }
        if (cue.age() == 0 && world.getEntity(cue.caster()) instanceof AbstractClientPlayer player && clip() != null) { Hold.start(player, ground, tick); }
    }

    static boolean visible() { return !GROUNDS.isEmpty(); }

    static void clear() {
        GROUNDS.clear();
        RIDERS.clear();
        RaisedGround.dropHere();
        Hollow.tear(RiseView.class, null, LongSets.EMPTY_SET);
        world = null;
    }

    // --- What it is made of ---

    /** Finds the blocks that go up: whatever ground there is around the feet of each enemy, uneven as it may be. */
    private void dig() {
        var found = new LinkedHashMap<Long, BlockPos>();
        for (var rider : riders) {
            var spot = rider.spot();
            double reach = rider.reach();
            for (int x = Mth.floor(spot.x - reach); x <= Mth.floor(spot.x + reach); x++) {
                for (int z = Mth.floor(spot.z - reach); z <= Mth.floor(spot.z + reach); z++) {
                    if (Mth.lengthSquared(x + .5 - spot.x, z + .5 - spot.z) > reach * reach || found.containsKey(BlockPos.asLong(x, 0, z))) { continue; }
                    var top = surface(x, z, spot.y);
                    if (top != null) { found.put(BlockPos.asLong(x, 0, z), top); }
                }
            }
        }
        if (found.isEmpty()) {
            // Nothing that can be copied: a fence, a chest, a slab of glass over nothing.
            var pos = BlockPos.containing(middle.add(0, -.1, 0));
            pieces.add(new Piece(Blocks.STONE.defaultBlockState(), pos, new Vec3(0, -.5, 0), 1, CENTER, 0));
            holes.add(new Hole(Blocks.STONE.defaultBlockState(), pos, middle, false));
            radius = .9;
        }
        var tips = riders.stream().map(rider -> found.values().stream().min(java.util.Comparator.comparingDouble(pos -> away(pos, rider))).orElse(null)).toList();
        for (var pos : found.values()) {
            boolean rim = Direction.Plane.HORIZONTAL.stream().anyMatch(side -> !found.containsKey(BlockPos.asLong(pos.getX() + side.getStepX(), 0, pos.getZ() + side.getStepZ())));
            var top = world.getBlockState(pos);
            var at = Vec3.atCenterOf(pos).subtract(middle);
            double out = at.horizontalDistance(), inside = riders.stream().mapToDouble(rider -> rider.reach() - away(pos, rider)).max().orElse(0);
            radius = Math.max(radius, out + .5);
            int side = direction(at, 8);
            pieces.add(new Piece(top, pos, at, 1, rim && out > .3 ? EDGE + side : CENTER, 0));
            torn.add(pos.asLong());
            var cover = world.getBlockState(pos.above());
            if (cover.getRenderShape() == RenderShape.MODEL && !cover.blocksMotion() && cover.getFluidState().isEmpty() && !cover.isAir()) {
                pieces.add(new Piece(cover, pos.above(), at.add(0, 1, 0).add(cover.getOffset(world, pos.above())), 1, rim && out > .3 ? EDGE + side : CENTER, 0));
                torn.add(pos.above().asLong());
            }
            var under = below(pos, 1, top);
            boolean tip = tips.contains(pos) || inside > 1.7;
            if (inside > .5) { pieces.add(new Piece(under, pos.below(), at.add(0, -1, 0), .96F, out < .5 ? UNDER : UNDER + 1 + direction(at, 4), 0)); }
            if (tip) { pieces.add(new Piece(below(pos, 2, under), pos.below(2), at.add(0, -1.9, 0), .8F, TIP, 0)); }
            for (int depth = 1; depth <= (tip ? 2 : inside > .5 ? 1 : 0) && LiftView.solid(world.getBlockState(pos.below(depth))); depth++) { torn.add(pos.below(depth).asLong()); }
            double height = pos.getY() + top.getShape(world, pos).max(Direction.Axis.Y);
            holes.add(new Hole(under, pos, new Vec3(pos.getX() + .5, height, pos.getZ() + .5), rim));
        }
        // The ground around it jumps with the blow.
        double far = radius + 2.6;
        for (int x = Mth.floor(middle.x - far); x <= Mth.floor(middle.x + far); x++) {
            for (int z = Mth.floor(middle.z - far); z <= Mth.floor(middle.z + far); z++) {
                if (found.containsKey(BlockPos.asLong(x, 0, z))) { continue; }
                double column = x + .5, row = z + .5;
                double near = riders.stream().mapToDouble(rider -> Math.sqrt(Mth.lengthSquared(column - rider.spot().x, row - rider.spot().z)) - rider.reach()).min().orElse(9);
                var top = near > 2.5 ? null : surface(x, z, middle.y);
                if (top == null) { continue; }
                var at = Vec3.atCenterOf(top).subtract(middle);
                wave.add(new Piece(world.getBlockState(top), top, at, 1, EDGE + direction(at, 8), (float) Math.max(0, near)));
            }
        }
    }

    private static double away(BlockPos pos, Rider rider) { return Math.sqrt(Mth.lengthSquared(pos.getX() + .5 - rider.spot().x, pos.getZ() + .5 - rider.spot().z)); }

    /** Counted from the front, towards the right hand, as in the Blender file. */
    private static int direction(Vec3 at, int parts) { return Math.floorMod(Math.round((float) (Mth.atan2(at.x, -at.z) / Math.TAU * parts)), parts); }

    private static BlockPos surface(int x, int z, double feet) {
        var pos = new BlockPos.MutableBlockPos(x, Mth.floor(feet + 1.2), z);
        for (int i = 0; i < 4; i++, pos.move(0, -1, 0)) {
            var state = world.getBlockState(pos);
            if (state.getCollisionShape(world, pos).isEmpty()) { continue; }
            var above = pos.above();
            return i == 0 && !world.getBlockState(above).getCollisionShape(world, above).isEmpty() || !LiftView.solid(state) ? null : pos.immutable();
        }
        return null;
    }

    private static BlockState below(BlockPos pos, int depth, BlockState otherwise) {
        var state = world.getBlockState(pos.below(depth));
        return LiftView.solid(state) ? state : otherwise;
    }

    // --- Where everything is ---

    private static BlenderClip clip() { return BlenderClip.of("inversion", "inversion"); }

    static float frame(BlenderClip clip, float age, int fall) {
        if (age >= fall) { return clip.mark("tira") + Math.min(age - fall, RaisedGround.STILL); }
        return age < RaisedGround.RAISED ? clip.mark("levanta") + Math.max(0, age) : clip.mark("sostiene") + (age - RaisedGround.RAISED) % 20;
    }

    private float[] sample(BlenderClip clip, String part, float age) {
        var track = clip.part(part);
        var out = new float[BlenderClip.CHANNELS];
        track.sample(frame(clip, age, fall), out);
        if (age >= fall && age < fall + 3 && fall != RaisedGround.FALL) {
            // It was told to come down while it was doing something else.
            float mix = (age - fall) / 3, before = frame(clip, fall, fall + 1);
            for (int i = 0; i < out.length; i++) { out[i] = Mth.lerp(mix, track.at(i, before), out[i]); }
        }
        return out;
    }

    private static Quaternionf turn(float[] to, float amount) {
        return new Quaternionf().rotationZYX(to[BlenderClip.RZ] * amount, to[BlenderClip.RY] * amount, to[BlenderClip.RX] * amount);
    }

    /** With a ceiling right above there is no room to lean either. */
    private float room() { return Mth.clamp(cue.lift() / 2, 0, 1); }

    /** Where someone stands at some moment, on ground that leans a little. */
    private Vec3 place(Rider rider, float age) {
        var at = RaisedGround.place(rider, cue.lift(), age, fall);
        var clip = clip();
        if (clip == null || age <= RaisedGround.LOOSE || age >= fall + RaisedGround.IMPACT) { return at; }
        var from = rider.spot().subtract(middle);
        var leaned = turn(sample(clip, "island", age), room()).transform(new Vector3f((float) from.x, 0, (float) from.z));
        return at.add(0, leaned.y, 0);
    }

    /** What its body has to put up with because of the ground: it bends the knees when it goes up, and falls on them when it hits. */
    static Weight.Load strain(Entity entity) {
        var ground = RIDERS.get(entity.getId());
        if (ground == null) { return Weight.Load.NONE; }
        int age = ArcaneScene.now() - ground.start, since = age - ground.fall;
        if (since > RaisedGround.WINDUP && since < RaisedGround.IMPACT + 6) { return Weight.Load.CRUSHED; }
        return age > RaisedGround.LOOSE && age < RaisedGround.UP - 3 ? Weight.Load.HEAVY : Weight.Load.NONE;
    }

    /** The one who throws the ground around, for as long as any of it is in the air. */
    private record Hold(List<RiseView> grounds) implements CasterGesture.Motion {
        private static Hold latest;
        private static int cast;

        static void start(AbstractClientPlayer player, RiseView ground, int tick) {
            // One cast can lift several pieces, and all of them are held with the same hands.
            if (latest != null && cast == tick && latest.grounds.getFirst().cue.caster() == ground.cue.caster()) { latest.grounds.add(ground); return; }
            cast = tick;
            latest = new Hold(new ArrayList<>(List.of(ground)));
            CasterGesture.play(player, latest, tick);
        }

        private int fall() { return grounds.stream().mapToInt(ground -> ground.fall).max().orElse(0); }
        @Override public BlenderClip clip() { return RiseView.clip(); }
        @Override public float frame(float age) { return RiseView.frame(clip(), age, fall()); }
        @Override public float weight(float age) { return ProceduralPlayerPose.inOutSine(age / 2.5F) * (1 - ProceduralPlayerPose.inOutSine((age - fall() - 15) / 6)); }
        @Override public boolean done(float age) { return age > fall() + 21; }
        @Override public float patience(float age) { return Mth.clamp((age - RaisedGround.RAISED) / 4, 0, 1) * Mth.clamp((fall() - 1 - age) / 3, 0, 1); }
    }

    // --- Time ---

    static void tick(ClientLevel level, int tick) {
        if (level != world) { return; }
        var missing = new LongOpenHashSet();
        GROUNDS.values().removeIf(ground -> {
            int age = tick - ground.start;
            // From the first shake until it is back in its place.
            if (age >= TEAR && age < ground.fall + RaisedGround.IMPACT) { missing.addAll(ground.torn); }
            ground.carry(level, age);
            ground.noise(age);
            if (age <= ground.fall + RaisedGround.STILL) { return false; }
            RIDERS.values().removeIf(other -> other == ground);
            return true;
        });
        Hollow.tear(RiseView.class, level, missing);
    }

    /** The server says where they are too, but late and in steps, and they have to stay on the blocks. */
    private void carry(ClientLevel level, int age) {
        boolean held = age < fall + RaisedGround.FREE;
        for (var rider : riders) {
            var entity = level.getEntity(rider.entity());
            if (entity == null || RIDERS.get(rider.entity()) != this) { continue; }
            RaisedGround.carryHere(entity, held);
            if (!held) { continue; }
            // They are drawn on their way from one tick to the next.
            var from = place(rider, age);
            var to = place(rider, age + 1);
            entity.setPos(to);
            entity.xo = entity.xOld = from.x;
            entity.yo = entity.yOld = from.y;
            entity.zo = entity.zOld = from.z;
            entity.setDeltaMovement(Vec3.ZERO);
            entity.resetFallDistance();
            entity.setOnGround(true);
            // Between one volley and the next there is no time for the whole flash.
            if (entity instanceof LivingEntity living && age < fall) { living.hurtTime = Math.min(living.hurtTime, 5); }
        }
    }

    private void noise(int age) {
        var random = world.random;
        double height = cue.lift() * RaisedGround.height(age, fall);
        if (age == 1 || age == 3 || age == RaisedGround.LOOSE) {
            boolean torn = age == RaisedGround.LOOSE;
            for (var hole : holes) { if (torn || random.nextInt(3) == 0) { LiftView.dust(world, looks(hole), hole.under, hole.at.add(0, .06, 0), torn && hole.rim ? 5 : 2, .16); } }
            var sound = looks(holes.getFirst()).getSoundType();
            LiftView.sound(world, middle, torn ? sound.getBreakSound() : sound.getHitSound(), torn ? 1.2F : .8F, torn ? .55F : .6F);
        }
        if (age > RaisedGround.LOOSE && age < fall && (age < RaisedGround.RAISED || age % 4 == 0)) {
            // Bits of soil keep falling back into the hole.
            for (int i = 0; i < (age < RaisedGround.RAISED ? 3 : 1); i++) {
                var hole = holes.get(random.nextInt(holes.size()));
                LiftView.dust(world, hole.under, hole.under, hole.at.add(0, Math.max(.15, height - 1.6), 0), 2, .04);
            }
        }
        for (int i = 0; i < riders.size(); i++) {
            for (int born = age - RaisedGround.FLIGHT; born <= age; born += RaisedGround.FLIGHT) {
                if (!shoots(born)) { continue; }
                var shot = new Shot(this, i, born, 0);
                if (born == age) {
                    var from = shot.from(age);
                    if (born % 2 == 0) { LiftView.dust(world, shot.look, shot.look, from.add(0, .35, 0), 2, .05); }
                    if (shot.hits && i < 4) { LiftView.sound(world, from, SoundEvents.POINTED_DRIPSTONE_LAND, .45F, 1.3F + .3F * random.nextFloat()); }
                } else if (shot.hits) {
                    for (int k = 0; k < VOLLEY; k++) { LiftView.dust(world, shot.look, shot.look, new Shot(this, i, born, k).at(age), 5, .11); }
                    if (i < 4) { LiftView.sound(world, shot.at(age), shot.look.getSoundType().getBreakSound(), .5F, 1.35F); }
                }
            }
        }
        if (age == fall + RaisedGround.IMPACT) {
            for (var hole : holes) { LiftView.dust(world, looks(hole), hole.under, hole.at.add(0, .1, 0), hole.rim ? 14 : 5, .26); }
            LiftView.sound(world, middle, looks(holes.getFirst()).getSoundType().getBreakSound(), 1.6F, .5F);
        }
    }

    private static BlockState looks(Hole hole) {
        var state = world.getBlockState(hole.source);
        return LiftView.solid(state) ? state : hole.under;
    }

    // --- The splinters ---

    private boolean shoots(int age) { return age >= RaisedGround.RAISED && age < fall; }
    private static boolean hits(int born) { return (born - RaisedGround.RAISED) % RaisedGround.SHOT == 0; }
    private int volley(int born) { return !shoots(born) ? 0 : hits(born) ? VOLLEY : 1; }

    /** One splinter. Nothing about it is remembered: all of it comes from who it is for and the tick in which it leaves. */
    private static final class Shot {
        final RiseView ground;
        final Rider rider;
        final int born, kind, seed;
        /** The ones that hit stop inside the enemy, and the others fly past. */
        final boolean hits;
        final BlockState look;
        final double x, z, tall, roof;
        final float size;

        Shot(RiseView ground, int index, int born, int number) {
            this.ground = ground;
            this.born = born;
            rider = ground.riders.get(index);
            roof = ground.roofs[index];
            seed = rider.entity() * 31 + born * 7 + number * 13;
            hits = hits(born);
            kind = Math.floorMod(seed, KINDS);
            double angle = Math.TAU * random(seed, 1), body = rider.width() / 2, reach = Math.max(rider.reach() - .5, body + .3);
            double far = hits ? body * .7 * random(seed, 2) : Mth.lerp(random(seed, 2), body + .2, reach);
            x = Math.sin(angle) * far;
            z = Math.cos(angle) * far;
            var entity = world.getEntity(rider.entity());
            tall = entity == null ? 1.8 : entity.getBbHeight();
            size = (hits ? 1.25F : .8F + .5F * random(seed, 3)) * Math.min(2.2F, 1 + .3F * Math.max(0, rider.width() - .6F));
            var hole = ground.holes.get((int) (random(seed, 4) * ground.holes.size()));
            look = hole.under;
        }

        private static float random(int seed, int salt) {
            double wave = Math.sin(seed * 12.9898 + salt * 78.233) * 43758.5453;
            return (float) (wave - Math.floor(wave));
        }

        Vec3 from(float age) { return ground.place(rider, age).add(x, 0, z); }

        /** @param age of the ground, not of the splinter */
        Vec3 at(float age) {
            float mine = age - born;
            if (hits) { return from(age).add(0, Mth.lerp(Mth.clamp(mine / RaisedGround.FLIGHT, 0, 1), -.4, tall * .5), 0); }
            var clip = clip();
            var track = clip.part("shard_" + kind);
            float frame = clip.mark("esquirla") + 1 + mine;
            double scale = Math.max(.75, (tall + 1.3) / 3.1);
            return from(age).add(track.at(BlenderClip.X, frame) / 16, -.3 + track.at(BlenderClip.Y, frame) / 16 * scale, track.at(BlenderClip.Z, frame) / 16);
        }

        void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, float age, int light) {
            float mine = age - born, fade = 1 - ProceduralPlayerPose.inOutSine((mine - SHOWN + 6) / 6);
            if (mine < 0 || mine > (hits ? RaisedGround.FLIGHT : SHOWN) || fade <= .02F) { return; }
            var at = at(age);
            if (at.y > roof - .15) { return; }
            var clip = clip();
            var track = clip.part("shard_" + kind);
            float frame = clip.mark("esquirla") + 1 + mine, wide = SPLINTER * size * fade;
            var turn = new Quaternionf().rotationY(seed).mul(hits ? new Quaternionf() : new Quaternionf().rotationZYX(track.at(BlenderClip.RZ, frame), track.at(BlenderClip.RY, frame), track.at(BlenderClip.RX, frame)));
            LiftView.block(stack, buffers, world, look, BlockPos.containing(rider.spot()), at, turn, new Vector3f(wide, wide * 2.3F, wide), light);
            // The gravity that pushes it out.
            var before = at(Math.max(born, age - 2.4F));
            float glow = hits ? .85F : .7F * (1 - mine / SHOWN);
            if (at.distanceToSqr(before) > .01) {
                mesh.cross(before.lerp(at, .45), at, wide * .75, PALE, glow);
                mesh.cross(before, before.lerp(at, .45), wide * .45, VIOLET, glow * .7F);
            }
        }
    }

    // --- Drawing ---

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, ClientLevel level, Vec3 eye, int tick, float partial) {
        if (level != world || clip() == null) { return; }
        for (var ground : GROUNDS.values()) {
            if (ground.middle.distanceToSqr(eye) < 112 * 112) { ground.draw(stack, buffers, mesh, tick - ground.start + partial); }
        }
    }

    private void draw(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, float age) {
        var clip = clip();
        double height = cue.lift() * RaisedGround.height(age, fall);
        float room = room(), since = age - fall - RaisedGround.IMPACT;
        int below = light(middle.add(0, .5, 0)), light = brightest(below, light(middle.add(0, height + .5, 0)));

        if (since < 13) {
            var tracks = new float[TRACKS.length][];
            for (int i = 0; i < TRACKS.length; i++) { tracks[i] = sample(clip, TRACKS[i], age); }
            stack.pushPose();
            // A hair lower than the real ground, so that at rest only the real one is seen.
            stack.translate(middle.x, middle.y + height - .004, middle.z);
            stack.mulPose(turn(sample(clip, "island", age), room));
            for (var piece : pieces) { draw(stack, buffers, piece, tracks[piece.track], piece.track < UNDER ? Math.max(room, .35F) : room, light); }
            stack.popPose();
        }
        if (height > .02) { hole(stack, buffers, mesh, age, height, below); }
        if (since > 0 && since < 16) {
            stack.pushPose();
            stack.translate(middle.x, middle.y - .004, middle.z);
            for (var piece : wave) {
                float late = since - piece.delay * 1.5F;
                if (late <= 0 || late >= 12) { continue; }
                var to = new float[BlenderClip.CHANNELS];
                clip.part(TRACKS[piece.track]).sample(clip.mark("tira") + RaisedGround.IMPACT + late, to);
                draw(stack, buffers, piece, to, .95F - .25F * piece.delay, below);
            }
            stack.popPose();
            for (int i = 0; i < 2; i++) {
                float run = (since - i * 2) / 10;
                if (run <= 0 || run >= 1) { continue; }
                mesh.ring(middle.add(0, .12 + i * .05, 0), EAST, NORTH, radius + 4.2 * ProceduralPlayerPose.outCubic(run), i, 40, .34 * (1 - run) + .04, i == 0 ? PALE : VIOLET, .9F * (1 - run));
            }
        }
        for (int i = 0; i < riders.size(); i++) {
            for (int born = Mth.floor(age); born > age - SHOWN - 1; born--) {
                for (int k = 0; k < volley(born); k++) { new Shot(this, i, born, k).render(stack, buffers, mesh, age, light); }
            }
        }
    }

    private static void draw(PoseStack stack, MultiBufferSource buffers, Piece piece, float[] to, float amount, int light) {
        var at = piece.at.add(to[BlenderClip.X] / 16 * amount, to[BlenderClip.Y] / 16 * amount, to[BlenderClip.Z] / 16 * amount);
        LiftView.block(stack, buffers, world, piece.look, piece.source, at, turn(to, amount), new Vector3f(piece.size), light);
    }

    /** What is left below: bare soil in the shade, with crumbs around it, and the gravity that holds the rest up. */
    private void hole(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, float age, double height, int light) {
        int dim = dim(light, .55F);
        float open = (float) Mth.clamp(height / 1.2, 0, 1), crumbs = Mth.clamp((age - RaisedGround.LOOSE) / 4, 0, 1);
        for (int i = 0; i < holes.size(); i++) {
            var hole = holes.get(i);
            if (!LiftView.solid(world.getBlockState(hole.source))) { continue; }
            // Only where the terrain is drawn by something that does not know about the pits.
            if (!Hollow.seen()) { LiftView.block(stack, buffers, world, hole.under, hole.source, hole.at.add(0, -.002, 0), new Quaternionf(), new Vector3f(1.001F, .02F, 1.001F), dim); }
            if (!hole.rim) { continue; }
            var out = hole.at.subtract(middle).multiply(1, 0, 1).normalize();
            var side = new Vec3(-out.z, 0, out.x);
            for (int k = 0; k < 2; k++) {
                int seed = i * 5 + k;
                float size = (.16F + .16F * Shot.random(seed, 1)) * crumbs;
                var at = hole.at.add(out.scale(.4 + .25 * Shot.random(seed, 2))).add(side.scale(k - .5 + .3 * Shot.random(seed, 3))).add(0, size * .28, 0);
                LiftView.block(stack, buffers, world, k == 0 ? hole.under : looks(hole), hole.source, at, LiftView.tumble(seed * 2.1F, .5F + seed), size, light);
            }
        }
        // It pushes up while it holds them, and down when they are thrown.
        boolean down = age >= fall + RaisedGround.WINDUP;
        double top = Math.max(.1, height - 2.2), floor = Hollow.seen() ? -1.2 : .05, wide = radius * .55;
        for (int i = 0; i < 3; i++) {
            float run = Mth.frac(age / 22 + i / 3F);
            mesh.ring(middle.add(0, floor + (top - floor) * (down ? 1 - run : run), 0), EAST, NORTH, wide * (1 - .2 * run), age * .06 + i, 32, .06, i == 0 ? PALE : VIOLET, open * .7F * Mth.sin(Mth.PI * run));
        }
        var before = middle.add(wide, floor, 0);
        for (int i = 1; i <= 24; i++) {
            var after = ArcaneMesh.radial(middle.add(0, floor, 0), EAST, NORTH, wide, Math.TAU * i / 24);
            mesh.gradient(before, after, after.add(0, top - floor, 0), before.add(0, top - floor, 0), VIOLET, open * .1F * (float) Math.min(1, 2 / radius), VIOLET, 0);
            before = after;
        }
        if (down) {
            // Streaks above them, as fast as they fall.
            float rush = Mth.clamp((age - fall - RaisedGround.WINDUP) / 2, 0, 1);
            for (int i = 0; i < 14; i++) {
                var from = ArcaneMesh.radial(middle, EAST, NORTH, radius * (.35 + .75 * Shot.random(i, 5)), Math.TAU * i / 14).add(0, height + .6 + 1.4 * Shot.random(i, 6), 0);
                mesh.cross(from, from.add(0, 1.6 + Shot.random(i, 7), 0), .045, i % 3 == 0 ? PALE : VIOLET, rush * .7F);
            }
        }
    }

    private static int light(Vec3 at) { return LevelRenderer.getLightColor(world, BlockPos.containing(at)); }
    private static int brightest(int a, int b) { return Math.max(a & 0xFFFF, b & 0xFFFF) | Math.max(a >>> 16, b >>> 16) << 16; }
    private static int dim(int light, float by) { return (int) ((light & 0xFFFF) * by) | (int) ((light >>> 16) * by) << 16; }

    /** The blow is felt nearby. */
    static Vec3 shake(Vec3 viewer, float time) {
        var out = Vec3.ZERO;
        for (var ground : GROUNDS.values()) {
            float since = time - ground.start - ground.fall - RaisedGround.IMPACT;
            double near = 1 - viewer.distanceTo(ground.middle) / 26;
            if (since < 0 || since > 9 || near <= 0) { continue; }
            float left = 1 - since / 9;
            out = out.add(0, Mth.sin(since * 2.5F) * .1 * left * left * near, 0).add(Mth.sin(since * 3.1F) * .035 * left * near, 0, 0);
        }
        return out;
    }
}
