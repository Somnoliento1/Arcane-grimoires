package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Plunge;
import com.arcanegrimoires.magic.Plunge.Body;
import com.arcanegrimoires.magic.Plunge.Slab;
import com.arcanegrimoires.net.PlungeCue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Presión de 100G: the wall is the ground of whoever falls against it, so their whole body turns until their feet point there, and
 * the ground that stands up to stop them is made of the blocks that are really there. How each kind of body falls and is crushed, how
 * the slab opens and what the caster does was animated in Blender (assets/arcane_grimoires/plunge). Plunge decides where everyone goes.
 */
public final class PlungeView {
    static final String FOLDER = "plunge";
    /** The slab of the clip, in blocks: as many as in the Blender file. */
    static final int ROWS = 6;
    static final String[] SIDES = {"l", "m", "r"};
    /** Ticks of the clip in which a body stands up again, and the ones it takes to turn around in the air. */
    static final int STAND_UP = 16;
    private static final int TURN = 9, OPENS = 2, TEAR = 3;
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF;
    private static final Vector3f UP = new Vector3f(0, 1, 0);
    private static final Map<Long, PlungeView> GROUPS = new LinkedHashMap<>();
    /** How everyone is, by entity, until they are on their feet again. */
    private static final Map<Integer, Fallen> FALLEN = new HashMap<>();
    private static ClientLevel world;

    private final int caster;
    private final List<Fallen> fallen = new ArrayList<>();
    private final List<Stand> stands = new ArrayList<>();
    private int turn = -1, start, end;
    private Vec3 middle = Vec3.ZERO, way = Vec3.ZERO;
    private double radius;

    private PlungeView(int caster) { this.caster = caster; }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(PlungeCue.ID, (cue, context) -> {
            ArcaneScene.selectWorld(context.client().level);
            if (world != context.client().level) {
                clear();
                world = context.client().level;
            }
            if (world != null && !cue.bodies().isEmpty()) { GROUPS.computeIfAbsent(cue.id(), id -> new PlungeView(cue.caster())).accept(cue, ArcaneScene.now()); }
        });
    }

    private void accept(PlungeCue cue, int tick) {
        if (cue.turn() == turn) {
            end = Math.min(end, cue.end());
            return;
        }
        turn = cue.turn();
        start = tick - cue.age();
        end = cue.end();
        middle = cue.bodies().stream().map(Body::from).reduce(Vec3.ZERO, Vec3::add).scale(1. / cue.bodies().size()).add(0, .9, 0);
        way = cue.bodies().getFirst().way();
        radius = cue.bodies().stream().mapToDouble(body -> across(body.from().add(0, .9, 0).subtract(middle), way) + body.width() / 2).max().orElse(1);
        for (var stand : stands) { stand.lower(tick); }
        for (var slab : cue.slabs()) { stands.add(new Stand(this, slab, start + OPENS)); }
        fallen.clear();
        for (var body : cue.bodies()) {
            var one = FALLEN.computeIfAbsent(body.entity(), Fallen::new);
            one.order(this, body);
            fallen.add(one);
        }
        if (cue.age() < 3 && world.getEntity(caster) instanceof AbstractClientPlayer player && gesture() != null) {
            CasterGesture.play(player, new Hold(this, turn, start, way.y > .5 ? "alza" : way.y < -.5 ? "hunde" : "lanza"), start);
        }
    }

    static boolean visible() { return !GROUPS.isEmpty(); }

    static void clear() {
        GROUPS.clear();
        FALLEN.clear();
        Plunge.dropHere();
        Hollow.tear(PlungeView.class, null, LongSets.EMPTY_SET);
        world = null;
    }

    private static double across(Vec3 at, Vec3 way) { return at.subtract(way.scale(at.dot(way))).length(); }
    private static float ease(double t) { return ProceduralPlayerPose.inOutSine((float) t); }
    private static BlenderClip gesture() { return BlenderClip.of(FOLDER, "plunge"); }

    // --- The bodies ---

    /** Where in the clip of its body someone is. @param back whether it lies on its back */
    private record Step(int phase, float age, boolean back) implements WeightPose.Moment {
        static final int FLY = 0, CRUSH = 1, STAND = 2;

        @Override public float frame(BlenderClip clip) {
            int fly = clip.mark("vuela"), loop = clip.mark("vuela fin") - fly;
            if (phase == FLY) { return fly + Mth.positiveModulo(age, loop); }
            var side = back && clip.has("espalda choca") ? "espalda " : "frente ";
            int hit = clip.mark(side + "choca"), hold = clip.mark(side + "aguanta"), rise = clip.mark(side + "suelta");
            if (phase == STAND) { return Math.min(rise + age, rise + STAND_UP); }
            // The frame of `rise` is already of the landing.
            return age < hold - hit ? hit + age : hold + Math.min((age - hold + hit) % (rise - hold), rise - hold - 1);
        }
        @Override public float press() { return phase == CRUSH ? Mth.clamp(age / 3, 0, 1) : 0; }
    }

    private static final class Fallen {
        final int id;
        PlungeView group;
        Body body;
        /** From the pose of its model to how it is turned in the world: before the order, falling, and against the wall. */
        Quaternionf from = new Quaternionf(), aim, stick;
        private Step last;
        private float facing;
        private boolean back;
        private int landed = -1;

        Fallen(int id) { this.id = id; }

        void order(PlungeView group, Body body) {
            if (this.body != null && aim != null) {
                float age = ArcaneScene.now() - this.group.start;
                last = step(age);
                from = turn(age);
            }
            this.group = group;
            this.body = body;
            aim = null;
            landed = -1;
        }

        private int contact() { return Plunge.YANK + Mth.ceil(Math.sqrt(2 * Math.max(0, body.far() - Math.max(0, axis() - touch())) / Plunge.PULL)); }
        /** From the middle of its body to its feet, and to the wall. */
        private float axis() { return body.height() / 2; }
        private float touch() { return body.wall() == null || body.wall().getAxis() == Direction.Axis.Y ? body.height() / 2 : body.width() / 2; }
        private boolean crushed(float age) { return body.wall() != null && age >= contact() && age < group.end; }

        /** Decides how it is going to land. */
        private void aim(LivingEntity entity) {
            if (last == null) { facing = entity.yBodyRot; }
            var down = body.way().toVector3f();
            aim = swing(from, down.negate(new Vector3f()));
            var normal = body.wall() == null ? down.negate(new Vector3f()) : body.wall().getOpposite().step();
            stick = swing(aim, normal);
            var random = new java.util.Random(id * 31L + group.turn);
            float sway = (random.nextFloat() - .5F) * .75F;
            back = body.wall() == Direction.UP || body.wall() == Direction.DOWN && random.nextBoolean();
            if (Math.abs(normal.y) > .5) { return; }
            var face = stick.transform(new Vector3f(-Mth.sin(facing * Mth.DEG_TO_RAD), 0, Mth.cos(facing * Mth.DEG_TO_RAD)));
            Vector3f goal;
            if (stretches(entity)) {
                // It ends with its head up: on its back if it looked down while it was dragged away.
                back = face.y < .3;
                goal = new Vector3f(0, back ? -1 : 1, 0);
            } else {
                goal = normal.cross(UP, new Vector3f()).normalize();
                if (goal.dot(face) < 0) { goal.negate(); }
            }
            float angle = (float) Mth.atan2(face.cross(goal, new Vector3f()).dot(normal), face.dot(goal)) + sway;
            aim.rotateY(angle);
            stick.rotateY(angle);
        }

        /** Whether it ends stretched out along the wall, on its face or on its back, and not on all fours on it. */
        private boolean stretches(LivingEntity entity) {
            var path = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
            var name = BlenderClip.shared(FOLDER, path.equals("corrupted_mage") ? "mago_corrupto" : path);
            var clip = name == null ? null : BlenderClip.of(FOLDER, name);
            return clip == null ? body.height() > body.width() * 1.7 : clip.has("espalda choca");
        }

        /** The shortest way for its head to point there. From one wall to the one in front it goes over its feet. */
        private static Quaternionf swing(Quaternionf from, Vector3f to) {
            var up = from.transform(new Vector3f(UP));
            if (up.dot(to) > -.98) { return new Quaternionf().rotationTo(up, to).mul(from); }
            var axis = Math.abs(up.y) > .9 ? from.transform(new Vector3f(1, 0, 0)) : up.cross(UP, new Vector3f()).normalize();
            return new Quaternionf().rotationAxis(Mth.PI, axis).mul(from);
        }

        Quaternionf turn(float age) {
            if (aim == null) { return new Quaternionf(from); }
            int hit = contact();
            float over = body.wall() == null ? TURN : Mth.clamp(hit - 1, 3, TURN);
            var now = new Quaternionf(from).slerp(aim, ease((age - 1) / over));
            if (body.wall() != null) { now.slerp(stick, ease((age - hit + 4) / 4)); }
            return age <= group.end ? now : now.slerp(new Quaternionf(), ease((age - group.end) / 8));
        }

        Step step(float age) {
            if (age >= group.end) { return landed >= 0 && age >= landed ? new Step(Step.STAND, age - landed, back) : fly(age); }
            return crushed(age) ? new Step(Step.CRUSH, age - contact(), back) : fly(age);
        }
        private Step fly(float age) { return new Step(Step.FLY, age + id * 5, back); }

        WeightPose.Sag sag(float age) {
            if (aim == null) { return null; }
            var now = step(age);
            // What it was doing before, and since when it does something else.
            Step before = last;
            float since = age;
            if (now.phase == Step.CRUSH) { before = fly(contact()); since = now.age * 1.5F; }
            else if (now.phase == Step.STAND) { before = fly(landed); since = now.age; }
            else if (age >= group.end) { before = body.wall() == null ? null : new Step(Step.CRUSH, group.end - contact(), back); since = age - group.end; }
            float rest = before == null ? 0 : 1 - ease(since / 4);
            float grip = now.phase == Step.STAND ? ease((STAND_UP - now.age) / 6) : last == null ? ease(age / 5) : 1;
            return new WeightPose.Sag(now, before == null ? now : before, rest, grip, 0, (id & 1) == 0, FOLDER);
        }

        /** Turns everything that is drawn of it, from its feet. */
        void turn(PoseStack stack, float age) {
            var turned = turn(age);
            var up = turned.transform(new Vector3f(UP));
            float along = (float) body.along(age), left = body.wall() == null ? 99 : body.far() - along, free = ease((age - group.end) / 8), flat = 1 - Math.abs(up.y);
            float axis = axis(), feet = Mth.lerp(free, Math.min(axis, left + touch()), axis);
            // Lying down, it slides along the ground until it is pulled up against the wall.
            float low = Math.max(0, axis - Math.min(body.width() * .42F, axis)) * flat * (1 - free);
            if (body.wall() != null) { low *= 1 - ease((along / Math.max(.1, body.far()) - .45) / .55); }
            stack.translate(-up.x * feet, axis - low - up.y * feet, -up.z * feet);
            stack.mulPose(turned);
            float press = press(age);
            stack.scale(1 + press * .55F, 1 - press, 1 + press * .55F);
        }

        /** How much flatter it is: the blow, and then every beat of the weight. */
        private float press(float age) {
            if (!crushed(age)) { return -.1F * ease((age - Plunge.YANK) / 10) * (age < group.end ? 1 : 0); }
            float since = age - contact(), beat = (age - body.hit()) % Plunge.BEAT;
            float blow = .34F * (float) Math.exp(-since / 3.2F) * Mth.cos(since * .9F);
            return blow + .07F * Mth.clamp(since / 4, 0, 1) + (age > body.hit() + Plunge.BEAT ? .11F * (float) Math.exp(-beat / 2.4F) : 0);
        }
    }

    /** What the weight does to the pose of this body, or null if it is not one of them. */
    static WeightPose.Sag sag(LivingEntity entity, float partial) {
        var one = FALLEN.get(entity.getId());
        return one == null || entity.level() != world ? null : one.sag(ArcaneScene.now() + partial - one.group.start);
    }

    /** Before a body is drawn. @return whether it is turned */
    public static boolean turn(Entity entity, PoseStack stack, float partial) {
        var one = FALLEN.isEmpty() || entity.level() != world ? null : FALLEN.get(entity.getId());
        if (one == null || one.aim == null || entity.isPassenger()) { return false; }
        one.turn(stack, ArcaneScene.now() + partial - one.group.start);
        return true;
    }

    /** Whether what belongs to this entity is not where its model would have it. */
    public static boolean turned(Entity entity) { return entity.level() == world && FALLEN.containsKey(entity.getId()); }

    /** The camera of someone who is falling leans a little towards its new ground. @return roll and pitch, in degrees */
    public static float[] lean(Entity viewer, float yaw, float partial) {
        var one = FALLEN.isEmpty() || viewer.level() != world ? null : FALLEN.get(viewer.getId());
        if (one == null || one.aim == null) { return null; }
        var up = one.turn(ArcaneScene.now() + partial - one.group.start).transform(new Vector3f(UP));
        float x = Mth.cos(yaw * Mth.DEG_TO_RAD), z = Mth.sin(yaw * Mth.DEG_TO_RAD);
        return new float[]{(up.x * x + up.z * z) * 16, (up.x * z - up.z * x) * 8};
    }

    /** The one who decides where down is. */
    private record Hold(PlungeView group, int turn, int start, String name) implements CasterGesture.Motion {
        private int held() { return Math.max(length(name), group.turn == turn ? group.end : ArcaneScene.now() - start); }
        private int length(String stretch) { return clip().mark(stretch + " fin") - clip().mark(stretch); }
        @Override public BlenderClip clip() { return gesture(); }
        @Override public float frame(float age) {
            int first = length(name), held = held();
            if (age < first) { return clip().mark(name) + Math.max(0, age); }
            return age < held ? clip().mark("aprieta " + name) + (age - first) % 20 : clip().mark("suelta " + name) + Math.min(age - held, length("suelta " + name));
        }
        @Override public float weight(float age) { return ease(age / 2) * (1 - ease((age - held() - length("suelta " + name) + 4) / 4)); }
        @Override public boolean done(float age) { return age > held() + length("suelta " + name); }
        @Override public boolean mirrored() { return turn % 2 == 1; }
        @Override public float patience(float age) { return Mth.clamp((age - length(name)) / 4, 0, 1); }
    }

    // --- The slab ---

    /** @param at column, height and row from the middle of its hinge, the row counted away from the enemies as -z @param behind a lump that hangs from the back */
    private record Piece(BlockState look, BlockPos source, Vector3f at, float size, String track, Quaternionf turned, boolean cover) {}

    private static final class Stand {
        final PlungeView group;
        final Slab slab;
        final int start;
        final Vec3 hinge;
        final Quaternionf facing;
        final List<Piece> pieces = new ArrayList<>();
        final LongOpenHashSet torn = new LongOpenHashSet();
        final BlockState dirt;
        /** When it lies down again, in ticks since it began to stand up. */
        private int lowered = Integer.MAX_VALUE;
        private final List<Fallen> hits;

        Stand(PlungeView group, Slab slab, int start) {
            this.group = group;
            this.slab = slab;
            this.start = start;
            this.hits = group.fallen;
            float mid = (slab.left() + slab.right() + 1) / 2F;
            hinge = Slab.at(slab.toward(), slab.plane(), mid, slab.ground());
            facing = new Quaternionf().rotationY((180 - slab.toward().toYRot()) * Mth.DEG_TO_RAD);
            BlockState soil = null;
            for (int column = slab.left(); column <= slab.right(); column++) {
                var side = SIDES[column == slab.left() ? 0 : column == slab.right() ? 2 : 1];
                for (int row = 0; row < slab.tall(); row++) {
                    var top = surface(slab.cell(row, column, slab.ground()));
                    if (top == null) { continue; }
                    var look = world.getBlockState(top);
                    var under = world.getBlockState(top.below());
                    if (!LiftView.solid(under)) { under = look; }
                    if (soil == null) { soil = under; }
                    var track = "r" + Math.round(row * (ROWS - 1F) / (slab.tall() - 1)) + "_" + side;
                    float high = (float) (top.getY() + .5 - slab.ground());
                    // What sticks out would stab whoever falls against it.
                    var at = new Vector3f(column + .5F - mid, Mth.clamp(high, -1.4F, -.5F), -row - .5F);
                    pieces.add(new Piece(look, top, at, 1, track, null, false));
                    torn.add(top.asLong());
                    var cover = world.getBlockState(top.above());
                    if (cover.getRenderShape() == RenderShape.MODEL && !cover.blocksMotion() && cover.getFluidState().isEmpty() && !cover.isAir()) {
                        pieces.add(new Piece(cover, top.above(), new Vector3f(at).add(0, 1, 0), 1, track, null, true));
                        torn.add(top.above().asLong());
                    }
                    int seed = column * 7 + row * 13;
                    if (random(seed, 1) < .62) {
                        float size = .4F + .4F * random(seed, 2);
                        pieces.add(new Piece(under, top.below(), new Vector3f(at).add(.3F * (random(seed, 3) - .5F), -.42F - size * .4F, .3F * (random(seed, 4) - .5F)), size, track, LiftView.tumble(seed, .5F + seed * .7F), false));
                    }
                }
            }
            dirt = soil == null ? world.getBlockState(BlockPos.containing(hinge.add(0, -.5, 0))) : soil;
        }

        private static BlockPos surface(BlockPos near) {
            var pos = near.mutable().move(0, 1, 0);
            for (int i = 0; i < 5; i++, pos.move(0, -1, 0)) {
                var state = world.getBlockState(pos);
                if (state.getCollisionShape(world, pos).isEmpty()) { continue; }
                return LiftView.solid(state) ? pos.immutable() : null;
            }
            return null;
        }

        void lower(int tick) { lowered = Math.min(lowered, Math.max(1, tick - start)); }
        boolean lies(float age) { return age >= (long) lowered + Plunge.LIE; }

        private float frame(BlenderClip clip, float age) {
            if (age >= lowered) { return clip.mark("baja") + Math.min(age - lowered, Plunge.LIE + 6); }
            return age < Plunge.STAND ? clip.mark("levanta") + Math.max(0, age) : clip.mark("aguanta") + (age - Plunge.STAND) % 20;
        }

        float[] sample(BlenderClip clip, String part, float age) {
            var out = new float[BlenderClip.CHANNELS];
            var track = clip.part(part);
            track.sample(frame(clip, age), out);
            if (age >= lowered) {
                // It may have been told to lie down before it was up.
                float mix = Math.min(1, (age - lowered) / 4), before = frame(clip, lowered - .01F);
                for (int i = 0; i < out.length; i++) { out[i] = Mth.lerp(mix, track.at(i, before), out[i]); }
                if (lowered < Plunge.STAND) { for (int i = 0; i < BlenderClip.SX; i++) { out[i] *= Mth.lerp(mix, 1, (float) lowered / Plunge.STAND); } }
            }
            return out;
        }

        /** Every blow pushes it back a little. */
        private float jolt(float age) {
            float out = 0;
            for (var one : hits) {
                float since = age + start - group.start - one.body.hit();
                if (one.group == group && one.body.wall() == slab.toward() && since > 0 && since < 14) { out += .1F * Math.min(1.4F, one.body.width()) * (float) Math.exp(-since / 3.4) * Mth.cos(since * .8F); }
            }
            return Math.min(out, .22F);
        }

        /** How far a block sinks under the ones that are crushed against it. */
        private float dent(Piece piece, float age) {
            float deep = 0, now = age + start - group.start;
            for (var one : hits) {
                float since = now - one.body.hit();
                if (one.body.wall() != slab.toward() || since <= 0) { continue; }
                float near = Mth.clamp(1.15F - away(one, piece) * .75F, 0, 1);
                deep = Math.max(deep, near * (.12F + .02F * Math.min(4, since / Plunge.BEAT)) * Math.min(1.6F, .6F + one.body.width() * .5F) * ProceduralPlayerPose.outCubic(Math.min(1, since / 2)));
            }
            return deep;
        }

        /** From the middle of a block to the edge of a body, along the slab. */
        private float away(Fallen one, Piece piece) {
            var touched = local(one);
            return (float) Math.hypot(touched.x - piece.at.x, touched.z - piece.at.z) - one.body.width() / 2;
        }

        /** The first tick in which someone is already against it. */
        private boolean struck(float age) {
            return hits.stream().anyMatch(one -> one.body.wall() == slab.toward() && age + start - group.start >= one.body.hit());
        }

        void render(PoseStack stack, MultiBufferSource buffers, float age, int light) {
            var clip = gesture();
            if (clip == null || age <= 0 || lies(age)) { return; }
            var open = sample(clip, "slab", age);
            stack.pushPose();
            stack.translate(hinge.x, hinge.y - .004, hinge.z);
            stack.mulPose(facing);
            stack.translate(open[BlenderClip.X] / 16, open[BlenderClip.Y] / 16, open[BlenderClip.Z] / 16);
            stack.mulPose(new Quaternionf().rotationX(open[BlenderClip.RX] - jolt(age)));
            boolean struck = struck(age);
            var tracks = new HashMap<String, float[]>();
            for (var piece : pieces) {
                if (piece.cover && struck) { continue; }
                var to = tracks.computeIfAbsent(piece.track, name -> sample(clip, name, age));
                var turn = new Quaternionf().rotationZYX(to[BlenderClip.RZ], to[BlenderClip.RY], to[BlenderClip.RX]);
                if (piece.turned != null) { turn.mul(piece.turned); }
                var at = new Vec3(piece.at.x + to[BlenderClip.X] / 16, piece.at.y + to[BlenderClip.Y] / 16 - (struck ? dent(piece, age) : 0), piece.at.z + to[BlenderClip.Z] / 16);
                LiftView.block(stack, buffers, world, piece.look, piece.source, at, turn, piece.size, light);
            }
            if (struck) { cracks(stack, buffers, clip, age, tracks); }
            stack.popPose();
        }

        /** The same cracks that the game draws, on blocks that are not where the world has them. */
        private void cracks(PoseStack stack, MultiBufferSource buffers, BlenderClip clip, float age, Map<String, float[]> tracks) {
            var renderer = Minecraft.getInstance().getBlockRenderer();
            float now = age + start - group.start;
            for (var piece : pieces) {
                if (piece.cover || piece.turned != null) { continue; }
                int worst = -1;
                for (var one : hits) {
                    float since = now - one.body.hit();
                    if (one.body.wall() != slab.toward() || since < 0) { continue; }
                    int stage = (int) (6 + since / Plunge.BEAT - Math.max(0, away(one, piece) - .3) * 5.5);
                    worst = Math.max(worst, Math.min(9, stage));
                }
                if (worst < 0) { continue; }
                var to = tracks.get(piece.track);
                stack.pushPose();
                stack.translate(piece.at.x + to[BlenderClip.X] / 16, piece.at.y + to[BlenderClip.Y] / 16 - dent(piece, age), piece.at.z + to[BlenderClip.Z] / 16);
                stack.mulPose(new Quaternionf().rotationZYX(to[BlenderClip.RZ], to[BlenderClip.RY], to[BlenderClip.RX]));
                stack.scale(1.002F, 1.002F, 1.002F);
                stack.translate(-.5, -.5, -.5);
                var decal = new SheetedDecalTextureGenerator(buffers.getBuffer(ModelBakery.DESTROY_TYPES.get(worst)), stack.last(), 1);
                renderer.renderBreakingTexture(piece.look, piece.source, world, stack, decal);
                stack.popPose();
            }
        }

        /** Where a body hits it: column and row, with the slab lying on the ground. */
        private Vector3f local(Fallen one) {
            var at = one.body.place(9999).add(0, one.body.height() / 2, 0).subtract(hinge);
            var side = slab.toward().getClockWise();
            return new Vector3f((float) (at.x * side.getStepX() + at.z * side.getStepZ()), 0, (float) -at.y);
        }

        void tick(int age) {
            if (age == 1) { LiftView.sound(world, hinge, dirt.getSoundType().getBreakSound(), 1.3F, .55F); }
            if (age >= 1 && age <= Plunge.STAND && age < lowered) {
                double t = Math.min(1, age / 10.);
                for (var piece : pieces) {
                    if (piece.cover || piece.turned != null || world.random.nextInt(4) != 0) { continue; }
                    var at = Slab.at(slab.toward(), .4 - piece.at.z * (1 - t), piece.at.x, 0).add(hinge).add(0, .1 - piece.at.z * t * .8, 0);
                    LiftView.dust(world, piece.look, dirt, at, 2, .07);
                }
            }
            if (age == lowered + Plunge.LIE - 3) {
                for (var piece : pieces) { if (!piece.cover && piece.turned == null) { LiftView.dust(world, piece.look, dirt, Vec3.atCenterOf(piece.source).add(0, .6, 0), 3, .16); } }
                LiftView.sound(world, hinge, dirt.getSoundType().getBreakSound(), 1.2F, .6F);
                LiftView.sound(world, hinge, SoundEvents.MACE_SMASH_GROUND, .6F, .6F);
            }
        }
    }

    // --- Time ---

    static void tick(ClientLevel level, int tick) {
        if (level != world) { return; }
        var missing = new LongOpenHashSet();
        GROUPS.values().removeIf(group -> {
            int age = tick - group.start;
            if (age >= group.end) { for (var stand : group.stands) { stand.lower(tick); } }
            for (var stand : group.stands) {
                int own = tick - stand.start;
                stand.tick(own);
                if (own >= TEAR && !stand.lies(own + 1)) { missing.addAll(stand.torn); }
            }
            group.stands.removeIf(stand -> stand.lies(tick - stand.start));
            for (var one : group.fallen) { if (one.group == group) { group.carry(level, one, age); } }
            return age > group.end + 1 && group.stands.isEmpty();
        });
        FALLEN.values().removeIf(one -> {
            int since = tick - one.group.start - one.group.end;
            if (since < 0) { return false; }
            var entity = level.getEntity(one.id);
            if (entity != null) { Plunge.carryHere(entity, false); }
            boolean flies = since > 5 && entity != null && entity.getY() - entity.yo > -.12;
            if (one.landed < 0 && entity != null && (since > 0 && entity.onGround() || entity.isInWater() || flies)) { one.landed = tick - one.group.start; }
            return entity == null || since > 120 || one.landed >= 0 && tick - one.group.start - one.landed > STAND_UP;
        });
        Hollow.tear(PlungeView.class, level, missing);
    }

    /** The server says where they are too, but late and in steps. */
    private void carry(ClientLevel level, Fallen one, int age) {
        if (!(level.getEntity(one.id) instanceof LivingEntity entity) || age >= end) { return; }
        if (one.aim == null) { one.aim(entity); }
        Plunge.carryHere(entity, true);
        var from = one.body.place(age);
        var to = one.body.place(age + 1);
        entity.setPos(to);
        entity.xo = entity.xOld = from.x;
        entity.yo = entity.yOld = from.y;
        entity.zo = entity.zOld = from.z;
        entity.setDeltaMovement(Vec3.ZERO);
        entity.resetFallDistance();
        entity.yBodyRot = entity.yBodyRotO = one.facing;
        if (age > one.body.hit() + 2) { entity.hurtTime = Math.min(entity.hurtTime, 4); }
        effects(one, entity, age);
    }

    private void effects(Fallen one, LivingEntity entity, int age) {
        var body = one.body;
        int since = age - body.hit();
        if (since < 0 && age > Plunge.YANK && way.y == 0) {
            // Dragged along the ground, it leaves a trail of it behind.
            var feet = body.place(age);
            for (double deep = .2; deep < 1.4; deep += .6) {
                var pos = BlockPos.containing(feet.x, feet.y - deep, feet.z);
                var state = level(pos);
                if (state == null) { continue; }
                var at = new Vec3(feet.x, pos.getY() + 1.08, feet.z);
                for (int i = 0; i < 2 + body.width(); i++) { LiftView.dust(world, state, state, at.subtract(way.scale(i * .5)), 2, .06 + .05 * body.width()); }
                break;
            }
        }
        if (body.wall() == null || since < 0) { return; }
        boolean blow = since == 0;
        if (!blow && since % Plunge.BEAT != 0) { return; }
        var normal = Vec3.atLowerCornerOf(body.wall().getOpposite().getNormal());
        var at = contact(one);
        var state = wall(one);
        if (state == null) { return; }
        int count = blow ? (int) Math.min(26, 8 + body.far() * 1.5) : 5;
        for (int i = 0; i < count; i++) {
            double angle = world.random.nextDouble() * Math.TAU, out = body.width() * (.4 + .6 * world.random.nextDouble()) + .3;
            var side = side(normal).scale(Math.cos(angle)).add(side(normal).cross(normal).scale(Math.sin(angle)));
            var speed = side.scale(blow ? .22 : .08).add(normal.scale(blow ? .24 : .1));
            var from = at.add(side.scale(out)).add(normal.scale(.08));
            world.addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, state), from.x, from.y, from.z, speed.x, speed.y, speed.z);
        }
    }

    /** What it is crushed against. */
    private BlockState wall(Fallen one) {
        var solid = level(BlockPos.containing(contact(one).add(Vec3.atLowerCornerOf(one.body.wall().getNormal()).scale(.4 + one.body.pile() * .45))));
        if (solid != null) { return solid; }
        for (var stand : stands) { if (stand.slab.toward() == one.body.wall()) { return stand.dirt; } }
        return null;
    }

    private static BlockState level(BlockPos pos) {
        var state = world.getBlockState(pos);
        return LiftView.solid(state) ? state : null;
    }

    private static Vec3 side(Vec3 normal) { return Math.abs(normal.y) > .5 ? new Vec3(1, 0, 0) : new Vec3(-normal.z, 0, normal.x); }

    /** Where a body touches what stops it. */
    private static Vec3 contact(Fallen one) {
        return one.body.place(9999).add(0, one.axis(), 0).add(Vec3.atLowerCornerOf(one.body.wall().getNormal()).scale(one.touch()));
    }

    // --- Drawing ---

    static void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, ClientLevel level, Vec3 eye, int tick, float partial) {
        if (level != world) { return; }
        for (var group : GROUPS.values()) {
            if (group.middle.distanceToSqr(eye) > 128 * 128) { continue; }
            for (var stand : group.stands) { stand.render(stack, buffers, tick - stand.start + partial, light(stand.hinge.add(0, .5, 0))); }
            group.draw(stack, buffers, mesh, tick - group.start + partial);
        }
    }

    private void draw(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, float age) {
        var side = side(way);
        var other = side.cross(way);
        // The new gravity goes through them.
        for (int i = 0; i < 3; i++) {
            float run = (age - i * 2.5F) / 11;
            if (run <= 0 || run >= 1) { continue; }
            mesh.ring(middle.add(way.scale(Mth.lerp(ProceduralPlayerPose.outCubic(run), -radius - 1.5, radius + 6))), side, other, (radius + 1.3) * (1 - .25 * run), age * .05 + i, 44, .16 * (1 - run) + .03, i == 1 ? VIOLET : PALE, .8F * Mth.sin(Mth.PI * run));
        }
        if (age < 22) {
            int count = (int) Math.min(46, 16 + radius * 8);
            for (int i = 0; i < count; i++) {
                float run = (age - random(i, 1) * 9) / 10;
                if (run <= 0 || run >= 1) { continue; }
                double out = (radius + 1) * Math.sqrt(random(i, 2)), angle = Math.TAU * random(i, 3), tail = 1.2 + 2 * random(i, 4);
                var at = middle.add(side.scale(Math.cos(angle) * out)).add(other.scale(Math.sin(angle) * out)).add(way.scale(Mth.lerp(run * run, -3., 8)));
                mesh.cross(at.subtract(way.scale(tail)), at, .035, i % 3 == 0 ? VIOLET : PALE, .75F * Mth.sin(Mth.PI * run));
            }
        }
        for (var one : fallen) {
            if (one.group != this || one.aim == null) { continue; }
            if (one.body.pile() == 0) { rubble(stack, buffers, one, age); }
            draw(mesh, one, age);
        }
    }

    /** Chunks that jump out of the wall around the blow and stay stuck in it. */
    private void rubble(PoseStack stack, MultiBufferSource buffers, Fallen one, float age) {
        float since = age - one.body.hit(), left = 1 - ease((age - end) / 6);
        var state = one.body.wall() == null || since <= 0 || left <= .02 ? null : wall(one);
        if (state == null) { return; }
        var normal = Vec3.atLowerCornerOf(one.body.wall().getOpposite().getNormal());
        var u = side(normal);
        var v = u.cross(normal);
        var at = contact(one);
        var source = BlockPos.containing(at.subtract(normal.scale(.4)));
        int light = light(at.add(normal.scale(.3))), count = 9 + (int) (one.body.width() * 4);
        double wide = Math.max(one.body.width() * .8, one.body.height() * .42), hard = Mth.clamp(one.body.far() / 8, .45, 1);
        float jump = since < 4 ? ProceduralPlayerPose.outCubic(since / 4) * 1.25F : 1.25F - .25F * ease((since - 4) / 3);
        for (int i = 0; i < count; i++) {
            int seed = one.id * 7 + i;
            double angle = Math.TAU * (i + .8 * random(seed, 1)) / count, out = wide * (.85 + .5 * random(seed, 2)) * (.6 + .4 * Math.min(1, jump));
            float size = (float) ((.16 + .2 * random(seed, 3)) * hard) * left * Math.min(1, since);
            var around = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            var spot = at.add(around.scale(out)).add(normal.scale(size * (.9 * jump - .85) + .02));
            // Each one leans away from the middle.
            var lean = new Quaternionf().rotationTo(new Vector3f(0, 1, 0), normal.scale(1.1).add(around).toVector3f().normalize()).rotateY(random(seed, 4) * 6);
            LiftView.block(stack, buffers, world, state, source, spot, lean, new Vector3f(size, size * 1.5F, size * .8F), light);
        }
    }

    private void draw(ArcaneMesh mesh, Fallen one, float age) {
        var body = one.body;
        float since = age - body.hit();
        var side = side(way);
        var other = side.cross(way);
        if (since < 0 && age > Plunge.YANK || since < 4 && since >= 0) {
            double speed = Plunge.PULL * Math.max(0, Math.min(age, body.hit()) - Plunge.YANK);
            var center = body.place(age).add(0, one.axis() * .8, 0);
            float fade = Mth.clamp((age - Plunge.YANK) / 5, 0, 1) * (1 - Mth.clamp(since / 4, 0, 1));
            for (int i = 0; i < 9; i++) {
                double angle = Math.TAU * (i + random(i, one.id)) / 9, out = body.width() * (.35 + .5 * random(i, one.id + 1));
                var from = center.add(side.scale(Math.cos(angle) * out)).add(other.scale(Math.sin(angle) * out)).subtract(way.scale(.3 + random(i, one.id + 2) * .8));
                mesh.cross(from.subtract(way.scale(speed * (2 + 2.4 * random(i, one.id + 3)))), from, .03 + .012 * body.width(), i % 3 == 0 ? VIOLET : PALE, .6F * fade);
            }
        }
        if (body.wall() == null || since < 0 || age >= end + 3) { return; }
        var normal = Vec3.atLowerCornerOf(body.wall().getOpposite().getNormal());
        var u = side(normal);
        var v = u.cross(normal);
        var at = contact(one).add(normal.scale(.06));
        double wide = Math.max(body.width(), body.height() * .5);
        if (since < 8) {
            float run = since / 8;
            mesh.ring(at, u, v, wide * .5 + 2.1 * ProceduralPlayerPose.outCubic(run), one.id, 40, .13 * (1 - run) + .02, PALE, .9F * (1 - run));
            for (int i = 0; i < 14; i++) {
                var out = ArcaneMesh.radial(Vec3.ZERO, u, v, 1, Math.TAU * (i + .6 * random(i, one.id)) / 14);
                double reach = wide * .6 + (1 + 1.5 * random(i, 9)) * ProceduralPlayerPose.outCubic(run);
                mesh.line(at.add(out.scale(reach * (.45 + .5 * run))), at.add(out.scale(reach)), normal, .045 * (1 - run) + .01, i % 2 == 0 ? PALE : VIOLET, 1 - run);
            }
        }
        // The weight keeps coming down on it, and bites on every beat.
        float held = ease(since / 6) * (1 - ease((age - end + 5) / 6));
        float drop = Mth.frac(since / Plunge.BEAT);
        mesh.ring(at.add(normal.scale(1.7 * (1 - drop * drop))), u, v, wide * (1.2 - .3 * drop), age * .04, 34, .035 + .03 * drop, VIOLET, held * .55F * drop);
        if (since > Plunge.BEAT) { mesh.ring(at, u, v, wide * (.9 + .5 * ProceduralPlayerPose.outCubic(drop)), 0, 34, .06 * (1 - drop) + .01, PALE, held * .5F * (1 - drop) * (1 - drop)); }
        for (int i = 0; i < 12; i++) {
            float run = Mth.frac(age / 7 + random(i, one.id + 5));
            double angle = Math.TAU * (i + random(i, one.id + 6)) / 12, out = wide * (.45 + .55 * random(i, one.id + 7));
            var from = at.add(u.scale(Math.cos(angle) * out)).add(v.scale(Math.sin(angle) * out)).add(normal.scale(2.6 * (1 - run * run)));
            mesh.cross(from.add(normal.scale(.5 + .5 * run)), from, .022, i % 3 == 0 ? VIOLET : PALE, held * .55F * Mth.sin(Mth.PI * run));
        }
    }

    private static float random(int seed, int salt) {
        double wave = Math.sin(seed * 12.9898 + salt * 78.233) * 43758.5453;
        return (float) (wave - Math.floor(wave));
    }

    private static int light(Vec3 at) { return LevelRenderer.getLightColor(world, BlockPos.containing(at)); }

    /** The blows are felt nearby. */
    static Vec3 shake(Vec3 viewer, float time) {
        double much = 0;
        float last = 9;
        for (var one : FALLEN.values()) {
            float since = time - one.group.start - one.body.hit();
            if (one.body.wall() == null || since < 0 || since > 8 || time - one.group.start > one.group.end) { continue; }
            double near = 1 - viewer.distanceTo(contact(one)) / 24;
            if (near > 0) { much = Math.max(much, near * Math.min(1, one.body.far() / 8) * (1 - since / 8)); last = Math.min(last, since); }
        }
        return much <= 0 ? Vec3.ZERO : new Vec3(Mth.sin(last * 3.1F) * .06 * much, Mth.sin(last * 2.6F) * .1 * much * much, 0);
    }
}
