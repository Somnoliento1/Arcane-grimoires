package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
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

    public static void orbit(Cast c) {
        Vec3 start = c.player.position();
        var rocks = new java.util.ArrayList<BlockParticleOption>();
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            Vec3 at = c.ground(start.add(Math.cos(a) * 2.9, 0, Math.sin(a) * 2.9));
            var pos = BlockPos.containing(at).below();
            var original = c.level.getBlockState(pos);
            MagicRuntime.slice(c.level, pos, 240);
            if (!original.isAir() && c.level.getBlockState(pos).isAir()) {
                rocks.add(new BlockParticleOption(ParticleTypes.BLOCK, original));
            }
        }
        while (rocks.size() < 6) { rocks.add(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OBSIDIAN.defaultBlockState())); }
        int[] left = {6};
        SpellEffects.ward(c.player, SpellEffects.Ward.PRESSURE_SHIELDS, 240, (source, amount) -> {
            if (source.getEntity() == null || left[0] < 1) { return true; }
            left[0]--;
            c.particles(rocks.get(left[0]), c.player.getEyePosition(), 24, 0.46, 0.12);
            return false;
        });
        c.later(240, age -> {
            if (left[0] <= 0) { return false; }
            Vec3 center = c.player.position().add(0, 1.0, 0);
            if (age % 3 == 0) {
                for (int i = 0; i < left[0]; i++) {
                    double a = i * Math.PI / 3 + age * 0.31;
                    Vec3 at = center.add(Math.cos(a) * 1.47, Math.sin(a * 2) * 0.35, Math.sin(a) * 1.47);
                    c.particles(rocks.get(i), at, 7, 0.13, 0.02);
                }
            }
            for (var projectile : c.projectiles(center, 2.05)) {
                if (left[0] == 0) { break; }
                left[0]--;
                c.particles(rocks.get(left[0]), projectile.position(), 22, 0.28, 0.075);
                projectile.discard();
            }
            return true;
        });
    }

    public static void inversion(Cast c) {
        Vec3 center = c.aimGround(24);
        var targets = c.enemies(center, 8.4);
        c.ring(center, 8, 33, 0);
        c.later(26, age -> {
            for (var target : targets) {
                if (target.level() != c.level || !c.enemy(target)) { continue; }
                if (age == 0) { c.move(target, new Vec3(0, 1.0, 0)); }
                if (age > 0 && age <= 17 && !target.verticalCollision) { c.move(target, new Vec3(0, 0.51, 0)); }
                if (age % 4 == 0) { c.trace(target.position(), target.getEyePosition(), 8); }
            }
            return true;
        });
    }

    public static void pressure(Cast c) {
        Vec3 center = c.aimGround(27);
        c.later(180, age -> {
            if (age % 5 == 0) {
                c.ring(center, 9, 31, age * 0.17F);
                c.ring(center.add(0, 2.5, 0), 7, 24, -age * 0.17F);
            }
            if (age % 10 == 0) {
                c.enemies(center, 9).forEach(hit -> {
                    c.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 23, 5);
                    MagicRuntime.pin(c.player, hit, 12);
                    c.magicDamage(hit, 4.5F);
                });
            }
            return true;
        });
    }

    public static void personal(Cast c) {
        c.later(360, age -> {
            Vec3 center = c.player.position().add(0, 0.83, 0);
            for (var entity : c.level.getEntities(c.player, new AABB(center, center).inflate(15),
                    entity -> entity instanceof ItemEntity || entity instanceof ExperienceOrb)) {
                Vec3 delta = center.subtract(entity.position());
                if (delta.lengthSqr() < 225) {
                    c.move(entity, delta.normalize().scale(Math.min(0.75, 0.07 + delta.length() * 0.12)));
                }
            }
            for (var projectile : c.projectiles(center, 4)) {
                Vec3 delta = center.subtract(projectile.position());
                Vec3 tangent = new Vec3(-delta.z, 0, delta.x).normalize();
                if (delta.lengthSqr() < 5.0) {
                    c.move(projectile, tangent.scale(0.81).add(delta.normalize().scale(-0.14)).add(0, 0.035, 0));
                } else {
                    c.move(projectile, tangent.scale(0.72).add(delta.normalize().scale(0.22)));
                }
            }
            if (age % 4 == 0) { c.ring(center, 1.11, 22, age * 0.31F); }
            return true;
        });
    }

    public static void planet(Cast c) {
        Vec3[] current = {c.eye.add(c.look.scale(0.7))};
        c.later(45, age -> {
            Vec3 from = current[0];
            if (age < 14) {
                c.ring(from, 0.43 + age * 0.043, 22, age * 0.24F);
                return true;
            }
            Vec3 destination = from.add(c.look.scale(1.45));
            Vec3 at = c.clip(from, destination);
            current[0] = at;
            c.ring(at, 1.05, 19, age * 0.31F);
            c.particles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OBSIDIAN.defaultBlockState()), at, 14, 0.41, 0.06);
            if (at.distanceToSqr(destination) > 0.01 || !c.hits(from, at, 0.84).isEmpty() || age == 44) {
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 1.48F, 0.62F);
                c.enemies(at, 5.6).forEach(hit -> {
                    c.magicDamage(hit, 26);
                    c.push(hit, hit.position().subtract(at).normalize().scale(1.35));
                });
                c.fx(at, 39);
                return false;
            }
            return true;
        });
    }

    public static void collapse(Cast c) {
        Vec3 ground = c.aimGround(33);
        c.focusVisual(ground);
        Vec3 core = ground.add(0, 8, 0);
        var caught = new java.util.HashSet<Integer>();
        c.later(126, age -> {
            if (age % 9 == 0) {
                c.particles(ParticleTypes.SQUID_INK, core, 8, .48, .033);
            }
            if (age < 88) {
                for (var target : c.enemies(ground, 24)) {
                    caught.add(target.getId());
                    Vec3 delta = core.subtract(target.position().add(0, 0.43, 0));
                    c.move(target, delta.normalize().scale(Math.min(delta.length() * 0.31, 1.24)));
                }
            } else if (age == 88) {
                caught.forEach(id -> {
                    if (c.level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity target && c.enemy(target)) {
                        c.move(target, new Vec3(0, -2.05, 0));
                    }
                });
            } else if (age == 111) {
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), ground, 2.0F, 0.53F);
                c.ring(ground, 12, 49, 0);
                caught.forEach(id -> {
                    if (c.level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity target && c.enemy(target)) {
                        c.magicDamage(target, 31);
                    }
                });
            }
            return true;
        });
    }
}
