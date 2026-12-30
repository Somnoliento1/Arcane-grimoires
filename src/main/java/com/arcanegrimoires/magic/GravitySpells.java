package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class GravitySpells {
    private GravitySpells() {}

    /** How long the blocks carry the caster, in ticks. */
    public static final int FLIGHT = 260;
    /** The longest that they may take to let the caster down, in ticks. */
    private static final int DESCENT = 1200;

    /** Two blocks tear out under the caster's feet. Taking off is up to the caster's own client, see LiftView. */
    public static void flight(Cast c) {
        SpellEffects.unmark(c.player, SpellEffects.Mark.GRAVITY_FALL);
        SpellEffects.mark(c.player, SpellEffects.Mark.GRAVITY, FLIGHT);
        GrimoireHolder.of(c.player).lifted = true;
        SpellEffects.grantFlight(c.player);
        ArcaneNetwork.tell(c.player, "message.arcane_grimoires.gravity.controls");
    }

    /** When the time is up the blocks stop flying, but they come down slowly with the caster on top. The caster's own client moves them, see LiftView.
     *  @return whether the way down has just started or ended */
    public static boolean land(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        var abilities = player.getAbilities();
        boolean aloft = player.isAlive() && !player.isSpectator() && !player.onGround() && !player.isInWater() && !player.isInLava()
                && !player.isPassenger() && !player.isFallFlying() && !SpellEffects.has(player, SpellEffects.Mark.ETHEREAL);
        boolean ended = data.lifted && !SpellEffects.has(player, SpellEffects.Mark.GRAVITY);
        if (ended) {
            data.lifted = false;
            if (aloft) {
                SpellEffects.mark(player, SpellEffects.Mark.GRAVITY_FALL, DESCENT);
                if (abilities.flying) {
                    abilities.flying = false;
                    player.onUpdateAbilities();
                }
            }
        }
        if (!SpellEffects.has(player, SpellEffects.Mark.GRAVITY_FALL)) { return ended; }
        if (aloft && !abilities.flying) {
            player.resetFallDistance();
            // The server also lets the player fall by itself between two packets. At full speed it would find the ground long before the caster does.
            player.setDeltaMovement(0, -player.getGravity(), 0);
            return ended;
        }
        SpellEffects.unmark(player, SpellEffects.Mark.GRAVITY_FALL);
        return true;
    }

    /** Blocks per tick at which the caster comes down, gentler the closer the ground is. */
    public static double descent(double height) { return Mth.clamp(.1 + .02 * height, .1, .42); }

    public static void surface(ServerPlayer player, int input) {
        if ((input & 0x3F) == 0 || !SpellEffects.has(player, SpellEffects.Mark.GRAVITY)
                || !SpellEffects.movementPulse(player, 4) || player.isPassenger()) { return; }
        var c = new Cast(player, Grimoires.get("sovereign_gravity"));
        Vec3 direction = Vec3.ZERO;
        if ((input & 1) != 0) { direction = direction.add(c.look); }
        if ((input & 2) != 0) { direction = direction.subtract(c.look); }
        if ((input & 4) != 0) { direction = direction.subtract(c.right); }
        if ((input & 8) != 0) { direction = direction.add(c.right); }
        if ((input & 16) != 0) { direction = direction.add(0, 1, 0); }
        if ((input & 32) != 0) { direction = direction.add(0, -1, 0); }

        Vec3 support = null;
        for (Direction side : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            Vec3 check = Vec3.atLowerCornerOf(side.getNormal());
            if (!c.level.noBlockCollision(player, player.getBoundingBox().move(check.scale(0.35)))) {
                support = check;
                break;
            }
        }
        if (support == null) { return; }
        if (support.y == 0 && Math.abs(direction.y) < 0.2 && direction.dot(support) > 0.56) {
            direction = direction.add(0, 0.75, 0);
        }
        Vec3 step = direction.subtract(support.scale(direction.dot(support))).normalize().scale(0.53);
        Vec3 next = player.position().add(step);
        if (step.lengthSqr() > 0.001 && c.canPlace(player, next)) {
            if (player.getAbilities().mayfly && !player.getAbilities().flying) {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            }
            player.connection.teleport(next.x, next.y, next.z, player.getYRot(), player.getXRot(),
                    java.util.Set.of(net.minecraft.world.entity.RelativeMovement.X_ROT, net.minecraft.world.entity.RelativeMovement.Y_ROT));
            player.resetFallDistance();
        }
    }
}
