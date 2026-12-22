package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MagmaLash {
    public static final double REACH = 6.4;
    public static final int CRACK_TICKS = 7;
    public static final int STUN_TICKS = 50;
    static final int MAGMA_TICKS = 100;

    private MagmaLash() {}

    static void cast(Cast c) {
        c.focusVisual(c.eye.add(c.forward.scale(REACH)), c.forward);
        c.later(CRACK_TICKS, age -> {
            if (age + 1 == CRACK_TICKS && !c.player.isSpectator()) { crack(c); }
            return true;
        });
    }

    private static void crack(Cast c) {
        Vec3 origin = c.player.position().add(0, 1.1, 0);
        c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, origin, .9F, .72F);
        c.sound(SoundEvents.BLAZE_SHOOT, origin.add(c.forward.scale(3.8)), .77F, 1.32F);
        for (LivingEntity target : c.enemies(origin, REACH)) {
            if (!inArc(target.position().subtract(origin), c.forward) || !c.player.hasLineOfSight(target)
                    || !c.damage(target, 10)) { continue; }
            if (target.isAlive()) {
                c.ignite(target, 4);
                pull(c, target);
                SpellEffects.mark(target, SpellEffects.Mark.MAGMA_STUN, STUN_TICKS);
                ArcaneVisuals.magmaStun(target);
            }
            magmaCross(c, target);
        }
    }

    static boolean inArc(Vec3 offset, Vec3 forward) {
        return offset.lengthSqr() <= REACH * REACH && offset.normalize().dot(forward) > .4;
    }

    private static void pull(Cast c, LivingEntity target) {
        target.stopRiding();
        Vec3 start = target.position();
        Vec3 toward = c.player.position().subtract(start).multiply(1, 0, 1);
        target.move(MoverType.SELF, toward.normalize().scale(Math.min(.65, toward.length() * .35)));
        if (target instanceof ServerPlayer player && !start.equals(player.position())) {
            player.teleportTo(player.getX(), player.getY(), player.getZ());
        }
        c.move(target, Vec3.ZERO);
    }

    private static void magmaCross(Cast c, LivingEntity target) {
        Vec3 feet = target.position();
        BlockHitResult floor = c.level.clip(new ClipContext(feet.add(0, .12, 0), feet.add(0, -24, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        if (floor.getType() == HitResult.Type.MISS) { return; }
        BlockPos center = floor.getBlockPos();
        magmaAt(c, center);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            magmaAt(c, center.relative(direction));
        }
    }

    private static void magmaAt(Cast c, BlockPos position) {
        if (c.level.mayInteract(c.player, position)) {
            TerrainLeases.of(c.level).magmaGround(c.level, position, MAGMA_TICKS);
        }
    }
}
