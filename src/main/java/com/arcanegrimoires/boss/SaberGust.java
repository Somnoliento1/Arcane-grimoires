package com.arcanegrimoires.boss;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** The Hammer of the Wind King: all the wind of the sword in one straight gust, that throws back whoever it finds and stops at the first wall. */
public final class SaberGust {
    public static final double LENGTH = 18, RADIUS = 1.6, SPEED = 2.6;
    private static final double PUSH = 1.9, LIFT = .48;

    private final SaberBossEntity saber;
    private final Vec3 from, axis;
    private final double length;
    private final Set<UUID> thrown = new HashSet<>();
    private double gone;

    SaberGust(ServerLevel level, SaberBossEntity saber, Vec3 from, Vec3 axis) {
        this.saber = saber;
        this.from = from;
        this.axis = axis;
        length = from.distanceTo(level.clip(new ClipContext(from, from.add(axis.scale(LENGTH)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, saber)).getLocation());
        ArcaneVisuals.saber(saber, ArcaneVisuals.SaberEffect.GUST, from, axis, length);
    }

    /** @return whether it still blows */
    boolean tick(ServerLevel level) {
        Vec3 back = from.add(axis.scale(gone));
        gone = Math.min(length, gone + SPEED);
        Vec3 front = from.add(axis.scale(gone));
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, new AABB(back, front).inflate(RADIUS + 1), saber::eligible)) {
            AABB body = player.getBoundingBox().inflate(RADIUS - .3);
            if (!body.contains(back) && !body.contains(front) && body.clip(back, front).isEmpty() || !saber.hasLineOfSight(player)
                    || !thrown.add(player.getUUID())) continue;
            boolean hurt = saber.strike(player, SaberBossEntity.DAMAGE, 0);
            // Behind a shield it only drags.
            if (hurt || player.isBlocking()) {
                // Upwards it only throws off a ledge, so that the fall is not worse than the blow.
                double push = hurt ? PUSH : PUSH * .5, flat = axis.horizontalDistance(), out = push * Math.max(.6, flat) / Math.max(.01, flat);
                player.setDeltaMovement(axis.x * out, Math.min(axis.y * push, .1) + (hurt ? LIFT : .1), axis.z * out);
                player.hurtMarked = true;
            }
        }
        var ground = level.getBlockState(BlockPos.containing(front.x, saber.getY() - .4, front.z));
        if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), front.x, saber.getY() + .15, front.z, 14, 1, .1, 1, .25);
        level.sendParticles(ParticleTypes.CLOUD, front.x, saber.getY() + .3, front.z, 5, .9, .15, .9, .06);
        return gone < length;
    }
}
