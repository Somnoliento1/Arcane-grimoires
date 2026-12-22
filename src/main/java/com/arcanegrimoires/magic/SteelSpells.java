package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals.DropForm;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;

public final class SteelSpells {
    private SteelSpells() {}

    public static void swordStep(Cast c) {
        Vec3 end = c.aim(24);
        if (end.distanceTo(c.eye) >= 23.98) { c.fail("La hoja necesita clavarse en una superficie."); return; }
        Vec3 feet = end.subtract(c.look.scale(0.52)).add(0, -1.47, 0);
        if (!c.canPlace(c.player, feet)) { feet = c.ground(end.subtract(c.look.scale(1.13))); }
        if (!c.canPlace(c.player, feet)) { c.fail("No hay espacio para seguir la hoja."); return; }
        Vec3 at = feet;
        c.trace(c.eye, end, 27);
        c.later(7, age -> {
            if (age == 6 && c.blink(at)) {
                c.fx(at.add(0, 0.65, 0), 30);
                c.sound(SoundEvents.ENDERMAN_TELEPORT, at, 0.8F, 1.56F);
            }
            return true;
        });
    }

    public static void shields(Cast c) {
        int[] charges = {4};
        SpellEffects.ward(c.player, SpellEffects.Ward.PRESSURE_SHIELDS, 240, (source, amount) -> {
            if (source.getEntity() == null && !source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) { return true; }
            if (charges[0] <= 0) { return true; }
            charges[0]--;
            c.fx(c.player.getEyePosition(), 12);
            c.sound(SoundEvents.SHIELD_BLOCK, c.player.position(), 0.92F, 1.23F);
            return false;
        });
        c.later(240, age -> {
            if (age % 4 == 0) {
                for (int i = 0; i < charges[0]; i++) {
                    double angle = age * 0.26 + i * Math.PI / 2;
                    Vec3 at = c.player.position().add(Math.cos(angle) * 1.24, 0.68, Math.sin(angle) * 1.24);
                    c.trace(at, at.add(0, 0.89, 0), 7);
                }
            }
            return charges[0] > 0;
        });
    }

    public static void guillotine(Cast c) {
        var target = c.target(28);
        Vec3 center = target == null ? c.ground(c.aim(28)) : target.position();
        c.focusVisual(center);
        c.fall(DropForm.EXECUTIONER, center, new Vec3(0, 14, 0), 9, 15, () -> impact(c, center, 3, 17));
    }

    private static void blade(Cast c, Vec3 spot, double length) {
        c.trace(spot, spot.add(0, length, 0), 12);
        Vec3 guard = spot.add(0, length * 0.72, 0);
        c.trace(guard.subtract(c.right.scale(length * 0.12)), guard.add(c.right.scale(length * 0.12)), 6);
    }

    private static void impact(Cast c, Vec3 center, double radius, float damage) {
        c.sound(SoundEvents.TRIDENT_HIT_GROUND, center, 0.65F, 0.92F);
        c.particles(ParticleTypes.CRIT, center, 17, 0.56, 0.1);
        c.enemies(center, radius).forEach(hit -> {
            c.damage(hit, damage);
            c.push(hit, new Vec3(0, 0.25, 0));
        });
    }

    public static void bladeRain(Cast c) {
        Vec3 center = c.ground(c.aim(30));
        c.focusVisual(center);
        for (int i = 0; i < 30; i++) {
            double a = i * 2.399963;
            double r = 6.8 * Math.sqrt((i + 0.6) / 30);
            Vec3 point = c.ground(center.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            c.fall(DropForm.SPELLBLADE, point, new Vec3(0, 11, 0), 4 + i * 2, 12, () -> impact(c, point, 1.6, 6));
        }
    }

    public static void arsenal(Cast c) {
        SpellEffects.onBasicAttack(c.player, 300, (target, amount) -> {
            for (int i = -1; i <= 1; i++) {
                Vec3 origin = c.player.getEyePosition().add(c.right.scale(i * 0.56)).add(0, 0.36, 0);
                Vec3 direction = target.getEyePosition().subtract(origin).add(c.right.scale(i * 0.22));
                c.projectile(origin, direction, 1.8, 13, 0.23, false,
                        hit -> c.magicDamage(hit, 3.4F), point -> c.fx(point, 4));
            }
        });
        c.later(300, age -> {
            if (age % 7 == 0) {
                for (int i = 0; i < 12; i++) {
                    double angle = i * Math.PI / 6 + age * 0.04;
                    blade(c, c.player.position().add(Math.cos(angle) * 1.38, 0.62, Math.sin(angle) * 1.38), 0.57);
                }
            }
            return true;
        });
    }

    public static void excalibur(Cast c) {
        var hits = new HashSet<Integer>();
        c.later(18, age -> {
            Vec3 point = c.eye.add(c.look.scale(age * 25 / 17.0));
            if (c.clip(c.eye, point).distanceToSqr(point) > 0.05) { return false; }
            c.arc(point, 0.18, 3.6);
            for (var hit : c.enemies(point, 3.8)) {
                if (hits.add(hit.getId())) { c.magicDamage(hit, 22); }
            }
            return true;
        });
    }

    public static void forge(Cast c) {
        Vec3 center = c.ground(c.aim(26));
        c.sound(SoundEvents.ANVIL_LAND, center, 1.55F, 0.62F);
        c.later(150, age -> {
            if (age % 6 == 0) {
                c.ring(center, 20, 38, age * 0.06F);
                for (int i = 0; i < 12; i++) {
                    double phi = (i + age * 0.36) * 2.399963;
                    double radius = 19.8 * Math.sqrt((i + 0.3) / 12);
                    Vec3 at = c.ground(center.add(Math.cos(phi) * radius, 0, Math.sin(phi) * radius));
                    blade(c, at, 2.6);
                }
            }
            if (age % 15 == 0) {
                c.enemies(center, 20).forEach(hit -> {
                    blade(c, hit.position(), 2.8);
                    c.damage(hit, 9);
                    c.push(hit, new Vec3(0, 0.24, 0));
                });
            }
            return true;
        });
    }
}
