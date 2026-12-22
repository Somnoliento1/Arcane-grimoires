package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.net.ArcaneNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

public final class ShadowSpells {
    private ShadowSpells() {}

    public static void fusion(Cast c) {
        SpellEffects.ward(c.player, SpellEffects.Ward.IMMUNE, 60, (source, damage) -> false);
        c.effect(c.player, MobEffects.INVISIBILITY, 60, 0);
        c.effect(c.player, MobEffects.MOVEMENT_SPEED, 60, 3);
        SpellEffects.conceal(c, 60);
        c.later(60, age -> {
            if (age % 2 == 0) { c.particles(ParticleTypes.SQUID_INK, c.player.position().add(0, 0.11, 0), 8, 0.35, 0.025); }
            return true;
        });
    }

    public static void mantle(Cast c) {
        SpellEffects.ward(c.player, SpellEffects.Ward.NIGHT_MANTLE, 240, (source, damage) -> {
            SpellEffects.clearWard(c.player, SpellEffects.Ward.NIGHT_MANTLE);
            SpellEffects.refundMana(c.player, Math.max(1, Math.round(damage * 2.5F)));
            c.fx(c.player.position().add(0, 0.9, 0), 28);
            c.sound(SoundEvents.ENDERMAN_TELEPORT, c.player.position(), 0.7F, 0.62F);
            return false;
        });
    }

    public static void chains(Cast c) {
        Vec3 center = c.ground(c.aim(23));
        var targets = c.enemies(center, 6);
        targets.forEach(hit -> MagicRuntime.pin(c.player, hit, 95));
        c.later(95, age -> {
            if (age % 5 == 0) {
                targets.stream().filter(hit -> hit.level() == c.level && c.enemy(hit)).forEach(hit -> {
                    Vec3 base = hit.position().add(0.48, 0.05, 0.44);
                    c.trace(base, hit.getEyePosition().add(0, -0.35, 0), 10);
                    c.trace(base.add(-0.95, 0, -0.9), hit.getEyePosition().add(0, -0.40, 0), 10);
                });
            }
            return true;
        });
    }

    public static void blackHole(Cast c) {
        Vec3 center = c.ground(c.aim(27)).add(0, 1.15, 0);
        c.focusVisual(center);
        c.later(83, age -> {
            if (age % 7 == 0) {
                c.particles(ParticleTypes.SQUID_INK, center, 6, 0.24, 0.009);
            }
            for (var hit : c.enemies(center, 9)) {
                if (age == 82) {
                    c.magicDamage(hit, 18);
                    c.push(hit, hit.position().subtract(center).normalize().scale(1.23));
                } else {
                    Vec3 delta = center.subtract(hit.position().add(0, 0.3, 0));
                    c.move(hit, delta.normalize().scale(Math.min(delta.length() * 0.3, 0.57)));
                }
            }
            if (age == 82) { c.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1.27F, 0.55F); }
            return true;
        });
    }

    public static void clone(Cast c) {
        var echo = ArcaneEntities.SHADOW.create(c.level);
        if (echo == null) { c.fail("No se pudo invocar el eco."); return; }
        Vec3 at = c.ground(c.player.position().add(c.right.scale(1.35)));
        echo.moveTo(at);
        if (!c.canPlace(echo, at)) { c.fail("No hay espacio para el clon."); return; }
        echo.setCaster(c.player);
        if (!c.level.addFreshEntity(echo)) { c.fail("No se pudo invocar el eco."); return; }
        c.fx(at.add(0, 0.8, 0), 28);
        MagicRuntime.schedule(c.player, 400, age -> {
            if (!echo.isAlive()) { return false; }
            if (age % 10 == 0) {
                var target = c.enemies(echo.position(), 17).stream()
                        .min(java.util.Comparator.comparingDouble(echo::distanceToSqr)).orElse(null);
                echo.setTarget(target);
                if (target == null && echo.distanceToSqr(c.player) > 9) {
                    echo.getNavigation().moveTo(c.player, 1.15);
                }
                if (target != null && age % 20 == 0 && echo.hasLineOfSight(target)) {
                    Vec3 from = echo.getEyePosition();
                    c.projectile(from, target.getEyePosition().subtract(from), 1.75, 17, 0.44, false,
                            hit -> c.magicDamage(hit, 6.5F), p -> c.fx(p, 4));
                }
            }
            return true;
        }, echo::discard);
    }

    public static void dimension(Cast c) {
        Vec3 end = c.eye.add(c.look.scale(43));
        c.trace(c.eye, end, 59);
        c.hits(c.eye, end, 0.94).forEach(hit -> c.magicDamage(hit, 25));
        for (int i = 1; i <= 43; i++) {
            Vec3 at = c.eye.add(c.look.scale(i));
            MagicRuntime.slice(c.level, BlockPos.containing(at), 100);
        }
        c.later(40, age -> {
            if (age % 5 == 0) { c.trace(c.eye, end, 28); }
            return true;
        });
    }

    public static void eclipse(Cast c) {
        Vec3 center = c.ground(c.aim(20));
        SpellEffects.mark(c.player, SpellEffects.Mark.ECLIPSE, 240);
        c.later(240, age -> {
            if (age % 10 == 0) {
                c.ring(center.add(0, 9, 0), 11, 42, age * 0.04F);
                c.enemies(center, 30).forEach(hit -> {
                    c.effect(hit, MobEffects.DARKNESS, 42, 0);
                    SpellEffects.mark(hit, SpellEffects.Mark.DAZED, 22);
                    if (hit instanceof net.minecraft.world.entity.Mob mob) { mob.setTarget(null); }
                });
            }
            return true;
        });
        ArcaneNetwork.tell(c.player, "Durante el eclipse, apuntá a un punto y pulsá B para saltar entre sombras.");
    }
}
