package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.SaberView.Brush;
import com.arcanegrimoires.magic.ExcaliburScar;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

import static com.arcanegrimoires.client.vfx.ExcaliburLight.CORE;
import static com.arcanegrimoires.client.vfx.ExcaliburLight.FLAME;
import static com.arcanegrimoires.client.vfx.ExcaliburLight.RIM;
import static com.arcanegrimoires.client.vfx.ExcaliburLight.YELLOW;
import static com.arcanegrimoires.client.vfx.SaberView.GOLD;
import static com.arcanegrimoires.client.vfx.SaberView.WHITE;
import static com.arcanegrimoires.client.vfx.SaberView.across;
import static com.arcanegrimoires.client.vfx.SaberView.ease;
import static com.arcanegrimoires.client.vfx.SaberView.outCubic;

/** The beam of Excalibur from the sword to where it ends, and what it tears out of the ground and of the walls. The blocks go away on the server. */
final class ExcaliburPath {
    /** Ticks that the beam keeps its strength, the whole of it, and until nothing is left of its blow. */
    static final float STEADY = 13, BEAM = 26, WHOLE = 36;
    /** The light is as wide as what it burns. */
    static final double RADIUS = 2.25;
    /** How far under the beam there can be ground for it to notice, and how far over it whatever it lifts goes. */
    private static final double DEEP = 5, STEP = 1;

    private final ArcaneVisuals.SaberCue cue;
    /** The sword of a player comes down first. */
    final float late;
    private final Vec3 from, axis, side, up;
    private final double length;
    /** The ground under every step of the beam, or null where there is none, and what it is made of. */
    private final Vec3[] ground;
    private final BlockState[] made;
    private final int[] tones;
    private final Vec3 end;
    private final int seed;
    /** The bottom of the furrow, once it is open, and the walls that the beam goes through. */
    private final Vec3[] bottom;
    private final BlockState[] walled;
    private final List<Chunk> chunks = new ArrayList<>();
    private int raised;

    /** A piece of what the beam breaks. */
    private record Chunk(BlockState state, Vec3 at, Vec3 speed, Vector3f spin, float size, float born, int light) {
        Vec3 now(float age) { return at.add(speed.scale(age)).add(0, -.04 * age * age, 0); }
    }
    private static final int LASTS = 26, MOST = 170;

    ExcaliburPath(ArcaneVisuals.SaberCue cue, ClientLevel level) {
        this.cue = cue;
        boolean player = cue.effect() == ArcaneVisuals.SaberEffect.PLAYER_BEAM;
        late = player ? 2 : 0;
        Vec3 aim = cue.axis().normalize();
        // From the hands of the player, not from their eyes.
        from = player ? cue.origin().add(across(aim).cross(aim).scale(-.4)).add(aim.scale(Math.min(.9, cue.length() * .5))) : cue.origin();
        end = cue.origin().add(aim.scale(cue.length()));
        length = from.distanceTo(end);
        axis = length < .01 ? aim : end.subtract(from).scale(1 / length);
        side = across(axis);
        up = side.cross(axis);
        seed = cue.boss() * 31 + (int) (cue.length() * 100);
        int steps = Mth.ceil(length / STEP) + 1;
        ground = new Vec3[steps];
        made = new BlockState[steps];
        tones = new int[steps];
        bottom = new Vec3[steps];
        walled = new BlockState[steps];
        for (int i = 0; i < steps; i++) {
            BlockPos inside = BlockPos.containing(from.add(axis.scale(Math.min(length + .4, i * STEP))));
            if (level.getBlockState(inside).isCollisionShapeFullBlock(level, inside)) walled[i] = level.getBlockState(inside);
            var hit = under(level, i);
            if (hit.getType() == HitResult.Type.MISS || hit.isInside()) continue;
            BlockPos pos = hit.getBlockPos();
            ground[i] = hit.getLocation();
            made[i] = level.getBlockState(pos);
            bottom[i] = ground[i];
            int tone = made[i].getMapColor(level, pos).col;
            tones[i] = VolumeMesh.blend(tone == 0 ? 0x9A9184 : tone, 0xE8CFA0, .6);
        }
    }

    /** The beam may be ploughing the ground, and then what counts is still its surface. */
    private BlockHitResult under(ClientLevel level, int step) {
        Vec3 at = from.add(axis.scale(Math.max(0, Math.min(length - .3, step * STEP))));
        BlockHitResult hit = null;
        for (double lift = .1; lift < 1.5; lift += 1.1) {
            Vec3 above = at.add(0, lift, 0);
            hit = level.clip(new ClipContext(above, above.add(0, -DEEP, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS && !hit.isInside()) break;
        }
        return hit;
    }

    /** What it lifts where it goes over. */
    void tick(ClientLevel level, float age) {
        age -= late;
        if (age < 0) return;
        float now = age;
        chunks.removeIf(chunk -> now - chunk.born > LASTS);
        if (age < 9) for (int i = 0; i < raised; i++) {
            if (ground[i] == null) continue;
            var hit = under(level, i);
            if (hit.getType() != HitResult.Type.MISS && !hit.isInside() && hit.getLocation().y < bottom[i].y) {
                // The pieces of the ground, only where it opens: the floor of the castle does not.
                if (bottom[i] == ground[i] && i > 1) for (int j = 0; j < 5; j++) fling(level, made[i], ground[i].add(0, .2, 0), .5 + j * .54, age, .42);
                bottom[i] = hit.getLocation();
            }
        }
        double reached = reach(age);
        for (; raised < ground.length && raised * STEP <= reached; raised++) {
            Vec3 at = ground[raised];
            if (walled[raised] != null) for (int i = 0; i < 9; i++) fling(level, walled[raised], from.add(axis.scale(raised * STEP)), i * 2.4 + raised, age, .5);
            if (at == null || raised < 2 || made[raised].getRenderShape() == RenderShape.INVISIBLE && made[raised].getFluidState().isEmpty()) continue;
            boolean wet = !made[raised].getFluidState().isEmpty();
            var random = level.random;
            for (int hand = -1; hand <= 1; hand += 2) {
                Vec3 edge = at.add(side.scale(hand * (1.7 + random.nextDouble() * .8))).add(0, .15, 0);
                for (int i = 0; i < 3; i++) {
                    Vec3 speed = side.scale(hand * (.12 + .3 * random.nextDouble())).add(axis.scale(.1 + .3 * random.nextDouble())).add(0, .25 + .4 * random.nextDouble(), 0);
                    level.addParticle(wet ? ParticleTypes.SPLASH : new BlockParticleOption(ParticleTypes.BLOCK, made[raised]), edge.x, edge.y, edge.z, speed.x * 3, speed.y * 3, speed.z * 3);
                }
                Vec3 drift = side.scale(hand * (.1 + .12 * random.nextDouble())).add(0, .06 + .1 * random.nextDouble(), 0);
                var dust = Minecraft.getInstance().particleEngine.createParticle(ParticleTypes.POOF, edge.x, edge.y + .3, edge.z, drift.x, drift.y, drift.z);
                if (dust != null) dust.scale(.7F).setColor((tones[raised] >> 16 & 255) / 255F, (tones[raised] >> 8 & 255) / 255F, (tones[raised] & 255) / 255F);
            }
        }
    }

    /** @param angle around the beam, where to it flies */
    private void fling(ClientLevel level, BlockState state, Vec3 at, double angle, float age, double size) {
        if (chunks.size() >= MOST) return;
        var random = level.random;
        Vec3 away = side.scale(Math.cos(angle)).add(new Vec3(0, 1, 0).scale(Math.sin(angle)));
        Vec3 place = at.add(away.scale(1.2 + random.nextDouble())).add(axis.scale(random.nextDouble() - .5));
        Vec3 speed = away.scale(.16 + .3 * random.nextDouble()).add(axis.scale(.1 + .4 * random.nextDouble())).add(0, .28 + .34 * random.nextDouble(), 0);
        if (state.getBlock() instanceof SpreadingSnowyDirtBlock) state = Blocks.DIRT.defaultBlockState();
        var spin = new Vector3f(random.nextFloat() - .5F, random.nextFloat() - .5F, random.nextFloat() - .5F).mul(.7F);
        chunks.add(new Chunk(state, place, speed, spin, (float) (size * (.45 + .8 * random.nextDouble())), age, brightest(level, at.add(0, 1.2, 0), place, at.subtract(axis.scale(2.5)))));
    }

    /** Some of these places may be inside a wall. */
    private static int brightest(ClientLevel level, Vec3... places) {
        int block = 0, sky = 0;
        for (var place : places) {
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(place));
            block = Math.max(block, LightTexture.block(light));
            sky = Math.max(sky, LightTexture.sky(light));
        }
        return LightTexture.pack(block, sky);
    }

    /** The pieces, before any light. */
    void rubble(PoseStack stack, MultiBufferSource buffers, float age) {
        age -= late;
        for (var chunk : chunks) {
            float since = age - chunk.born;
            if (since < 0 || since > LASTS) continue;
            Vec3 at = chunk.now(since);
            float size = chunk.size * (1 - ease((since - LASTS + 8) / 8));
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            stack.mulPose(new Quaternionf().rotationXYZ(chunk.spin.x * since + chunk.size * 9, chunk.spin.y * since, chunk.spin.z * since));
            stack.scale(size, size, size);
            stack.translate(-.5, -.5, -.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(chunk.state, stack, buffers, chunk.light, OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
    }

    private double reach(float age) { return length * ExcaliburScar.reach(age); }

    /** @param size from 0 to 1, how much light was gathered for it */
    void render(Brush brush, float age, float size) {
        age -= late;
        if (age < 0 || length < .05) return;
        double reached = reach(age);
        ground(brush, age, size);
        // What is on the other side of the beam goes under it, and what is on this one over it.
        int here = brush.eye().subtract(from).dot(side) > 0 ? 1 : -1;
        walls(brush, age, size, -here);
        float power = Math.min(1, .55F + age / 2) * (1 - ease((age - STEADY) / (BEAM - STEADY)));
        if (power > 0 && age < BEAM) beam(brush, age, reached, power);
        walls(brush, age, size, here);
        ExcaliburLight.impact(brush, end, ground[ground.length - 1], axis, age - 2.2F, .45F + .55F * size, seed);
        release(brush, age, size);
    }

    private void beam(Brush brush, float age, double reached, float power) {
        double beat = 1 + .05 * Math.sin(age * 2.3) + .04 * Math.sin(age * 5.1), wide = RADIUS * beat * (.22 + .78 * power);
        boolean flying = reached < length - .05;
        // A lance while it flies, and against what stops it, it spreads.
        DoubleUnaryOperator half = s -> wide * Math.min(1, .1 + .9 * Math.pow(s / 5.5, .75))
                * (flying ? Math.min(1, Math.pow(Math.max(0, reached - s) / 8, .7)) : 1 + .22 * Math.exp((s - reached) * .9)) * (1 + .05 * Math.sin(s * 1.1 - age * 2.6));
        DoubleUnaryOperator shown = s -> power < .4F ? power / .4F : 1;
        brush.paint().shaft(from, from.add(axis.scale(reached)), RIM, 26, u -> 3.1 * half.applyAsDouble(u * reached), u -> .5 * power);
        brush.shaft(from, from.add(axis.scale(reached)), GOLD, 26, u -> 4.2 * half.applyAsDouble(u * reached), u -> .34 * power);
        // Around its middle, so that it has a body from everywhere: also from the sword, and from in front.
        for (int i = 0; i < 9; i++) {
            double angle = i * Mth.TWO_PI / 9 + age * .1, open = wide * .74;
            Vec3 away = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
            Vec3 way = axis.scale(reached).add(away.scale(open * Math.min(1, reached / 7))).normalize();
            ExcaliburLight.blaze(brush, from.add(away.scale(.12)), way, reached, s -> .3 * half.applyAsDouble(s), 2.6, age * 2.7 + i, seed + i * 5, 3, s -> .85 * shown.applyAsDouble(s));
        }
        ExcaliburLight.blaze(brush, from, axis, reached, half, 1.8, age * 2.4, seed + 60, 4, shown);
        for (int i = 0; i < 4; i++) {
            double offset = i * Mth.HALF_PI + age * .55;
            brush.path(u -> {
                double s = u * reached, angle = offset + s * .42, open = .95 * half.applyAsDouble(s);
                return from.add(axis.scale(s)).add(side.scale(Math.cos(angle) * open)).add(up.scale(Math.sin(angle) * open));
            }, 40, .22 * power, i % 2 == 0 ? CORE : YELLOW, .85F * power, u -> Math.min(1, u * 5));
        }
        for (int wave = 0; wave < 7; wave++) {
            double at = (age * 2.2 + wave * 4.1) % Math.max(4, length + 2);
            if (at > reached || at < 1.5) continue;
            ExcaliburLight.thorns(brush.colors(), from.add(axis.scale(at)), side, up, .92 * half.applyAsDouble(at), 1.08 * half.applyAsDouble(at), .35 * power, 20, wave + age * .1, seed + wave * 40, wave % 2 == 0 ? CORE : YELLOW, 0, .8F * power);
        }
        for (int i = 0; i < 60; i++) {
            double run = (AshFire.noise(i) + age * (.06 + .06 * AshFire.noise(i + 70))) % 1, angle = i * 2.39996, s = reached * run, open = half.applyAsDouble(s) * (1 + .55 * AshFire.noise(i + 140));
            Vec3 at = from.add(axis.scale(s)).add(side.scale(Math.cos(angle) * open)).add(up.scale(Math.sin(angle) * open));
            brush.stroke(at, at.add(axis.scale(1.4 + 1.6 * AshFire.noise(i + 210))), .07 + .07 * power, i % 4 == 0 ? CORE : FLAME, 0, .9F * power * (float) Math.sin(Math.PI * run));
        }
        Vec3 head = from.add(axis.scale(reached));
        brush.glow(from.add(axis.scale(.5)), 1.5 * power * beat, SaberView.PALE, .75F * power);
        brush.glow(head, 3.4 * power * beat, WHITE, .8F * power);
    }

    /** The light over the ground and the cracks that it leaves. */
    private void ground(Brush brush, float age, float size) {
        Vec3 out = side;
        for (int i = 0; i + 1 < ground.length; i++) {
            Vec3 a = ground[i], b = ground[i + 1];
            if (a == null || b == null || Math.abs(a.y - b.y) > 1.3) continue;
            float since = age - 2.6F * i / Math.max(1, ground.length - 1);
            if (since < 0) continue;
            Vec3 lift = new Vec3(0, .06, 0), low = a.add(lift), next = b.add(lift), deep = bottom[i].add(lift), then = bottom[i + 1].add(lift);
            boolean furrow = low.y - deep.y > .4 || next.y - then.y > .4;
            float glow = ease(since * 1.4F) * (1 - ease((since - 10) / 20)) * (.5F + .5F * size);
            double nearSword = Math.min(1, .25 + i / 5.0), wide = 3.3 * nearSword;
            for (int hand = -1; hand <= 1; hand += 2) {
                Vec3 open = out.scale(hand * wide);
                if (furrow) {
                    // The light stays at the bottom, climbs the sides and spills over the edge.
                    Vec3 foot = out.scale(hand * 1.3), edge = out.scale(hand * 2.7);
                    brush.colors().shaded(deep, CORE, .95F * glow, then, CORE, .95F * glow, then.add(foot), YELLOW, .9F * glow, deep.add(foot), YELLOW, .9F * glow);
                    brush.colors().shaded(deep.add(foot), YELLOW, .9F * glow, then.add(foot), YELLOW, .9F * glow, next.add(edge), FLAME, .7F * glow, low.add(edge), FLAME, .7F * glow);
                    brush.colors().shaded(low.add(edge), FLAME, .7F * glow, next.add(edge), FLAME, .7F * glow, next.add(open.scale(1.3)), RIM, 0, low.add(open.scale(1.3)), RIM, 0);
                    brush.mesh().shaded(deep, GOLD, .7F * glow, then, GOLD, .7F * glow, next.add(edge), GOLD, .1F * glow, low.add(edge), GOLD, .1F * glow);
                } else {
                    brush.colors().shaded(low, YELLOW, .9F * glow, next, YELLOW, .9F * glow, next.add(open), RIM, 0, low.add(open), RIM, 0);
                    brush.mesh().shaded(low, GOLD, .6F * glow, next, GOLD, .6F * glow, next.add(open), GOLD, 0, low.add(open), GOLD, 0);
                }
                // The ground opens in white lines, away from it and forward.
                double root = AshFire.noise(seed + i * 9 + hand), far = (1.3 + 2.2 * AshFire.noise(seed + i * 9 + hand + 40)) * nearSword * outCubic(since / 4);
                Vec3 start = low.lerp(next, root).add(out.scale(hand * (furrow ? 2.5 : .9) * nearSword)), bend = start.add(out.scale(hand * far * .5)).add(axis.scale(.7 * far)), stop = start.add(out.scale(hand * far)).add(axis.scale(.8 * far));
                float crack = 1 - ease((since - 12) / 20);
                brush.paint().stroke(start, bend, .22, FLAME, crack, crack);
                brush.paint().stroke(bend, stop, .16, RIM, crack, 0);
                brush.stroke(start, bend, .12, WHITE, crack, .8F * crack);
                brush.stroke(bend, stop, .08, WHITE, .8F * crack, 0);
            }
        }
    }

    /** What the ground is made of opens to one side, torn above, with the light of the beam at its foot. */
    private void walls(Brush brush, float age, float size, int hand) {
        for (int i = 2; i + 1 < ground.length; i++) {
            Vec3 a = ground[i], b = ground[i + 1];
            if (a == null || b == null || Math.abs(a.y - b.y) > 1.3) continue;
            float life = (age - 2.6F * i / Math.max(1, ground.length - 1)) / 15;
            if (life <= 0 || life >= 1) continue;
            double tall = (1.1 + 1.5 * size) * Math.sin(Math.PI * Math.pow(life, .55)), lean = 1.5 * outCubic(life), open = Math.min(1, .3 + i / 6.0) * (RADIUS + .25 + .5 * lean);
            float solid = .92F * (1 - life * life);
            int tone = tones[i];
            for (int k = 0; k < 2; k++) {
                int id = seed + i * 11 + k * 5 + hand;
                Vec3 foot = a.lerp(b, k * .5).add(side.scale(hand * open)), then = a.lerp(b, k * .5 + .5).add(side.scale(hand * open));
                double high = tall * (.4 + .9 * AshFire.noise(id));
                Vec3 rise = side.scale(hand * (.35 * high + lean * .4)).add(0, high, 0).add(axis.scale(.7 * high));
                Vec3 top = foot.lerp(then, .5 + .5 * AshFire.noise(id + 60)).add(rise);
                brush.colors().shaded(foot, YELLOW, solid, then, YELLOW, solid, then.add(rise.scale(.42)), tone, solid, foot.add(rise.scale(.42)), tone, solid);
                brush.colors().shaded(foot.add(rise.scale(.42)), tone, solid, then.add(rise.scale(.42)), tone, solid, top, tone, .7F * solid, top, tone, .7F * solid);
                brush.mesh().shaded(foot, GOLD, .5F * solid, then, GOLD, .5F * solid, then.add(rise.scale(.35)), RIM, 0, foot.add(rise.scale(.35)), RIM, 0);
            }
        }
    }

    /** Around whoever lets it go. */
    private void release(Brush brush, float age, float size) {
        Vec3 floor = ground[0] == null ? null : ground[0].add(0, .07, 0), flat = new Vec3(axis.x, 0, axis.z);
        float power = .5F + .5F * size;
        ExcaliburLight.burst(brush, from.add(axis.scale(.6)), side, up, 4.2, age / 9, seed + 1, power);
        if (floor == null) return;
        for (int i = 0; i < 3; i++) ExcaliburLight.burst(brush, floor.add(0, .01 * i, 0), 7.5 + 1.5 * i, (age - 2.6F * i) / 13, seed + 10 * i, power);
        if (flat.lengthSqr() < .02) return;
        float left = power * (1 - ease((age - 5) / 12));
        ExcaliburLight.rays(brush, floor.add(0, .03, 0), ExcaliburLight.EAST, ExcaliburLight.SOUTH, 1, 1 + 12 * outCubic((age + 1) / 5), 40, seed, seed + 7, .9F * left);
    }

    /** The beam is there from the first moment, or once the sword of the player is down. */
    float age(float raw) { return raw - late; }
    double length() { return length; }
    Vec3 from() { return from; }
    Vec3 end() { return end; }
}
