package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class SpatialSpells {
    private SpatialSpells() {}

    public static void portals(Cast c) {
        Vec3 entry = c.player.position().add(c.forward.scale(2.2));
        Vec3 exit = c.ground(c.aim(41).subtract(c.forward.scale(1.25)));
        if (entry.distanceToSqr(exit) < 16 || !c.canPlace(c.player, entry) || !c.canPlace(c.player, exit)
                || !c.canPlace(c.player, exit.add(c.forward.scale(1.05)))) {
            c.fail("Necesitás dos ubicaciones libres y separadas para los portales.");
            return;
        }
        SpatialPortals.open(c, entry.add(0, 0.95, 0), exit.add(0, 0.95, 0));
        c.focusVisual(exit);
        c.sound(SoundEvents.PORTAL_TRIGGER, entry, 0.75F, 1.38F);
    }

    public static void deflect(Cast c) {
        c.later(125, age -> {
            Vec3 forward = Vec3.directionFromRotation(0, c.player.getYRot());
            Vec3 entry = c.player.getEyePosition().add(forward.scale(1.05)).add(0, -0.32, 0);
            if (age % 4 == 0) { SpatialPortals.outline(c, entry, forward, 0.86); }
            c.projectiles(entry, 1.36).forEach(projectile -> {
                var enemy = projectile.getOwner() instanceof LivingEntity owner && c.enemy(owner) ? owner
                        : c.enemies(entry, 21).stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(entry))).orElse(null);
                if (enemy == null) {
                    SpellMotion.reflect(c, projectile, projectile.getDeltaMovement().scale(-1), 1.5);
                    return;
                }
                Vec3 behind = enemy.getEyePosition().subtract(Vec3.directionFromRotation(0, enemy.getYRot()).scale(2.3));
                if (c.canPlace(projectile, behind)) { SpellMotion.teleport(projectile, behind); }
                SpellMotion.reflect(c, projectile, enemy.getEyePosition().subtract(projectile.position()), 1.55);
                c.fx(behind, 15);
            });
            return true;
        });
    }

    public static void zeroGravity(Cast c) {
        Vec3 center = c.ground(c.aim(26));
        for (var enemy : c.enemies(center, 8.7)) {
            Vec3 offset = enemy.position().subtract(center);
            if (Math.abs(offset.x) <= 5 && Math.abs(offset.z) <= 5 && Math.abs(offset.y) <= 5) {
                SpellMotion.lock(c, enemy, 120, 2.9);
            }
        }
        c.later(120, age -> {
            if (age % 5 == 0) {
                for (int x : new int[]{-5, 5}) {
                    for (int z : new int[]{-5, 5}) {
                        Vec3 corner = center.add(x, 0, z);
                        c.trace(corner, corner.add(0, 6, 0), 13);
                        c.trace(corner.add(0, 6, 0), corner.add(x == -5 ? 10 : -10, 6, 0), 11);
                    }
                }
            }
            return true;
        });
    }

    public static void exile(Cast c) {
        var hit = c.requireTarget(27);
        if (hit == null) { return; }
        if (SpellEffects.has(hit, SpellEffects.Mark.FROZEN)) { c.fail("El objetivo ya está suspendido."); return; }
        boolean invisible = hit.isInvisible();
        Vec3 at = hit.position();
        hit.setInvisible(true);
        SpellEffects.mark(hit, SpellEffects.Mark.FROZEN, 80);
        SpellEffects.ward(hit, SpellEffects.Ward.IMMUNE, 80, (source, damage) -> false);
        c.fx(hit.getEyePosition(), 30);
        MagicRuntime.schedule(c.player, 80, age -> {
            if (age % 7 == 0) { c.ring(at.add(0, 0.95, 0), 0.3 + (80 - age) / 90.0, 11, -age * 0.22F); }
            return true;
        }, () -> {
            SpellEffects.clearWard(hit, SpellEffects.Ward.IMMUNE);
            if (!hit.isRemoved()) {
                hit.setInvisible(invisible);
                if (hit.level() == c.level && c.player.isAlive() && !c.player.hasDisconnected()) {
                    c.fx(hit.getEyePosition(), 40);
                    c.magicDamage(hit, 24);
                }
            }
        });
    }

    public static void ethereal(Cast c) {
        SpellEffects.mark(c.player, SpellEffects.Mark.ETHEREAL, 240);
        SpellEffects.grantFlight(c.player);
        c.effect(c.player, MobEffects.INVISIBILITY, 240, 0);
        c.later(240, age -> {
            if (age % 4 == 0) {
                c.particles(ParticleTypes.END_ROD, c.player.getEyePosition().add(0, -0.6, 0), 5, 0.33, 0.016);
                c.fx(c.player.position(), 4);
            }
            return true;
        });
    }

    public static void tryPhase(ServerPlayer player) {
        if (!SpellEffects.has(player, SpellEffects.Mark.ETHEREAL) || !SpellEffects.movementPulse(player, 5)) { return; }
        var c = new Cast(player, Grimoires.get("stellar_void"));
        Vec3 from = player.getEyePosition();
        Vec3 wall = c.clip(from, from.add(c.forward.scale(1.16)));
        if (wall.distanceToSqr(from) >= 1.15 * 1.15) { return; }
        Vec3 start = wall.add(c.forward.scale(0.03));
        double thickness = 0;
        for (double d = 0; d <= 3.04; d += 0.125) {
            Vec3 sample = start.add(c.forward.scale(d));
            BlockPos pos = BlockPos.containing(sample);
            if (!c.level.hasChunkAt(pos)) { return; }
            var shape = c.level.getBlockState(pos).getCollisionShape(c.level, pos);
            Vec3 local = sample.subtract(pos.getX(), pos.getY(), pos.getZ());
            if (shape.toAabbs().stream().noneMatch(box -> box.contains(local))) { break; }
            thickness = d + 0.125;
        }
        if (thickness <= 0 || thickness > 3.04) { return; }
        Vec3 feet = player.position().add(c.forward.scale(from.distanceTo(wall) + thickness + 0.38));
        Vec3 exitEye = feet.add(0, player.getEyeHeight(), 0);
        if (c.clip(start.add(c.forward.scale(thickness + 0.045)), exitEye).distanceToSqr(exitEye) <= 0.001 && c.blink(feet)) {
            c.trace(from, exitEye, 14);
            c.sound(SoundEvents.ENDERMAN_TELEPORT, feet, 0.45F, 1.55F);
        }
    }

    public static void eclipseBlink(ServerPlayer player) {
        if (!SpellEffects.has(player, SpellEffects.Mark.ECLIPSE) || !SpellEffects.movementPulse(player, 6)) { return; }
        var c = new Cast(player, Grimoires.get("shadow_eclipse"));
        Vec3 end = c.ground(c.aim(17).subtract(c.forward.scale(0.55)));
        if (end.distanceToSqr(player.position()) > 1 && c.blink(end)) { c.trace(c.eye, end.add(0, 1.2, 0), 18); }
    }

    public static void singularity(Cast c) {
        Vec3 center = c.ground(c.aim(31)).add(0, 1.2, 0);
        c.focusVisual(center);
        c.later(115, age -> {
            c.enemies(center, 15).forEach(hit -> {
                Vec3 delta = center.subtract(hit.position().add(0, 0.67, 0));
                c.move(hit, delta.normalize().scale(Math.min(delta.length() * 0.31, 0.82)));
                if (age % 20 == 19 && delta.lengthSqr() < 9) { c.magicDamage(hit, Math.min(90, hit.getMaxHealth() * 0.11F)); }
            });
            return true;
        });
    }

    public static void bigBang(Cast c) {
        Vec3 center = c.ground(c.aim(37));
        ArcaneNetwork.flash(c.player, 15, 0x8886B4);
        c.later(65, age -> {
            if (age % 4 == 0) {
                for (int i = 0; i < 9; i++) {
                    double phi = i * 2.399963 + age * 0.14;
                    Vec3 endpoint = center.add(Math.cos(phi) * 25, 5.5 + i * 0.82, Math.sin(phi) * 25);
                    c.trace(endpoint, center.add(0, 0.8, 0), 15);
                }
            }
            if (age == 21) {
                c.enemies(center, 25).forEach(hit -> { c.magicDamage(hit, 44); c.fx(hit.getEyePosition(), 20); });
                c.sound(SoundEvents.END_PORTAL_SPAWN, center, 2, 0.56F);
            }
            return true;
        });
    }
}
