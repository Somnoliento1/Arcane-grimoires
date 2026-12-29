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

/**
 * Vuelo Gravitacional: two blocks of the ground the caster stood on, one under each foot, that work like lifts.
 * They break out of the ground, push the caster up, take turns pushing while climbing, lean into every turn and
 * shake before they give way. Everything here is drawn by each client; the server only knows that the caster flies.
 */
final class LiftView {
    private static final int LIFTOFF = 7, WARNING = 50, COLLAPSE = 16;
    private static final double CLIMB = .36;
    /** Edge of a block, distance of each foot to the side and forward or back, in blocks. */
    private static final float SIZE = .47F, STANCE = .262F, STRIDE = .07F, CROUCH = .085F;
    private static final int VIOLET = 0xAE78ED, PALE = 0xE6D2FF;
    private static final Vec3 EAST = new Vec3(1, 0, 0), NORTH = new Vec3(0, 0, -1);

    private int start;
    private BlockState top = Blocks.STONE.defaultBlockState(), under = top;
    private BlockPos source = BlockPos.ZERO;
    private boolean torn, wasGrounded, summoned;
    private int airborne, brokenAt = -1;
    private float deploy, oldDeploy, beat, oldBeat, climb, oldClimb;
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
        return view.brokenAt >= 0 && tick - view.brokenAt > COLLAPSE ? null : view;
    }

    private void tick(AbstractClientPlayer player, boolean flying, ClientLevel world, int tick) {
        if (brokenAt >= 0) { return; }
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

        int left = remaining(tick);
        if (left <= WARNING && deploy > .5F && left % Math.max(4, left / 5) == 0) {
            dust(world, player.position().add(0, -SIZE, 0), 3, .1);
            sound(world, player.position(), top.getSoundType().getHitSound(), .5F, .55F + .3F * (1 - left / (float) WARNING));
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

    private float presence(float partial) { return brokenAt >= 0 ? 0 : ProceduralPlayerPose.inOutSine(Mth.lerp(partial, oldDeploy, deploy)); }

    /** How far one foot is above the middle, in blocks. While climbing the blocks take turns pushing. */
    private float push(int side, float partial) {
        float effort = Math.abs(Mth.lerp(partial, oldClimb, climb));
        return Mth.sin(Mth.lerp(partial, oldBeat, beat) + side * Mth.HALF_PI) * (.022F + .085F * effort);
    }

    private float shake(int side, int tick, float partial) {
        float doom = 1 - remaining(tick) / (float) WARNING;
        return doom <= 0 ? 0 : Mth.sin((tick + partial) * 2.9F + side * 1.7F) * .028F * doom;
    }

    /** Leans the caster and the blocks into the movement. The stack is at the feet, already turned to the body's yaw. */
    void lean(PoseStack stack, float yaw, float partial) {
        float presence = presence(partial);
        if (presence <= 0) { return; }
        var local = oldDrift.lerp(drift, partial).yRot((yaw - 180) * Mth.DEG_TO_RAD);
        stack.mulPose(Axis.XP.rotation(presence * Mth.clamp((float) local.z * .62F, -.34F, .34F)));
        stack.mulPose(Axis.ZP.rotation(presence * Mth.clamp((float) -local.x * .62F, -.34F, .34F)));
    }

    /** Lowers the hips a little, so that there is some knee left to stretch. */
    float crouch(float partial) { return presence(partial) * (CROUCH + .05F * Math.max(0, Mth.lerp(partial, oldClimb, climb))); }

    /** Plants each foot on its own block. */
    void stand(HumanoidModel<?> model, boolean armed, int tick, float partial) {
        float presence = presence(partial);
        if (presence <= 0) { return; }
        float climbing = Mth.lerp(partial, oldClimb, climb);
        foot(model.rightLeg, 1, presence, tick, partial);
        foot(model.leftLeg, -1, presence, tick, partial);
        // Falling lifts the arms, climbing presses them down.
        float open = presence * (.16F + .5F * Math.max(0, -climbing)), balance = push(1, partial) * 2.2F * presence;
        if (!armed) {
            model.rightArm.zRot += open + balance;
            model.leftArm.zRot -= open - balance;
        }
        model.head.xRot -= .1F * climbing * presence;
    }

    private void foot(ModelPart leg, int side, float presence, int tick, float partial) {
        float down = 24 - leg.y - 16 * (crouch(partial) / presence + push(side, partial) + shake(side, tick, partial));
        float out = 16 * STANCE - Math.abs(leg.x), back = side * STRIDE * 16 - leg.z;
        var limb = WeightPose.Limb.reach(6, 6, Mth.sqrt(down * down + out * out), back, 1);
        leg.xRot = Mth.lerp(presence, leg.xRot, limb.upper());
        leg.yRot = Mth.lerp(presence, leg.yRot, 0);
        leg.zRot = Mth.lerp(presence, leg.zRot, side * (float) Mth.atan2(out, down));
        BentLimb.of(leg).arcane$bend(limb.bend() * presence, 6);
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
        float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        int light = LevelRenderer.getLightColor(player.clientLevel, BlockPos.containing(feet.x, feet.y + .2, feet.z));
        stack.pushPose();
        stack.translate(feet.x, feet.y, feet.z);
        stack.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        ProceduralPlayerPose.cling(stack, surface, yaw);
        lean(stack, yaw, partial);
        var trail = oldDrift.lerp(drift, partial).yRot((yaw - 180) * Mth.DEG_TO_RAD);
        float effort = Math.abs(Mth.lerp(partial, oldClimb, climb)), time = Mth.lerp(partial, oldBeat, beat);
        for (int side = -1; side <= 1; side += 2) {
            float height = push(side, partial) + shake(side, tick, partial) - (summoned ? (1 - presence) * 1.6F : 0);
            double x = side * STANCE, z = side * STRIDE;
            block(stack, buffers, player.clientLevel, top, x, height - SIZE * .5, z, 0, 0, summoned ? SIZE * presence : SIZE, light);
            // Bits of the ground below that were torn out as well and hang on behind.
            for (int i = 0; i < 4; i++) {
                float size = .1F + .045F * ((i * 7 + side + 1) % 3), lag = 1.1F + i * .55F, turn = time * (.35F + .1F * i) * side + i * 1.9F;
                double drop = SIZE + .07 + i * .085;
                block(stack, buffers, player.clientLevel, under, x + Math.cos(turn) * (.13 - i * .015) - trail.x * lag * .5,
                        height - drop - Math.max(0, trail.y) * lag * .45, z + Math.sin(turn) * (.13 - i * .015) - trail.z * lag * .5,
                        turn, turn * .7F, size * presence, light);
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
            block(stack, buffers, world, y > 0 ? top : under, side * STANCE + x * apart, -SIZE * .5 + y * apart + momentum.y * age - .044 * age * age,
                    side * STRIDE + z * apart, spin, spin * .6F, size, light);
        }
        stack.popPose();
    }

    private void block(PoseStack stack, MultiBufferSource buffers, ClientLevel world, BlockState state, double x, double y, double z,
                       float turn, float roll, float size, int light) {
        var minecraft = Minecraft.getInstance();
        var renderer = minecraft.getBlockRenderer();
        // Grass keeps the shade it had where it was torn out.
        int tint = minecraft.getBlockColors().getColor(state, world, source, 0);
        stack.pushPose();
        stack.translate(x, y, z);
        if (turn != 0) { stack.mulPose(Axis.YP.rotation(turn)); }
        if (roll != 0) { stack.mulPose(Axis.XP.rotation(roll)); }
        stack.scale(size, size, size);
        stack.translate(-.5, -.5, -.5);
        renderer.getModelRenderer().renderModel(stack.last(), buffers.getBuffer(ItemBlockRenderTypes.getRenderType(state, false)), state,
                renderer.getBlockModel(state), (tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }
}
