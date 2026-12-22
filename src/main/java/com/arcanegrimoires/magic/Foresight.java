package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class Foresight implements SpellEffects.DamageGuard {
    public static final int CHARGES = 4;
    public static final int DURATION = 240;
    public static final int NOTICE_TICKS = 13;
    private static final double COUNTER_RANGE = 24;
    private static final double[] DEPTHS = {1.8, 2.5, 3.2};
    private static final double[] SIDES = {0, .85, -.85, 1.6, -1.6};
    private static final double[] HEIGHTS = {0, 1, -1, 2, -2};

    private final Cast cast;
    private int charges = CHARGES;

    private Foresight(Cast cast) { this.cast = cast; }

    static void cast(Cast cast) {
        SpellEffects.ward(cast.player, SpellEffects.Ward.FORESIGHT, DURATION, new Foresight(cast));
        ArcaneVisuals.foresight(cast.player, CHARGES, null);
        cast.sound(SoundEvents.COPPER_BULB_TURN_ON, cast.player.position(), .54F, 1.35F);
    }

    static int charges(SpellEffects.DamageGuard guard) {
        return guard instanceof Foresight foresight ? foresight.charges : 0;
    }

    @Override
    public boolean allow(DamageSource source, float amount) {
        if (amount <= 0 || charges <= 0) { return true; }
        ServerPlayer player = cast.player;
        Vec3 origin = player.position();
        Vec3 spent = groupPosition(origin, player.getYRot(), player.getBbHeight(), --charges);
        ArcaneVisuals.foresight(player, charges, spent);
        if (charges == 0) { SpellEffects.clearWard(player, SpellEffects.Ward.FORESIGHT); }
        cast.sound(SoundEvents.AMETHYST_BLOCK_CHIME, origin, .74F, 1.43F);
        if (source.getEntity() instanceof LivingEntity attacker && attacker != player && attacker.isAlive()
                && attacker.level() == cast.level && player.distanceToSqr(attacker) <= COUNTER_RANGE * COUNTER_RANGE) {
            SpellEffects.mark(player, SpellEffects.Mark.FORESIGHT_GRACE, 8);
            counter(attacker);
            if (attacker instanceof ServerPlayer other) {
                ArcaneVisuals.foresightNotice(other);
                other.playNotifySound(SoundEvents.CHAIN_HIT, SoundSource.PLAYERS, .64F, 1.24F);
                other.playNotifySound(SoundEvents.COPPER_BULB_TURN_ON, SoundSource.PLAYERS, .42F, 1.72F);
            }
        }
        return false;
    }

    private void counter(LivingEntity attacker) {
        var player = cast.player;
        boolean airborne = !attacker.onGround();
        Vec3 destination = findLanding(attacker, airborne);
        if (destination == null) { return; }

        Vec3 look = attacker.getEyePosition().subtract(destination.add(0, player.getEyeHeight(Pose.STANDING), 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
        player.stopRiding();
        player.connection.teleport(destination.x, destination.y, destination.z, yaw, pitch);
        cast.move(player, Vec3.ZERO);
        player.resetFallDistance();
        if (airborne) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 50, 0));
            SpellEffects.mark(player, SpellEffects.Mark.FORESIGHT_FALL, 80);
        }
    }

    private Vec3 findLanding(LivingEntity attacker, boolean airborne) {
        Vec3 forward = Vec3.directionFromRotation(0, attacker.getYRot());
        Vec3 sideways = new Vec3(forward.z, 0, -forward.x);
        for (double height : HEIGHTS) {
            for (double depth : DEPTHS) {
                Vec3 behind = attacker.position().subtract(forward.scale(depth)).add(0, height, 0);
                for (double side : SIDES) {
                    Vec3 at = behind.add(sideways.scale(side));
                    if (!airborne) {
                        var ground = cast.level.clip(new ClipContext(at.add(0, .62, 0), at.add(0, -.66, 0),
                                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.player));
                        if (ground.getType() == HitResult.Type.MISS || dangerous(cast.level.getBlockState(ground.getBlockPos()))) { continue; }
                        at = ground.getLocation();
                    }
                    if (safe(at)) { return at; }
                }
            }
        }
        return null;
    }

    private boolean safe(Vec3 at) {
        if (!cast.canPlace(cast.player, at)) { return false; }
        var bounds = cast.player.getDimensions(Pose.STANDING).makeBoundingBox(at);
        return cast.level.getWorldBorder().isWithinBounds(bounds) && cast.level.noCollision(cast.player, bounds)
                && !cast.level.containsAnyLiquid(bounds)
                && cast.level.getBlockStates(bounds).noneMatch(Foresight::dangerous);
    }

    private static boolean dangerous(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(Blocks.CACTUS) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.WITHER_ROSE) || CampfireBlock.isLitCampfire(state);
    }

    public static Vec3 groupPosition(Vec3 feet, float yaw, float height, int group) {
        if (group == 0) { return feet.add(0, height + .84, 0); }
        return feet.add(Vec3.directionFromRotation(0, yaw + group * 90).scale(1.58)).add(0, 1.22, 0);
    }
}
