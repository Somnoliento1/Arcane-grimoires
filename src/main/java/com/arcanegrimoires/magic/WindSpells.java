package com.arcanegrimoires.magic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;
import java.util.Set;

public final class WindSpells {
    private WindSpells() {}

    public static void blade(Cast c) {
        c.projectile(c.eye.add(c.look.scale(0.35)), c.look, 2.4, 30, 0.54, false,
                hit -> { c.damage(hit, 7); c.push(hit, c.look.scale(0.36)); }, p -> c.arc(p, 0, 0.8));
        c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, c.eye, 0.8F, 1.28F);
    }

    public static void step(Cast c) {
        c.buff(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0));
        MagicRuntime.grantWindJump(c.player, 160);
        c.ring(c.player.position().add(0, 0.12, 0), 0.85, 32, 0);
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), c.player.position(), 0.66F, 1.4F);
    }

    private static void reflect(Cast c, Projectile projectile, Vec3 center) {
        Vec3 away = projectile.position().subtract(center).normalize();
        SpellMotion.reflect(c, projectile, away.add(0, .05, 0), 1.35);
        c.fx(projectile.position(), 9);
    }

    public static void repulse(Cast c) {
        Vec3 origin = c.player.position().add(0, 0.9, 0);
        c.enemies(origin, 7).forEach(hit ->
                c.move(hit, hit.position().subtract(origin).normalize().scale(2.15).add(0, 0.47, 0)));
        c.projectiles(origin, 7).forEach(projectile -> reflect(c, projectile, origin));
        c.later(12, age -> {
            double radius = 0.55 + age * 0.54;
            c.ring(origin, radius, 28, age * 0.2F);
            c.ring(origin.add(0, radius * 0.46, 0), radius * 0.88, 22, age * 0.2F);
            return true;
        });
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), origin, 1, 0.79F);
    }

    public static void cyclone(Cast c) {
        vortex(c, c.ground(c.aim(21)), 5.5, 80, false);
    }

    private static void vortex(Cast c, Vec3 center, double size, int duration, boolean tempest) {
        Set<Integer> caught = new HashSet<>();
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), center, 1.1F, 0.58F);
        c.later(duration, age -> {
            for (var hit : c.enemies(center.add(0, 3, 0), size + 4)) {
                Vec3 delta = center.subtract(hit.position());
                if (delta.horizontalDistanceSqr() >= size * size || delta.y > 1.2) {
                    continue;
                }
                caught.add(hit.getId());
                Vec3 pull = new Vec3(delta.x, 0, delta.z).normalize();
                Vec3 orbit = new Vec3(-pull.z, 0, pull.x);
                double lift = delta.y > -4.8 ? 0.23 : -0.06;
                c.move(hit, age >= duration - 2 && tempest ? new Vec3(0, 1.75, 0)
                        : pull.scale(tempest ? 0.64 : 0.27).add(orbit.scale(0.46)).add(0, lift, 0));
                if (tempest && age % 18 == 0) {
                    c.damage(hit, 8);
                }
            }
            if (age % 3 == 0) {
                for (int h = 0; h < (tempest ? 14 : 8); h++) {
                    double radius = 0.38 + h * (tempest ? 0.48 : 0.28);
                    c.ring(center.add(0, h * 0.61, 0), radius, 10, age * 0.26F + h * 0.47F);
                }
            }
            if (tempest && age == duration - 1) {
                caught.forEach(id -> {
                    if (c.level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity entity && c.enemy(entity)) {
                        c.move(entity, entity.getDeltaMovement().add(0, 1.55, 0));
                    }
                });
            }
            return true;
        });
    }

    public static void barrage(Cast c) {
        c.later(20, age -> {
            double angle = (age % 5 - 2) * 0.14;
            double height = (age / 5 - 1.5) * 0.08;
            Vec3 direction = c.look.add(c.right.scale(angle)).add(0, height, 0);
            c.projectile(c.eye, direction, 2.0, 25, 0.24, false, hit -> c.damage(hit, 5), p -> c.arc(p, 0, 0.42));
            if (age % 5 == 0) {
                c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, c.eye, 0.54F, 1.4F);
            }
            return true;
        });
    }

    public static void armor(Cast c) {
        MagicRuntime.pressureArmor(c.player, 300);
        c.buff(new MobEffectInstance(MobEffects.DIG_SPEED, 300, 1));
        c.later(300, age -> {
            if (age % 4 == 0) {
                for (int i = 0; i < 3; i++) {
                    c.ring(c.player.position().add(0, 0.55 + i * 0.47, 0), 0.85, 17, age * 0.26F + i * 0.75F);
                }
            }
            return true;
        });
    }

    public static void lance(Cast c) {
        Set<Integer> struck = new HashSet<>();
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), c.player.position(), 1.10F, 0.86F);
        c.later(16, age -> {
            c.move(c.player, c.look.scale(1.85).add(0, 0.03, 0));
            c.player.resetFallDistance();
            Vec3 pos = c.player.position().add(0, 0.9, 0);
            for (int i = 0; i < 6; i++) {
                Vec3 point = pos.add(c.look.scale(i * 0.30));
                c.ring(point, 1.17 - i * 0.12, 8, age * 0.49F);
            }
            c.enemies(pos, 2.4).forEach(hit -> {
                if (struck.add(hit.getId())) {
                    c.damage(hit, 18);
                    c.push(hit, c.look.scale(0.6));
                }
            });
            if (c.player.horizontalCollision) {
                c.move(c.player, Vec3.ZERO);
                return false;
            }
            return true;
        });
    }

    public static void tempest(Cast c) {
        Vec3 center = c.ground(c.aim(30));
        c.particles(ParticleTypes.LARGE_SMOKE, center.add(0, 13, 0), 120, 7.25, 0.04);
        vortex(c, center, 16, 120, true);
    }
}
