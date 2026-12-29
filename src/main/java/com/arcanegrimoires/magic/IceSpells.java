package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals.DropForm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class IceSpells {
    private IceSpells() {}

    public static void bridge(Cast c) {
        c.later(180, age -> {
            Vec3 feet = c.player.position();
            Vec3 ahead = feet.add(Vec3.directionFromRotation(0, c.player.getYRot()).scale(0.66));
            MagicRuntime.frost(c.level, BlockPos.containing(feet.add(0, -0.18, 0)), 85);
            MagicRuntime.frost(c.level, BlockPos.containing(ahead.add(0, -0.18, 0)), 85);
            if (age % 5 == 0) { c.fx(ahead, 6); }
            if (c.player.fallDistance > 1.2) { c.player.resetFallDistance(); }
            return true;
        });
    }

    public static void mirror(Cast c) {
        SpellEffects.ward(c.player, SpellEffects.Ward.ICE_MIRROR, 150, (source, amount) -> {
            if (source.getEntity() == null) { return true; }
            Vec3 ray = source.getEntity().position().subtract(c.player.position()).normalize();
            if (ray.dot(Vec3.directionFromRotation(0, c.player.getYRot())) < 0.27) { return true; }
            if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
                SpellMotion.reflect(c, projectile, projectile.getDeltaMovement().scale(-1), 1.35);
            } else if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity enemy && c.enemy(enemy)) {
                c.later(1, age -> {
                    chill(c, enemy, 48, true);
                    if (source.getDirectEntity() != enemy) { c.magicDamage(enemy, amount); }
                    return false;
                });
            }
            c.sound(SoundEvents.GLASS_HIT, c.player.position(), 0.9F, 1.48F);
            return false;
        });
        c.later(150, age -> {
            if (age % 6 == 0) {
                Vec3 side = Vec3.directionFromRotation(0, c.player.getYRot() + 90);
                Vec3 center = c.player.getEyePosition().add(Vec3.directionFromRotation(0, c.player.getYRot()).scale(0.93)).add(0, -0.4, 0);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3, b = (i + 1) * Math.PI / 3;
                    c.trace(center.add(side.scale(Math.cos(a))).add(0, Math.sin(a), 0),
                            center.add(side.scale(Math.cos(b))).add(0, Math.sin(b), 0), 5);
                }
            }
            return true;
        });
    }

    static void chill(Cast c, net.minecraft.world.entity.LivingEntity hit, int ticks, boolean freeze) {
        hit.setTicksFrozen(Math.max(hit.getTicksFrozen(), 140));
        c.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, ticks, freeze ? 6 : 2);
        if (freeze) { SpellEffects.mark(hit, SpellEffects.Mark.FROZEN, ticks); }
        ElementalCombos.touch(c, hit);
    }

    public static void nova(Cast c) {
        Vec3 center = c.player.position();
        c.enemies(center, 9).forEach(hit -> chill(c, hit, 80, true));
        c.later(21, age -> {
            c.ring(center.add(0, 0.1, 0), 0.44 + age * 0.43, 32, age * 0.04F);
            return true;
        });
        c.sound(SoundEvents.GLASS_BREAK, center, 1.04F, 0.73F);
    }

    public static void blizzard(Cast c) {
        Vec3 center = c.aimGround(29);
        c.later(180, age -> {
            if (age % 4 == 0) {
                c.particles(ParticleTypes.SNOWFLAKE, center.add(0, 2.6, 0), 70, 3.7, 0.16);
                c.ring(center.add(0, 0.18, 0), 9.5, 25, age * 0.12F);
            }
            if (age % 16 == 0) {
                c.enemies(center, 10).forEach(hit -> {
                    c.magicDamage(hit, 4);
                    c.effect(hit, MobEffects.BLINDNESS, 29, 0);
                    chill(c, hit, 35, false);
                });
            }
            return true;
        });
    }

    public static void crown(Cast c) {
        c.later(300, age -> {
            Vec3 center = c.player.position().add(0, 0.9, 0);
            c.projectiles(center, 6).forEach(projectile -> {
                SpellEffects.mark(projectile, SpellEffects.Mark.FROZEN, 11);
                c.fx(projectile.position(), 2);
            });
            if (age % 5 == 0) { c.ring(center.add(0, 1.25, 0), 0.65, 16, age * 0.13F); }
            return true;
        });
    }

    public static void sarcophagus(Cast c) {
        var target = c.requireTarget(25);
        if (target == null) { return; }
        Vec3 center = target.position();
        c.focusVisual(target.getBoundingBox().getCenter());
        BlockPos base = target.blockPosition();
        var walls = new java.util.ArrayList<BlockPos>();
        chill(c, target, 120, false);
        SpellEffects.mark(target, SpellEffects.Mark.FROZEN, 3);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int y = 0; y <= 3; y++) {
                    if (dx == 0 && dz == 0 && y < 3) { continue; }
                    var pos = base.offset(dx, y, dz);
                    MagicRuntime.temporaryBlock(c.level, pos, Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), 120);
                    if (c.level.getBlockState(pos).is(Blocks.LIGHT_BLUE_STAINED_GLASS)) { walls.add(pos); }
                }
            }
        }
        c.later(120, age -> {
            if (age % 6 == 0) { c.ring(center.add(0, 0.2, 0), 1.63, 22, age * 0.11F); }
            if (!target.isAlive() || age == 119 || walls.stream().anyMatch(pos -> !c.level.getBlockState(pos).is(Blocks.LIGHT_BLUE_STAINED_GLASS))) {
                c.enemies(center, 5.4).forEach(hit -> {
                    c.magicDamage(hit, 17);
                    chill(c, hit, 51, false);
                });
                c.particles(ParticleTypes.SNOWFLAKE, center.add(0, 1.3, 0), 95, 1.0, 0.13);
                c.sound(SoundEvents.GLASS_BREAK, center, 1.35F, 0.58F);
                return false;
            }
            SpellEffects.mark(target, SpellEffects.Mark.FROZEN, 3);
            return true;
        });
    }

    public static void iceAge(Cast c) {
        Vec3 center = c.aimGround(25);
        c.focusVisual(center);
        c.later(170, age -> {
            if (age % 10 == 0) {
                c.enemies(center, 25).forEach(hit -> chill(c, hit, 15, true));
                c.ring(center.add(0, 5.0, 0), 22.5, 42, age * 0.04F);
            }
            if (age < 110 && age % 8 == 0) {
                double angle = age * 0.79;
                double radius = 3 + (age % 47) * 0.44;
                Vec3 point = c.ground(center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
                c.fall(DropForm.GLACIER, point, new Vec3(0, 13, 0), 0, 15, () -> {
                    c.enemies(point, 4.7).forEach(hit -> c.magicDamage(hit, 13));
                    c.particles(ParticleTypes.SNOWFLAKE, point, 50, 1.5, 0.13);
                });
            }
            return true;
        });
    }
}
