package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.net.ArcaneVisuals;
import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A pillar that comes down drum by drum. How they fall was simulated in Blender, once for every height: blender/derrumbe.py.
 * Here it is turned to where the beam went, and it ends on the ground that there is.
 */
final class PillarFallView {
    /** Ticks that the drums stay on the ground, and that they take to turn into dust. */
    private static final int CRUMBLES = 12;
    private static final Clips CLIPS = Clips.read();
    private static final List<PillarFallView> ALL = new ArrayList<>();

    private record Drum(int[] lugar, int[] giro) {
        Vec3 at(float tick) { return new Vec3(of(lugar, 3, 0, tick) / 100, of(lugar, 3, 1, tick) / 100, of(lugar, 3, 2, tick) / 100); }
        Quaternionf turn(float tick) { return new Quaternionf(of(giro, 4, 1, tick), of(giro, 4, 2, tick), of(giro, 4, 3, tick), of(giro, 4, 0, tick)).normalize(); }

        private static float of(int[] track, int width, int which, float tick) {
            int last = track.length / width - 1, before = Mth.clamp((int) tick, 0, last), after = Math.min(last, before + 1);
            return Mth.lerp(Mth.clamp(tick - before, 0, 1), track[before * width + which], track[after * width + which]);
        }
    }

    private record Clips(int hueco, int fin, Map<Integer, Drum[]> altos) {
        static Clips read() {
            try (var file = PillarFallView.class.getResourceAsStream("/assets/arcane_grimoires/excalibur/derrumbe.json")) {
                return new Gson().fromJson(new InputStreamReader(file, StandardCharsets.UTF_8), Clips.class);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static final class Course {
        final List<ArcaneVisuals.Piece> pieces;
        final Drum drum;
        final Vec3 start;
        /** Where it ends, and the first tick that it touches the ground. */
        Vec3 rest;
        final int lands, crumbles;

        Course(List<ArcaneVisuals.Piece> pieces, Drum drum, Vec3 start, int crumbles) {
            this.pieces = pieces;
            this.drum = drum;
            this.start = start;
            this.crumbles = crumbles;
            int lands = CLIPS.fin;
            for (int tick = 9; tick < CLIPS.fin; tick++) {
                double fell = drum.at(tick - 1).y - drum.at(tick).y, falls = drum.at(tick).y - drum.at(tick + 1).y;
                if (fell > .3 && falls < fell * .55) {
                    lands = tick;
                    break;
                }
            }
            this.lands = lands;
        }
    }

    /** When it starts, which is once its blocks are gone here too. */
    private int start;
    private final Quaternionf way;
    private final boolean mirrored;
    private final Vec3 axis;
    private final List<Course> courses = new ArrayList<>();
    private boolean settled;

    static void add(ArcaneVisuals.PillarFallCue cue, int tick) {
        for (var stack : cue.stacks()) if (!stack.pieces().isEmpty()) ALL.add(new PillarFallView(cue.way(), stack, tick));
    }

    private PillarFallView(Direction way, ArcaneVisuals.Stack stack, int tick) {
        start = tick;
        // Its x is where the beam goes.
        this.way = new Quaternionf().rotationY((float) Math.atan2(-way.getStepZ(), way.getStepX()));
        var layers = new TreeMap<Integer, List<ArcaneVisuals.Piece>>();
        for (var piece : stack.pieces()) layers.computeIfAbsent(piece.pos().getY(), y -> new ArrayList<>()).add(piece);
        var x = stack.pieces().stream().mapToInt(piece -> piece.pos().getX()).summaryStatistics();
        var z = stack.pieces().stream().mapToInt(piece -> piece.pos().getZ()).summaryStatistics();
        axis = new Vec3((x.getMin() + x.getMax() + 1) / 2.0, layers.firstKey(), (z.getMin() + z.getMax() + 1) / 2.0);
        mirrored = AshFire.noise(x.getMin() * 31 + z.getMin()) > .5;
        var drums = CLIPS.altos.get(Math.min(layers.size(), CLIPS.altos.size()));
        for (var layer : layers.entrySet()) {
            int i = courses.size();
            courses.add(new Course(layer.getValue(), drums[Math.min(i, drums.length - 1)], new Vec3(axis.x, layer.getKey() + .5, axis.z),
                    CLIPS.fin - CRUMBLES + (int) (8 * AshFire.noise(i * 7 + x.getMin()))));
        }
    }

    /** From where the simulation was made to the world, around the foot of the pillar. */
    private Vec3 across(Vec3 at) {
        var turned = way.transform(new org.joml.Vector3f((float) at.x, 0, (float) (mirrored ? -at.z : at.z)));
        return new Vec3(turned.x, 0, turned.z);
    }

    /** Where each drum ends: on the ground that is there, and never on the other side of a wall. */
    private void settle(ClientLevel level) {
        settled = true;
        for (var course : courses) {
            Vec3 end = course.drum.at(CLIPS.fin), away = across(end), out = axis.add(0, .5, 0);
            double far = away.length();
            if (far > .1) {
                var wall = level.clip(new ClipContext(out, out.add(away.scale(1 + .8 / far)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
                if (wall.getType() != HitResult.Type.MISS) away = away.scale(Math.max(0, wall.getLocation().distanceTo(out) - .8) / far);
            }
            Vec3 over = out.add(away);
            var ground = level.clip(new ClipContext(over, over.add(0, -24, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            course.rest = new Vec3(away.x, ground.getLocation().y + end.y, away.z);
        }
    }

    private Vec3 place(Course course, float age) {
        Vec3 now = course.drum.at(age), first = course.drum.at(0), end = course.drum.at(CLIPS.fin), away = across(now);
        double asked = Math.hypot(end.x, end.z), short_ = asked < .1 ? 1 : Math.hypot(course.rest.x, course.rest.z) / asked;
        double left = (now.y - end.y) / Math.max(.5, first.y - end.y);
        return new Vec3(axis.x + away.x * short_, course.rest.y + left * Math.max(0, course.start.y - course.rest.y), axis.z + away.z * short_);
    }

    static boolean visible() { return !ALL.isEmpty(); }
    static void clear() { ALL.clear(); }

    static void update(ClientLevel level, int tick) {
        for (var view : ALL) {
            if (!view.settled && (view.gone(level) || tick - view.start > 10)) {
                view.start = tick;
                view.settle(level);
            }
            if (view.settled) view.tick(level, tick - view.start);
        }
        ALL.removeIf(view -> tick - view.start > CLIPS.fin + CRUMBLES);
    }

    private boolean gone(ClientLevel level) { return courses.stream().allMatch(course -> course.pieces.stream().allMatch(piece -> level.getBlockState(piece.pos()) != piece.state())); }

    private void tick(ClientLevel level, int age) {
        var random = level.random;
        for (int i = 0; i < courses.size(); i++) {
            var course = courses.get(i);
            Vec3 at = place(course, age);
            var state = course.pieces.get(random.nextInt(course.pieces.size())).state();
            // The joints open.
            if (age < 9 && random.nextInt(3) == 0) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + random.nextDouble() * 2 - 1, at.y - .5, at.z + random.nextDouble() * 2 - 1, 0, 0, 0);
            if (age == course.lands) {
                burst(level, at, course, 16, .16);
                if (i % 2 == 0) level.playLocalSound(at.x, at.y, at.z, i % 4 == 0 ? SoundEvents.MACE_SMASH_GROUND_HEAVY : state.getSoundType().getBreakSound(), SoundSource.BLOCKS, i % 4 == 0 ? 1.1F : 1.6F, .5F + .25F * random.nextFloat(), false);
            }
            if (age == course.crumbles) {
                burst(level, at, course, 10, .05);
                if (i % 3 == 0) level.playLocalSound(at.x, at.y, at.z, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, .8F, .6F, false);
            }
        }
    }

    private static void burst(ClientLevel level, Vec3 at, Course course, int bits, double speed) {
        var random = level.random;
        for (int i = 0; i < bits; i++) {
            var state = course.pieces.get(i % course.pieces.size()).state();
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x + random.nextDouble() * 1.8 - .9, at.y - .2 + .5 * random.nextDouble(), at.z + random.nextDouble() * 1.8 - .9,
                    random.nextGaussian() * .1, .15 + .2 * random.nextDouble(), random.nextGaussian() * .1);
        }
        int tone = VolumeMesh.blend(course.pieces.getFirst().state().getMapColor(level, BlockPos.containing(at)).col, 0xD8D0C2, .7);
        for (int i = 0; i < 4; i++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            var dust = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.POOF, at.x + Math.cos(angle) * .9, at.y - .2, at.z + Math.sin(angle) * .9, Math.cos(angle) * speed, .02 + .04 * random.nextDouble(), Math.sin(angle) * speed);
            if (dust != null) dust.scale(1.1F).setColor((tone >> 16 & 255) / 255F, (tone >> 8 & 255) / 255F, (tone & 255) / 255F);
        }
    }

    static void render(PoseStack stack, MultiBufferSource buffers, Vec3 eye, ClientLevel level, float time) {
        for (var view : ALL) if (view.settled && view.axis.distanceToSqr(eye) < 96 * 96) view.draw(stack, buffers, level, time - view.start);
    }

    private void draw(PoseStack stack, MultiBufferSource buffers, ClientLevel level, float age) {
        var back = new Quaternionf(way).conjugate();
        for (var course : courses) {
            float left = 1 - Mth.clamp((age - course.crumbles) / CRUMBLES, 0, 1);
            if (left <= 0) continue;
            Vec3 at = place(course, age);
            var turn = course.drum.turn(age);
            if (mirrored) turn.set(-turn.x, -turn.y, turn.z, turn.w);
            stack.pushPose();
            // It crumbles from above, over the ground.
            stack.translate(at.x, at.y - .5 * (1 - left), at.z);
            stack.mulPose(new Quaternionf(way).mul(turn).mul(back));
            stack.scale(left, left, left);
            for (var piece : course.pieces) {
                stack.pushPose();
                stack.translate(piece.pos().getX() - axis.x, -.5, piece.pos().getZ() - axis.z);
                // As a block of the world, so that nothing changes when it starts.
                var blocks = Minecraft.getInstance().getBlockRenderer();
                blocks.getModelRenderer().tesselateWithoutAO(level, blocks.getBlockModel(piece.state()), piece.state(), piece.pos(), stack,
                        buffers.getBuffer(ItemBlockRenderTypes.getMovingBlockRenderType(piece.state())), false, RandomSource.create(), piece.state().getSeed(piece.pos()), OverlayTexture.NO_OVERLAY);
                stack.popPose();
            }
            stack.popPose();
        }
    }

    /** Heavy things that hit the ground. */
    static Vec3 shake(Vec3 position, float time) {
        double power = 0;
        for (var view : ALL) if (view.settled) for (var course : view.courses) {
            float since = time - view.start - course.lands;
            if (since >= 0 && since < 9) power += .5 * Math.exp(-since * .45) * Mth.clamp(1 - position.distanceTo(view.axis) / 18, 0, 1);
        }
        power = Math.min(1.8, power);
        return power <= 0 ? Vec3.ZERO : new Vec3(Math.cos(time * 2.3) * power, Math.sin(time * 1.9) * power * .85, 0);
    }
}
