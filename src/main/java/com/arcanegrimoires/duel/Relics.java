package com.arcanegrimoires.duel;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the relics need from the player who holds them. */
final class Relics {
    private Relics() {}

    private static Vec3 sight(ServerPlayer player, double reach) {
        Vec3 eye = player.getEyePosition();
        return player.serverLevel().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
    }

    static LivingEntity aimed(ServerPlayer player, DuelMagic magic, double reach) {
        Vec3 eye = player.getEyePosition(), end = sight(player, reach);
        var hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end, new AABB(eye, end).inflate(1.5),
                entity -> entity instanceof LivingEntity living && magic.isFoe(living), .4F);
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    static Vec3 aimedFloor(ServerPlayer player, DuelMagic magic, double reach) { return magic.ground(sight(player, reach)); }

    /** Crosses the way it has just cut. */
    static void dash(DuelMagic magic, ServerPlayer player, Vec3 aim, double length) {
        Vec3 from = player.position();
        magic.line(from, from.add(aim.scale(length)), 1.1, 2, 18);
        player.setDeltaMovement(aim.scale(2.3).add(0, .22, 0));
        player.hurtMarked = true;
        player.resetFallDistance();
        com.arcanegrimoires.magic.SpellEffects.mark(player, com.arcanegrimoires.magic.SpellEffects.Mark.LANCE_FALL, 50);
    }

    /** Takes this long off every recharge of both grimoires. */
    static void hasten(ServerPlayer player, int ticks) {
        int[] cooldowns = GrimoireHolder.of(player).cooldowns;
        for (int i = 0; i < cooldowns.length; i++) { cooldowns[i] = Math.max(0, cooldowns[i] - ticks); }
        ArcaneNetwork.send(player);
    }
}
