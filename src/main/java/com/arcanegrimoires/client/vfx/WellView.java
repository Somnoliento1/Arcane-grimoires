package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.GravityWell;
import com.arcanegrimoires.magic.Weight;
import com.arcanegrimoires.net.WellCue;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Singularidad Personal: six blocks are crushed between the caster's hands into a black point that stays overhead, and the ground
 * around gives way under the extra weight. The blocks, the point and the caster were animated in Blender
 * (assets/arcane_grimoires/singularity). GravityWell decides what is brought down.
 */
public final class WellView {
    private static final Map<Integer, WellView> WELLS = new HashMap<>();
    private static final List<Drop> DROPS = new ArrayList<>();
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF, SHADE = 0x150A24;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1), UP = new Vec3(0, 1, 0);
    /** As in the Blender file: the blocks, where they come from, how high the point stays and when they are gone. */
    static final int STONES = 6, RISE = 28, CRUSHED = 12;
    static final double HOVER = 2.7, ORIGIN = 2.3, HANDS = .92;
    private static final float[] SIZES = {.5F, .42F, .47F, .53F, .4F, .45F};
    /** Edge of the point, and of the pieces that go around it. */
    private static final float CORE = .3F, BIT = .075F;
    private static final int BITS = 14, WARNING = 44;
    private static final int FIRST_CRACK = 0x5A000000;
    private static ClientLevel world;
    private static int nextCrack = FIRST_CRACK;

    private record Look(BlockState top, BlockState under, BlockPos source, double ground) {}

    /** A projectile that is brought down. @param land ticks until it is on the ground */
    private record Drop(Vec3 from, Vec3 to, int start, float land, BlockPos ground) {}

    private final long sequence;
    private final int start;
    private final Vec3 origin;
    private final float yaw;
    private final Look[] looks = new Look[STONES];
    private final double radius;
    /** Columns of ground on each side of the caster that are looked at. */
    private final int side, row;
    /** Height of the ground of every column around, from its corner, or NaN. */
    private final double[] tops;
    private final Long2IntOpenHashMap cracks = new Long2IntOpenHashMap(), depths = new Long2IntOpenHashMap();
    private int cornerX, cornerZ;
    private int closing = -1, struck = -100;

    private WellView(WellCue cue, int tick, AbstractClientPlayer player) {
        sequence = cue.sequence();
        start = tick - cue.age();
        origin = player.position();
        radius = cue.radius();
        side = (int) radius + 2;
        row = side * 2 + 1;
        tops = new double[row * row];
        yaw = facing(player, 1);
        for (int i = 0; i < STONES; i++) { looks[i] = sample(i); }
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(WellCue.ID, (cue, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (world != context.client().level) {
                clear();
                world = context.client().level;
            }
            if (world != null && world.getEntity(cue.player()) instanceof AbstractClientPlayer player) { accept(cue, player, ArcaneScene.now()); }
        });
    }

    static boolean visible() { return !WELLS.isEmpty() || !DROPS.isEmpty(); }

    static void clear() {
        WELLS.values().forEach(WellView::heal);
        WELLS.clear();
        DROPS.clear();
        world = null;
    }

    private static void accept(WellCue cue, AbstractClientPlayer player, int tick) {
        var well = WELLS.get(cue.player());
        if (cue.kind() == WellCue.Kind.STATE) {
            if (well != null) { well.heal(); }
            WELLS.put(cue.player(), new WellView(cue, tick, player));
            if (cue.age() == 0) { gesture(player, "arranca", tick); }
            return;
        }
        if (well == null || well.sequence != cue.sequence()) { return; }
        if (cue.kind() == WellCue.Kind.CATCH) {
            well.struck = tick;
            DROPS.add(drop(cue.point(), cue.way(), tick));
        } else if (well.closing < 0) {
            well.closing = tick;
            if (tick - well.start > RISE) { gesture(player, "apaga", tick); }
        }
    }

    private static void gesture(AbstractClientPlayer player, String name, int tick) {
        if (clip() != null) { CasterGesture.play(player, new CasterGesture.Strip(clip(), name, false), tick); }
    }

    private static Drop drop(Vec3 from, Vec3 way, int tick) {
        var hit = world.clip(new ClipContext(from, from.add(way.scale(8)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return new Drop(from, hit.getLocation(), tick, (float) (hit.getLocation().distanceTo(from) / way.length()), hit.getType() == HitResult.Type.MISS ? null : hit.getBlockPos());
    }

    static void tick(ClientLevel level, int tick) {
        if (level != world) { return; }
        WELLS.entrySet().removeIf(entry -> {
            var well = entry.getValue();
            if (level.getEntity(entry.getKey()) instanceof AbstractClientPlayer player && well.update(player, tick)) { return false; }
            well.heal();
            return true;
        });
        DROPS.removeIf(drop -> {
            int landed = (int) Math.ceil(drop.land);
            if (tick - drop.start == landed && drop.ground != null) {
                var state = world.getBlockState(drop.ground);
                if (!state.isAir()) { LiftView.dust(world, state, state, drop.to, 14, .13); }
                LiftView.sound(world, drop.to, SoundEvents.MACE_SMASH_GROUND, .55F, 1.1F);
            }
            return tick - drop.start > landed + 10;
        });
    }

    private boolean update(AbstractClientPlayer player, int tick) {
        int age = tick - start;
        // The server says when it ends. This is only for the ones that never heard.
        if (closing < 0 && age > GravityWell.OPEN + GravityWell.DURATION + 40) { closing = tick; }
        if (!player.isAlive() || player.isSpectator() || closing >= 0 && tick - closing > 14) { return false; }
        survey(player);
        crack(player, tick);
        sounds(player, tick, age);
        if (closing >= 0 && tick - closing == 7 && age > RISE) {
            var at = place(player, tick, 0);
            for (int i = 0; i < STONES; i++) {
                double angle = Math.TAU * (i + noise(i)) / STONES, speed = .07 + .06 * noise(i + 9);
                OrbitView.spill(world, looks[i].top, looks[i].under, looks[i].source, at, LiftView.tumble(i * 1.7F, i * .9F), new Vec3(Math.sin(angle) * speed, .12 + .08 * noise(i + 3), Math.cos(angle) * speed), .24F, tick);
            }
            LiftView.sound(world, at, looks[0].top.getSoundType().getBreakSound(), .8F, .6F);
        }
        return true;
    }

    private void sounds(AbstractClientPlayer player, int tick, int age) {
        if (age <= CRUSHED) {
            var hands = place(player, tick, 0);
            for (int i = 0; i < STONES; i++) {
                var look = looks[i];
                var from = home(i).yRot(-(yaw - 180) * Mth.DEG_TO_RAD).add(origin.x, look.ground + .06, origin.z);
                if (age == 1 || age == 2) { LiftView.dust(world, look.top, look.under, from, 3, .1); }
                if (age == 3) {
                    LiftView.dust(world, look.top, look.under, from, 16, .17);
                    LiftView.sound(world, from, look.top.getSoundType().getBreakSound(), .7F, .55F + .04F * i);
                }
                if (age == 10) { LiftView.dust(world, look.top, look.under, hands, 6, .07); }
            }
            if (age == 9 || age == 11) { LiftView.sound(world, hands, looks[age % STONES].top.getSoundType().getBreakSound(), 1, .5F); }
            if (age == 10) { LiftView.sound(world, hands, SoundEvents.DEEPSLATE_BREAK, 1, .5F); }
            if (age == CRUSHED) { LiftView.sound(world, hands, SoundEvents.CONDUIT_ACTIVATE, .9F, .6F); }
        }
        if (age < GravityWell.OPEN || closing >= 0) { return; }
        if ((age - GravityWell.OPEN) % 70 == 12) { LiftView.sound(world, player.position(), SoundEvents.BEACON_AMBIENT, .5F, .5F); }
        if ((age - GravityWell.OPEN) % GravityWell.BEAT == GravityWell.BEAT / 2) {
            for (var victim : victims(player)) {
                var feet = victim.position();
                var below = BlockPos.containing(feet.x, feet.y - .2, feet.z);
                var state = world.getBlockState(below);
                if (!state.isAir()) { LiftView.dust(world, state, state, feet.add(0, .08, 0), 10, .08 + victim.getBbWidth() * .1); }
                LiftView.sound(world, feet, SoundEvents.MACE_SMASH_GROUND, .4F, .75F);
            }
        }
    }

    private List<LivingEntity> victims(AbstractClientPlayer player) {
        return world.getEntitiesOfClass(LivingEntity.class, new AABB(player.position(), player.position()).inflate(radius + 1),
                other -> other != player && other.isAlive() && Weight.load(other) == Weight.Load.HEAVY);
    }

    // --- The ground ---

    /** Each block looks like the ground that it comes from. Cast in mid-air, they come from whatever is further below. */
    private Look sample(int i) {
        var at = home(i).yRot(-(yaw - 180) * Mth.DEG_TO_RAD).add(origin);
        var pos = BlockPos.containing(at.x, origin.y + 1.2, at.z).mutable();
        for (int depth = 0; depth < 48 && pos.getY() >= world.getMinBuildHeight(); depth++, pos.move(0, -1, 0)) {
            var state = world.getBlockState(pos);
            if (!LiftView.solid(state)) { continue; }
            var next = world.getBlockState(pos.below());
            double top = pos.getY() + state.getShape(world, pos).max(Direction.Axis.Y);
            return new Look(state, LiftView.solid(next) ? next : state, pos.immutable(), Mth.clamp(top, origin.y - 3, origin.y + 1));
        }
        return new Look(Blocks.STONE.defaultBlockState(), Blocks.STONE.defaultBlockState(), pos.immutable(), origin.y);
    }

    private static boolean open(BlockPos pos) { return world.getBlockState(pos).getCollisionShape(world, pos).isEmpty(); }

    /** The surface goes up and down from the caster's feet, so that it stays in the same room. */
    private void survey(AbstractClientPlayer player) {
        cornerX = Mth.floor(player.getX()) - side;
        cornerZ = Mth.floor(player.getZ()) - side;
        int level = Mth.floor(player.getY() + .05);
        boolean grounded = false;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < row; x++) {
            for (int z = 0; z < row; z++) {
                pos.set(cornerX + x, level, cornerZ + z);
                double top = Double.NaN;
                if (open(pos)) {
                    for (int depth = 0; depth < 4; depth++) {
                        pos.move(0, -1, 0);
                        if (open(pos)) { continue; }
                        top = pos.getY() + world.getBlockState(pos).getCollisionShape(world, pos).max(Direction.Axis.Y);
                        break;
                    }
                } else {
                    for (int height = 0; height < 4; height++) {
                        double here = pos.getY() + world.getBlockState(pos).getCollisionShape(world, pos).max(Direction.Axis.Y);
                        pos.move(0, 1, 0);
                        if (!open(pos)) { continue; }
                        top = here;
                        break;
                    }
                }
                tops[x * row + z] = top;
                grounded |= x == side && z == side && !Double.isNaN(top);
            }
        }
        // In the air there is only the level of the feet.
        if (!grounded) { java.util.Arrays.fill(tops, player.getY() + .02); }
    }

    private double top(double x, double z) {
        int east = Mth.floor(x) - cornerX, south = Mth.floor(z) - cornerZ;
        return east < 0 || south < 0 || east >= row || south >= row ? Double.NaN : tops[east * row + south];
    }

    /** The same cracks that the game draws. The blocks themselves are never touched. */
    private void crack(AbstractClientPlayer player, int tick) {
        var renderer = Minecraft.getInstance().levelRenderer;
        double reach = reach(tick);
        var now = new Long2IntOpenHashMap();
        for (int x = 0; x < row; x++) {
            for (int z = 0; z < row; z++) {
                double top = tops[x * row + z], far = Math.hypot(cornerX + x + .5 - player.getX(), cornerZ + z + .5 - player.getZ());
                if (Double.isNaN(top) || far > reach - .2) { continue; }
                var pos = BlockPos.containing(cornerX + x, top - .01, cornerZ + z);
                int depth = (int) (Mth.frac(Mth.getSeed(pos) * 6.1E-5) * 9) - 3 + (far > radius - 1.6 ? 2 : 0);
                if (depth >= 0) { now.put(pos.asLong(), Math.min(depth, 6)); }
            }
        }
        depths.keySet().forEach((long block) -> {
            if (!now.containsKey(block)) { renderer.destroyBlockProgress(cracks.remove(block), BlockPos.of(block), -1); }
        });
        now.forEach((block, depth) -> {
            if (depths.containsKey((long) block) && depths.get((long) block) == depth) { return; }
            if (!cracks.containsKey((long) block)) { cracks.put((long) block, nextCrack++); }
            renderer.destroyBlockProgress(cracks.get((long) block), BlockPos.of(block), depth);
        });
        depths.clear();
        depths.putAll(now);
    }

    private void heal() {
        cracks.forEach((block, id) -> Minecraft.getInstance().levelRenderer.destroyBlockProgress(id, BlockPos.of(block), -1));
        cracks.clear();
        depths.clear();
    }

    private double reach(float time) {
        if (closing < 0) { return GravityWell.reach(time - start, radius); }
        double t = Mth.clamp((time - closing) / GravityWell.CLOSE, 0, 1);
        return GravityWell.reach(closing - start, radius) * (1 - t * t);
    }

    // --- Where everything is ---

    private static BlenderClip clip() { return BlenderClip.of("singularity", "singularidad"); }

    private static Vec3 home(int stone) {
        double angle = Math.TAU * (stone + .5) / STONES;
        return new Vec3(Math.sin(angle) * ORIGIN, 0, -Math.cos(angle) * ORIGIN);
    }

    private static boolean ownEyes(AbstractClientPlayer player) {
        var client = Minecraft.getInstance();
        return client.getCameraEntity() == player && client.options.getCameraType().isFirstPerson();
    }

    /** Whoever looks through its own eyes has the hands where it looks. */
    private static float facing(AbstractClientPlayer player, float partial) {
        return ownEyes(player) ? player.getViewYRot(partial) : Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
    }

    /** What the Blender file says about the point, or about what goes around it. */
    private float[] channels(BlenderClip clip, String part, int tick, float partial) {
        var track = clip.part(part);
        var out = new float[BlenderClip.CHANNELS];
        float age = tick - start + partial;
        if (closing >= 0) {
            track.sample(clip.mark("apaga") + Math.min(tick - closing + partial, clip.mark("apaga fin") - clip.mark("apaga")), out);
            return out;
        }
        if (age < RISE) {
            track.sample(clip.mark("arranca") + Math.max(0, age), out);
            return out;
        }
        int turn = clip.mark("flota fin") - clip.mark("flota"), shake = clip.mark("tiembla fin") - clip.mark("tiembla");
        track.sample(clip.mark("flota") + (age - RISE) % turn, out);
        for (int i = 0; i < 3; i++) { out[i] *= Math.min(1, (age - RISE) / 6); }
        add(track, clip.mark("tiembla") + age % shake, clip.mark("hunde"), Mth.clamp(1 - (GravityWell.OPEN + GravityWell.DURATION - age) / WARNING, 0, 1), out);
        float since = tick - struck + partial;
        if (since < clip.mark("hunde fin") - clip.mark("hunde")) { add(track, clip.mark("hunde") + since, clip.mark("hunde"), 1, out); }
        return out;
    }

    /** Puts how far a frame is from another one on top of what there is. */
    private static void add(BlenderClip.Track track, float frame, float still, float amount, float[] out) {
        if (amount <= 0) { return; }
        for (int i = 0; i < out.length; i++) { out[i] += (track.at(i, frame) - track.at(i, still)) * amount; }
    }

    /** Through its own eyes, what is between the hands would fill the view. */
    private static Vec3 clear(AbstractClientPlayer player) { return ownEyes(player) ? new Vec3(0, -.1, -1.1) : Vec3.ZERO; }

    private Vec3 place(AbstractClientPlayer player, float[] at, float partial) {
        var spot = new Vec3(at[BlenderClip.X] / 16, HOVER + at[BlenderClip.Y] / 16, at[BlenderClip.Z] / 16);
        return spot.add(clear(player).scale(Mth.clamp(-spot.z / HANDS, 0, 1))).yRot(-(facing(player, partial) - 180) * Mth.DEG_TO_RAD).add(player.getPosition(partial));
    }

    private Vec3 place(AbstractClientPlayer player, int tick, float partial) {
        return clip() == null ? player.getPosition(partial).add(0, HOVER, 0) : place(player, channels(clip(), "core", tick, partial), partial);
    }

    private static Quaternionf turn(float[] at, float yaw) {
        return new Quaternionf().rotationY(-(yaw - 180) * Mth.DEG_TO_RAD).mul(new Quaternionf().rotationZYX(at[BlenderClip.RZ], at[BlenderClip.RY], at[BlenderClip.RX]));
    }

    /** The blow when the zone opens. */
    static Vec3 shake(Vec3 viewer, float time) {
        var out = Vec3.ZERO;
        for (var well : WELLS.values()) {
            float since = time - well.start - GravityWell.OPEN;
            double near = 1 - viewer.distanceTo(well.origin) / 18;
            if (since < 0 || since > 8 || near <= 0) { continue; }
            float left = 1 - since / 8;
            out = out.add(0, -Mth.sin(since * 2.4F) * .07 * left * left * near, 0);
        }
        return out;
    }

    // --- Drawing ---

    /** @param glow draws both sides @param shade is seen from both without that, and twice in the same place it would flicker */
    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, ArcaneMesh shade, ClientLevel level, Vec3 eye, int tick, float partial) {
        if (level != world || clip() == null) { return; }
        WELLS.forEach((id, well) -> {
            if (!(level.getEntity(id) instanceof AbstractClientPlayer player) || player.distanceToSqr(eye) > 96 * 96) { return; }
            well.stones(stack, buffers, player, tick, partial);
            well.core(stack, buffers, glow, shade, player, eye, tick, partial);
            well.zone(glow, shade, player, eye, tick, partial);
        });
        for (var drop : DROPS) { if (drop.from.distanceToSqr(eye) < 96 * 96) { fall(glow, shade, drop, tick - drop.start + partial, eye); } }
    }

    private void stones(PoseStack stack, MultiBufferSource buffers, AbstractClientPlayer player, int tick, float partial) {
        float age = tick - start + partial;
        if (age > CRUSHED || closing >= 0) { return; }
        float loose = ProceduralPlayerPose.inOutSine((age - 3) / 5), facing = Mth.rotLerp(loose, yaw, facing(player, partial));
        var at = new float[BlenderClip.CHANNELS];
        for (int i = 0; i < STONES; i++) {
            clip().part("stone_" + i).sample(clip().mark("arranca") + age, at);
            if (at[BlenderClip.SX] < .05F) { continue; }
            var anchor = new Vec3(origin.x, looks[i].ground, origin.z).lerp(player.getPosition(partial), loose);
            var spot = home(i).add(at[BlenderClip.X] / 16, at[BlenderClip.Y] / 16, at[BlenderClip.Z] / 16).add(clear(player).scale(loose)).yRot(-(facing - 180) * Mth.DEG_TO_RAD).add(anchor);
            int light = LevelRenderer.getLightColor(world, BlockPos.containing(spot.x, Math.max(spot.y, looks[i].ground) + .2, spot.z));
            LiftView.block(stack, buffers, world, looks[i].top, looks[i].source, spot, turn(at, facing), SIZES[i] * at[BlenderClip.SX], light);
        }
    }

    private void core(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, ArcaneMesh shade, AbstractClientPlayer player, Vec3 eye, int tick, float partial) {
        var clip = clip();
        var at = channels(clip, "core", tick, partial);
        float size = at[BlenderClip.SX], age = tick - start + partial;
        if (size < .05F) { return; }
        var spot = place(player, at, partial);
        var turn = turn(at, facing(player, partial));
        // A ball made of blocks, blacker than any of them.
        for (int i = 0; i < 3; i++) {
            float x = i == 0 ? 1 : .68F, y = i == 1 ? 1 : .68F, z = i == 2 ? 1 : .68F;
            LiftView.block(stack, buffers, world, Blocks.BLACK_CONCRETE.defaultBlockState(), BlockPos.ZERO, spot, turn, new Vector3f(x * size, y * at[BlenderClip.SY], z * at[BlenderClip.SZ]).mul(CORE), 0);
        }
        var toward = eye.subtract(spot).normalize();
        var side = Math.abs(toward.y) > .97 ? EAST : toward.cross(UP).normalize();
        var up = side.cross(toward);
        var behind = spot.subtract(toward.scale(CORE * size * .7));
        shade.glowDisc(behind, side, up, CORE * size * 1.9, VIOLET, .7F);
        glow.glowDisc(behind, side, up, CORE * size * 1.7, VIOLET, .35F);
        glow.ring(behind, side, up, CORE * size * .74, age * .05, 20, .035 * size, PALE, .9F);

        var lean = turn(channels(clip, "disc", tick, partial), facing(player, partial));
        var east = lean.transform(new Vector3f(1, 0, 0));
        var south = lean.transform(new Vector3f(0, 0, 1));
        Vec3 u = new Vec3(east), v = new Vec3(south);
        glow.ring(spot, u, v, CORE * size * 1.35, age * .2, 28, .05 * size, PALE, .55F);
        shade.ring(spot, u, v, CORE * size * 1.75, -age * .12, 28, .13 * size, VIOLET, .4F);
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(spot));
        for (int i = 0; i < BITS; i++) {
            double far = 1.25 + 1.05 * noise(i * 7 + 1), angle = i * 2.39996 + age * .42 / Math.pow(far, 1.5);
            var bit = ArcaneMesh.radial(spot, u, v, CORE * size * far, angle).add(0, (noise(i + 40) - .5) * .06, 0);
            LiftView.block(stack, buffers, world, looks[i % STONES].under, looks[i % STONES].source, bit, LiftView.tumble(age * .2F + i, age * .13F), BIT * size * (.7F + .7F * (float) noise(i + 20)), light);
        }
    }

    private void zone(ArcaneMesh glow, ArcaneMesh shade, AbstractClientPlayer player, Vec3 eye, int tick, float partial) {
        float age = tick - start + partial;
        double reach = reach(tick + partial);
        if (age < GravityWell.OPEN || reach < .15) { return; }
        var feet = player.getPosition(partial);
        float open = age - GravityWell.OPEN, strength = closing < 0 ? 1 : 1 - Mth.clamp((tick - closing + partial) / GravityWell.CLOSE, 0, 1);
        float left = GravityWell.OPEN + GravityWell.DURATION - age;
        if (closing < 0 && left < WARNING) { strength *= .62F + .38F * Mth.cos(open * (.5F + .6F * (1 - left / WARNING))); }

        // The ground gets darker towards the edge.
        for (int x = 0; x < row; x++) {
            for (int z = 0; z < row; z++) {
                double top = tops[x * row + z] + .012, west = cornerX + x, north = cornerZ + z;
                if (Double.isNaN(top)) { continue; }
                float a = dark(feet, west, north, reach), b = dark(feet, west + 1, north, reach), c = dark(feet, west + 1, north + 1, reach), d = dark(feet, west, north + 1, reach);
                if (a + b + c + d <= 0) { continue; }
                shade.shaded(new Vec3(west, top, north), SHADE, a * strength, new Vec3(west + 1, top, north), SHADE, b * strength,
                        new Vec3(west + 1, top, north + 1), SHADE, c * strength, new Vec3(west, top, north + 1), SHADE, d * strength);
            }
        }
        // The edge: where things start to fall.
        drape(shade, feet, reach, .02, .2, VIOLET, .75F * strength);
        drape(glow, feet, reach, .03, .055, PALE, .9F * strength);
        // Everything on the ground is drawn in.
        for (int i = 0; i < 3; i++) {
            float run = Mth.frac(open / 34 + i / 3F);
            drape(shade, feet, reach * (1 - .86 * run * (.35 + .65 * run)), .022, .045 + .04 * run, VIOLET, .55F * strength * Mth.sin(Mth.PI * run));
        }
        // The first blow runs from the caster outwards.
        if (open < 9) { drape(glow, feet, Math.min(reach, radius) * .96, .04, .34 * (1 - open / 9), PALE, .8F * (1 - open / 9)); }
        curtain(glow, feet, eye, reach, age, strength);
        for (var victim : victims(player)) { press(glow, shade, victim, open, strength, partial); }
    }

    private static float dark(Vec3 feet, double x, double z, double reach) {
        double far = Math.hypot(x - feet.x, z - feet.z) / reach;
        return far >= 1.04 ? 0 : (float) (.2 + .42 * far * far);
    }

    /** A ring that goes up and down the steps of the ground. */
    private void drape(ArcaneMesh mesh, Vec3 center, double radius, double above, double width, int color, float alpha) {
        if (alpha <= .01F || radius < .1) { return; }
        int sides = Mth.clamp((int) (radius * 13), 16, 80);
        double x = center.x + radius, z = center.z, y = top(x, z);
        for (int i = 1; i <= sides; i++) {
            double angle = Math.TAU * i / sides, nextX = center.x + Math.cos(angle) * radius, nextZ = center.z + Math.sin(angle) * radius, nextY = top(nextX, nextZ);
            if (!Double.isNaN(y) && !Double.isNaN(nextY)) {
                Vec3 a = new Vec3(x, y + above, z), b = new Vec3(nextX, nextY + above, nextZ);
                if (Math.abs(y - nextY) < .05) { mesh.line(a, b, UP, width, color, alpha); }
                else {
                    var out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                    Vec3 low = new Vec3((x + nextX) / 2, a.y, (z + nextZ) / 2), high = new Vec3(low.x, b.y, low.z);
                    mesh.line(a, low, UP, width, color, alpha);
                    mesh.line(low, high, out, width, color, alpha);
                    mesh.line(high, b, UP, width, color, alpha);
                }
            }
            x = nextX;
            y = nextY;
            z = nextZ;
        }
    }

    /** Streaks that fall all around, so that the edge is also seen from the side. */
    private void curtain(ArcaneMesh glow, Vec3 center, Vec3 eye, double reach, float age, float strength) {
        int sides = 60;
        Vec3 before = null;
        for (int i = 0; i <= sides; i++) {
            double angle = Math.TAU * i / sides, x = center.x + Math.cos(angle) * reach, z = center.z + Math.sin(angle) * reach, y = top(x, z);
            var after = Double.isNaN(y) ? null : new Vec3(x, y + .02, z);
            if (before != null && after != null && Math.abs(before.y - after.y) < .05) {
                glow.gradient(before, after, after.add(0, .8, 0), before.add(0, .8, 0), VIOLET, .26F * strength, VIOLET, 0);
            }
            before = after;
        }
        int lanes = 54;
        for (int i = 0; i < lanes; i++) {
            double pace = noise(i * 17), turns = age / (7 + 5 * pace) + noise(i * 5), fall = turns % 1;
            double angle = (i + noise(i * 31 + (int) turns * 7)) * Math.TAU / lanes, x = center.x + Math.cos(angle) * reach, z = center.z + Math.sin(angle) * reach, ground = top(x, z);
            if (Double.isNaN(ground)) { continue; }
            double high = 2.1 + 1.5 * noise(i * 3 + (int) turns), low = ground + Math.max(.03, high * (1 - fall * fall));
            var head = new Vec3(x, Math.min(low + .25 + .8 * fall, ground + high), z);
            var tail = new Vec3(x, low, z);
            glow.cross(head, tail, .028, i % 3 == 0 ? PALE : VIOLET, strength * Mth.sin((float) (Math.PI * fall)) * .8F * clear(tail, head, eye));
        }
    }

    /** The weight that comes down on whoever walked in, with every blow. */
    private static void press(ArcaneMesh glow, ArcaneMesh shade, LivingEntity victim, float open, float strength, float partial) {
        var feet = victim.getPosition(partial).add(0, .03, 0);
        double wide = victim.getBbWidth() * .5 + .28, tall = victim.getBbHeight() + .5;
        float beat = (open + GravityWell.BEAT / 2F) % GravityWell.BEAT, fall = (beat - GravityWell.BEAT + 8) / 8;
        if (fall > 0) {
            double y = tall * (1 - fall * fall);
            shade.ring(feet.add(0, y, 0), EAST, NORTH, wide, open * .05, 24, .12, VIOLET, .75F * strength * Math.min(1, fall * 4));
            glow.ring(feet.add(0, y + .005, 0), EAST, NORTH, wide, open * .05, 24, .03, PALE, .8F * strength * Math.min(1, fall * 4));
        } else if (beat < 7) {
            float gone = beat / 7;
            shade.ring(feet, EAST, NORTH, wide + gone * .7, open * .05, 24, .13 * (1 - gone * .6), VIOLET, .85F * strength * (1 - gone));
        }
        for (int i = 0; i < 6; i++) {
            double turns = open / (6 + 3 * noise(i * 5)) + noise(victim.getId() + i * 3), run = turns % 1, angle = (i + noise(i * 11 + (int) turns)) * Math.TAU / 6;
            double low = Math.max(.02, tall * (1 - run * run));
            var foot = ArcaneMesh.radial(feet, EAST, NORTH, wide * 1.05, angle);
            glow.cross(foot.add(0, Math.min(tall + .2, low + .2 + .5 * run), 0), foot.add(0, low, 0), .022, i % 2 == 0 ? PALE : VIOLET, strength * Mth.sin((float) (Math.PI * run)) * .7F);
        }
    }

    /** The way down of a projectile, and the mark that it leaves. */
    private static void fall(ArcaneMesh glow, ArcaneMesh shade, Drop drop, float age, Vec3 eye) {
        float down = Mth.clamp(age / Math.max(drop.land, .5F), 0, 1), after = age - drop.land, fade = 1 - Mth.clamp(after / 7, 0, 1);
        var head = drop.from.lerp(drop.to, down);
        if (fade > 0) {
            float seen = clear(drop.from, drop.to, eye);
            glow.cross(drop.from, head, .16 * fade, VIOLET, .7F * fade * seen);
            glow.cross(drop.from, head, .05, PALE, fade * seen);
            float ring = Mth.clamp(age / 6, 0, 1);
            glow.ring(drop.from, EAST, NORTH, .55 - .4 * ring, age * .2, 18, .05, PALE, .9F * (1 - ring));
        }
        if (after >= 0 && after < 9 && drop.ground != null) {
            float gone = after / 9;
            shade.ring(drop.to.add(0, .035, 0), EAST, NORTH, .18 + .95 * ProceduralPlayerPose.outCubic(gone), age * .1, 24, .14 * (1 - gone * .6), VIOLET, .9F * (1 - gone));
            glow.ring(drop.to.add(0, .045, 0), EAST, NORTH, .12 + .8 * ProceduralPlayerPose.outCubic(gone), age * .1, 24, .04, PALE, .9F * (1 - gone));
        }
    }

    /** A streak right in front of the camera would cover everything else. */
    private static float clear(Vec3 from, Vec3 to, Vec3 eye) {
        double y = Mth.clamp(eye.y, Math.min(from.y, to.y), Math.max(from.y, to.y));
        return (float) Mth.clamp((eye.distanceTo(new Vec3(from.x, y, from.z)) - 1.5) / 2.5, 0, 1);
    }

    private static double noise(int n) {
        double wave = Math.sin(n * 12.9898) * 43758.5453;
        return wave - Math.floor(wave);
    }
}
