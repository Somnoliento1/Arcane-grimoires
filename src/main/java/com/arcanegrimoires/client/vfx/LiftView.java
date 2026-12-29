package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.GravitySpells;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Vuelo Gravitacional: two blocks of the ground the caster stood on, one under each foot, that work like lifts.
 * They break out of the ground, push the caster up, take turns pushing while climbing, lean into every turn and
 * shake before they give way. All of that was animated in Blender (assets/arcane_grimoires/flight), and here the
 * animations are mixed by what the caster is doing. Each client draws it on its own; the server only knows that they fly.
 */
final class LiftView {
    private static final int LIFTOFF = 7, WARNING = 50, COLLAPSE = 16;
    private static final double CLIMB = .36;
    /** Edge of a block and distance of each one to the side, as in the Blender file. */
    private static final float SIZE = .47F, STANCE = .262F;
    /** Blocks per tick at which the caster leans as much as in the animation. */
    private static final float FULL_SPEED = .5F;
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1);

    private int start;
    private BlockState top = Blocks.STONE.defaultBlockState(), under = top;
    private BlockPos source = BlockPos.ZERO;
    private boolean torn, wasGrounded, summoned;
    private int airborne, brokenAt = -1;
    private float deploy, oldDeploy, beat, oldBeat, climb, oldClimb, phase, oldPhase, loose, oldLoose;
    private int landedAt = -1;
    private float fallen;
    private Vec3 drift = Vec3.ZERO, oldDrift = Vec3.ZERO, ruins = Vec3.ZERO, momentum = Vec3.ZERO;
    private float ruinYaw;

    private LiftView(int tick) { start = tick; }

    /** @param cast whether the ability was used on this very tick. @return null once nothing is left of the blocks */
    static LiftView update(LiftView view, AbstractClientPlayer player, int movement, boolean cast, ClientLevel world, int tick) {
        boolean flying = (movement & 2) != 0 && player.isAlive() && !player.isSpectator() && !player.isPassenger();
        if (view == null || view.brokenAt >= 0 && flying) {
            if (!flying) { return null; }
            view = new LiftView(tick);
        }
        if (cast) { view.start = tick; }
        view.tick(player, flying, world, tick);
        return view.brokenAt >= 0 && tick - view.brokenAt > COLLAPSE && view.loose <= 0 ? null : view;
    }

    private void tick(AbstractClientPlayer player, boolean flying, ClientLevel world, int tick) {
        if (brokenAt >= 0) { fall(player, tick); return; }
        if (!flying) {
            if (deploy < .5F) { brokenAt = tick - COLLAPSE - 1; return; }
            shatter(player, world, tick);
            return;
        }
        boolean grounded = player.onGround();
        airborne = grounded ? 0 : airborne + 1;
        if (!torn || grounded && !wasGrounded) { sample(player, world); }
        if (airborne == 1 && wasGrounded || !torn) {
            dust(world, player.position(), 9, .16);
            sound(world, player.position(), top.getSoundType().getBreakSound(), .7F, .62F);
        }
        // Called in mid-air they rise to the feet. Otherwise the ground gives them up as the caster leaves it.
        if (grounded) { summoned = false; }
        else if (!torn) { summoned = true; }
        torn = true;
        wasGrounded = grounded;

        if (player instanceof LocalPlayer self && tick - start < LIFTOFF && self.getAbilities().mayfly) {
            if (!self.getAbilities().flying) {
                self.getAbilities().flying = true;
                self.onUpdateAbilities();
            }
            var motion = self.getDeltaMovement();
            self.setDeltaMovement(motion.x, Math.max(motion.y, CLIMB), motion.z);
        }

        oldDeploy = deploy;
        deploy = Mth.clamp(deploy + (airborne > 0 ? .2F : -.25F), 0, 1);
        var moved = new Vec3(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo);
        // Teleports, such as the steps along a wall, are not speed.
        if (moved.lengthSqr() > 9) { moved = Vec3.ZERO; }
        oldDrift = drift;
        drift = drift.lerp(moved, .24);
        oldClimb = climb;
        climb = Mth.clamp((float) drift.y * 2.6F, -1, 1);
        oldBeat = beat;
        beat += .13F + .34F * Math.abs(climb);
        oldPhase = phase;
        var clip = clip();
        if (clip != null) {
            for (var share : flight(yaw(player, 1), tick, 1)) { phase += share.weight / length(clip, share.name); }
        }

        int left = remaining(tick);
        if (left <= WARNING && deploy > .5F && left % Math.max(4, left / 5) == 0) {
            dust(world, player.position().add(0, -SIZE, 0), 3, .1);
            sound(world, player.position(), top.getSoundType().getHitSound(), .5F, .55F + .3F * (1 - left / (float) WARNING));
        }
    }

    /** Nothing under the feet any more, until they find the ground. */
    private void fall(AbstractClientPlayer player, int tick) {
        oldLoose = loose;
        if (landedAt < 0) {
            fallen += (float) Math.max(0, player.yo - player.getY());
            boolean free = player.isAlive() && !player.isInWater() && !player.isFallFlying() && !player.isPassenger() && !player.getAbilities().flying;
            if (free && player.onGround()) { landedAt = tick; }
            else { loose = Mth.clamp(loose + (free ? .34F : -.25F), 0, 1); }
        }
        if (landedAt >= 0) {
            // The knees bend as much as the height deserves.
            float landing = Mth.clamp((landedAt + 12 - tick) / 4F, 0, 1) * Mth.clamp(fallen / 3, 0, 1);
            loose = Math.max(Math.min(loose, landing), loose - .34F);
        }
    }

    private int remaining(int tick) { return Math.max(0, start + GravitySpells.FLIGHT - tick); }

    /** The blocks look like the ground they come from. Cast in mid-air, they come from whatever is further below. */
    private void sample(AbstractClientPlayer player, ClientLevel world) {
        var pos = BlockPos.containing(player.getX(), player.getY() - .2, player.getZ()).mutable();
        for (int i = 0; i < 48 && pos.getY() >= world.getMinBuildHeight(); i++, pos.move(0, -1, 0)) {
            var state = world.getBlockState(pos);
            if (!solid(state)) { continue; }
            top = state;
            source = pos.immutable();
            var next = world.getBlockState(source.below());
            under = solid(next) ? next : state;
            return;
        }
    }

    private static boolean solid(BlockState state) {
        return state.getRenderShape() == RenderShape.MODEL && state.blocksMotion() && state.getFluidState().isEmpty() && !state.hasBlockEntity();
    }

    private void shatter(AbstractClientPlayer player, ClientLevel world, int tick) {
        brokenAt = tick;
        loose = oldLoose = deploy;
        ruins = player.position();
        momentum = new Vec3(drift.x, Mth.clamp(player.getY() - player.yo, -.6, 0), drift.z);
        ruinYaw = player.yBodyRot;
        dust(world, ruins.add(0, -SIZE * .5, 0), 16, .22);
        sound(world, ruins, top.getSoundType().getBreakSound(), 1, .7F);
    }

    private void dust(ClientLevel world, Vec3 at, int count, double spread) {
        for (int i = 0; i < count; i++) {
            boolean deep = i % 3 == 0;
            world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, deep ? under : top), at.x + world.random.nextGaussian() * spread * 1.6,
                    at.y + world.random.nextDouble() * .1, at.z + world.random.nextGaussian() * spread * 1.6,
                    world.random.nextGaussian() * spread, world.random.nextDouble() * spread, world.random.nextGaussian() * spread);
        }
    }

    private static void sound(ClientLevel world, Vec3 at, SoundEvent sound, float volume, float pitch) {
        world.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    // --- Where everything is ---

    private static BlenderClip clip() { return BlenderClip.of("flight", "vuelo"); }
    private static int length(BlenderClip clip, String name) { return clip.mark(name + " fin") - clip.mark(name); }

    private float presence(float partial) { return brokenAt >= 0 ? 0 : ProceduralPlayerPose.inOutSine(Mth.lerp(partial, oldDeploy, deploy)); }
    private float hold(float partial) { return brokenAt >= 0 ? ProceduralPlayerPose.inOutSine(Mth.lerp(partial, oldLoose, loose)) : presence(partial); }
    private static float yaw(AbstractClientPlayer player, float partial) { return Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot); }

    /** One of the animations of the file and how much of it there is. @param frame counted from where it starts */
    private record Share(String name, float weight, float frame, boolean mirrored) {}

    private List<Share> shares(float yaw, int tick, float partial) {
        if (brokenAt < 0) { return flight(yaw, tick, partial); }
        float age = tick + partial, slip = ProceduralPlayerPose.inOutSine((age - brokenAt) / 5), land = landedAt < 0 ? 0 : Mth.clamp((age - landedAt) / 2, 0, 1);
        var out = new ArrayList<Share>();
        // The legs still look for the blocks for a moment.
        if (slip < 1) { for (var share : flight(yaw, tick, partial)) { out.add(new Share(share.name, share.weight * (1 - slip) * (1 - land), share.frame, share.mirrored)); } }
        if (slip > 0 && land < 1) { out.add(new Share("cae", slip * (1 - land), (age - brokenAt) % 24, false)); }
        if (land > 0) { out.add(new Share("aterriza", land, age - landedAt, false)); }
        return out;
    }

    private List<Share> flight(float yaw, int tick, float partial) {
        var local = oldDrift.lerp(drift, partial).yRot((yaw - 180) * Mth.DEG_TO_RAD).scale(1 / FULL_SPEED);
        float ahead = Mth.clamp((float) -local.z, -1, 1), side = Mth.clamp((float) local.x, -1, 1), rise = Mth.lerp(partial, oldClimb, climb);
        float level = Math.abs(ahead) + Math.abs(side), pace = Math.min(1, Mth.sqrt(ahead * ahead + side * side)) / Math.max(level, 1e-4F);
        float upright = 1 - Math.abs(rise) * (1 - .4F * pace * level), doom = .85F * Mth.clamp(1 - remaining(tick) / (float) WARNING, 0, 1);
        float free = airborne + partial, takeoff = summoned ? 0 : 1 - ProceduralPlayerPose.inOutSine((free - 12) / 6), calm = (1 - doom) * (1 - takeoff);
        var out = new ArrayList<Share>();
        add(out, "quieto", (1 - pace * level) * upright * calm, partial, false);
        add(out, "avanza", Math.max(0, ahead) * pace * upright * calm, partial, false);
        add(out, "retrocede", Math.max(0, -ahead) * pace * upright * calm, partial, false);
        add(out, "costado", Math.abs(side) * pace * upright * calm, partial, side < 0);
        add(out, rise > 0 ? "sube" : "baja", (1 - upright) * calm, partial, false);
        if (doom > 0) { out.add(new Share("tiembla", doom * (1 - takeoff), (tick + partial) % 12, false)); }
        if (takeoff > 0) { out.add(new Share("despega", takeoff, Math.min(free, 18), false)); }
        return out;
    }

    /** The ones that repeat go at the same pace, so that a foot which goes up in one also goes up in the next. */
    private void add(List<Share> out, String name, float weight, float partial, boolean mirrored) {
        var clip = clip();
        if (weight > .001F && clip != null) { out.add(new Share(name, weight, Mth.frac(Mth.lerp(partial, oldPhase, phase)) * length(clip, name), mirrored)); }
    }

    private static float[] mix(BlenderClip clip, List<Share> shares, String part) {
        var out = new float[BlenderClip.CHANNELS];
        for (var share : shares) {
            var track = clip.part(share.mirrored ? BlenderClip.opposite(part) : part);
            for (int i = 0; i < out.length; i++) {
                boolean flip = share.mirrored && (i == BlenderClip.X || i == BlenderClip.RY || i == BlenderClip.RZ);
                out[i] += share.weight * (flip ? -1 : 1) * track.at(i, clip.mark(share.name) + share.frame);
            }
        }
        return out;
    }

    private static void move(PoseStack stack, float[] to, float amount) {
        stack.translate(to[BlenderClip.X] * amount / 16, to[BlenderClip.Y] * amount / 16, to[BlenderClip.Z] * amount / 16);
        stack.mulPose(new Quaternionf().rotationZYX(to[BlenderClip.RZ] * amount, to[BlenderClip.RY] * amount, to[BlenderClip.RX] * amount));
    }

    /** Leans the caster into the movement and lowers the hips. The stack is at the feet, already turned to the body's yaw. */
    void root(PoseStack stack, float yaw, int tick, float partial) {
        var clip = clip();
        float hold = hold(partial);
        if (hold <= 0 || clip == null) { return; }
        var shares = shares(yaw, tick, partial);
        move(stack, mix(clip, shares, "root"), hold);
        move(stack, mix(clip, shares, "hips"), hold);
    }

    /** @param rightArm and leftArm how free each arm is of what else it may be doing. @param torso the same for the body */
    void pose(HumanoidModel<?> model, float yaw, float torso, float rightArm, float leftArm, int tick, float partial) {
        var clip = clip();
        float hold = hold(partial);
        if (hold <= 0 || clip == null) { return; }
        var shares = shares(yaw, tick, partial);
        limb(model.rightLeg, mix(clip, shares, "right_leg"), clip.part("right_leg"), hold);
        limb(model.leftLeg, mix(clip, shares, "left_leg"), clip.part("left_leg"), hold);
        limb(model.body, mix(clip, shares, "body"), clip.part("body"), hold * torso);
        limb(model.rightArm, mix(clip, shares, "right_arm"), clip.part("right_arm"), hold * rightArm);
        limb(model.leftArm, mix(clip, shares, "left_arm"), clip.part("left_arm"), hold * leftArm);
        // The head keeps looking where the caster looks, and does not bow behind the arms that hold the book.
        var head = mix(clip, shares, "head");
        var rest = model.head.getInitialPose();
        model.head.x += (head[BlenderClip.X] - rest.x) * hold * torso;
        model.head.y += (head[BlenderClip.Y] - rest.y) * hold * torso;
        model.head.z += (head[BlenderClip.Z] - rest.z) * hold * torso;
        model.head.xRot += head[BlenderClip.RX] * hold * (.3F + .7F * torso);
        model.head.yRot += head[BlenderClip.RY] * hold * (.3F + .7F * torso);
        model.head.zRot += head[BlenderClip.RZ] * hold * (.3F + .7F * torso);
    }

    private static void limb(ModelPart part, float[] to, BlenderClip.Track track, float amount) {
        if (amount <= 0) { return; }
        part.x = Mth.lerp(amount, part.x, to[BlenderClip.X]);
        part.y = Mth.lerp(amount, part.y, to[BlenderClip.Y]);
        part.z = Mth.lerp(amount, part.z, to[BlenderClip.Z]);
        part.xRot = Mth.lerp(amount, part.xRot, to[BlenderClip.RX]);
        part.yRot = Mth.lerp(amount, part.yRot, to[BlenderClip.RY]);
        part.zRot = Mth.lerp(amount, part.zRot, to[BlenderClip.RZ]);
        if (track.knee() > 0) { BentLimb.of(part).arcane$bend(to[BlenderClip.BEND] * amount, track.knee()); }
    }

    // --- Drawing ---

    void render(PoseStack stack, MultiBufferSource buffers, ArcaneMesh mesh, AbstractClientPlayer player, Vec3 surface, Vec3 eye, int tick, float partial) {
        if (brokenAt >= 0) {
            crumble(stack, buffers, player.clientLevel, tick - brokenAt + partial);
            return;
        }
        var feet = player.getPosition(partial);
        float presence = presence(partial);
        if (oldDeploy + deploy <= 0 || player.isInvisible() || feet.distanceToSqr(eye) > 96 * 96) { return; }
        var clip = clip();
        if (clip == null) { return; }
        float yaw = yaw(player, partial);
        int light = LevelRenderer.getLightColor(player.clientLevel, BlockPos.containing(feet.x, feet.y + .2, feet.z));
        stack.pushPose();
        stack.translate(feet.x, feet.y, feet.z);
        stack.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        ProceduralPlayerPose.cling(stack, surface, yaw);
        var shares = shares(yaw, tick, partial);
        move(stack, mix(clip, shares, "root"), presence);
        var trail = oldDrift.lerp(drift, partial).yRot((yaw - 180) * Mth.DEG_TO_RAD);
        float effort = Math.abs(Mth.lerp(partial, oldClimb, climb)), time = Mth.lerp(partial, oldBeat, beat);
        for (int side = -1; side <= 1; side += 2) {
            var moved = mix(clip, shares, side > 0 ? "right_block" : "left_block");
            float height = moved[BlenderClip.Y] / 16 - (summoned ? (1 - presence) * 1.6F : 0);
            double x = side * STANCE + moved[BlenderClip.X] / 16, z = moved[BlenderClip.Z] / 16;
            block(stack, buffers, player.clientLevel, top, new Vec3(x, height - SIZE * .5, z),
                    new Quaternionf().rotationZYX(moved[BlenderClip.RZ], moved[BlenderClip.RY], moved[BlenderClip.RX]), summoned ? SIZE * presence : SIZE, light);
            // Bits of the ground below that were torn out as well and hang on behind.
            for (int i = 0; i < 4; i++) {
                float size = .1F + .045F * ((i * 7 + side + 1) % 3), lag = 1.1F + i * .55F, turn = time * (.35F + .1F * i) * side + i * 1.9F;
                double drop = SIZE + .07 + i * .085;
                block(stack, buffers, player.clientLevel, under, new Vec3(x + Math.cos(turn) * (.13 - i * .015) - trail.x * lag * .5,
                        height - drop - Math.max(0, trail.y) * lag * .45, z + Math.sin(turn) * (.13 - i * .015) - trail.z * lag * .5),
                        tumble(turn, turn * .7F), size * presence, light);
            }
            // The gravity that carries them runs down from the block, faster while it climbs.
            for (int i = 0; i < 2; i++) {
                float run = Mth.positiveModulo(time * .19F + i * .5F + side * .25F, 1), fade = presence * (1 - run) * Math.min(1, run * 6) * (.6F + .4F * effort);
                mesh.ring(new Vec3(x, height - SIZE - .03 - run * (.35 + .4 * effort), z), EAST, NORTH, .27 - .11 * run, time * side, 16, .045, i == 0 ? PALE : VIOLET, fade);
            }
        }
        stack.popPose();
    }

    private void crumble(PoseStack stack, MultiBufferSource buffers, ClientLevel world, float age) {
        float size = SIZE * .5F * (1 - Mth.clamp((age - 5) / (COLLAPSE - 5), 0, 1));
        if (size < .02F) { return; }
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(ruins));
        stack.pushPose();
        stack.translate(ruins.x + momentum.x * age, ruins.y, ruins.z + momentum.z * age);
        stack.mulPose(Axis.YP.rotationDegrees(180 - ruinYaw));
        for (int i = 0; i < 16; i++) {
            int side = i < 8 ? -1 : 1;
            double x = (i & 1) - .5, y = (i >> 1 & 1) - .5, z = (i >> 2 & 1) - .5, apart = .5 * SIZE + .05 * age;
            float spin = age * (.09F + .03F * (i % 5)) * (i % 2 * 2 - 1);
            block(stack, buffers, world, y > 0 ? top : under, new Vec3(side * STANCE + x * apart, -SIZE * .5 + y * apart + momentum.y * age - .044 * age * age,
                    z * apart), tumble(spin, spin * .6F), size, light);
        }
        stack.popPose();
    }

    private static Quaternionf tumble(float turn, float roll) { return new Quaternionf().rotationYXZ(turn, roll, 0); }

    private void block(PoseStack stack, MultiBufferSource buffers, ClientLevel world, BlockState state, Vec3 at, Quaternionf turn, float size, int light) {
        var minecraft = Minecraft.getInstance();
        var renderer = minecraft.getBlockRenderer();
        // Grass keeps the shade it had where it was torn out.
        int tint = minecraft.getBlockColors().getColor(state, world, source, 0);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(turn);
        stack.scale(size, size, size);
        stack.translate(-.5, -.5, -.5);
        renderer.getModelRenderer().renderModel(stack.last(), buffers.getBuffer(ItemBlockRenderTypes.getRenderType(state, false)), state,
                renderer.getBlockModel(state), (tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }
}
