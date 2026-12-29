package com.arcanegrimoires.magic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import java.util.List;

public final class LightningSpells {
    private LightningSpells() {}

    public static void blink(Cast c) {
        Vec3 origin = c.player.position();
        double reach = Math.min(8, c.aim(8).distanceTo(c.eye));
        Vec3 destination = null;
        for (double d = reach; d >= 0.8; d -= 0.25) {
            Vec3 point = origin.add(c.look.scale(d));
            if (c.canPlace(c.player, point)) { destination = point; break; }
        }
        if (destination == null || !c.blink(destination)) {
            c.fail("message.arcane_grimoires.blink.space");
            return;
        }
        Vec3 end = destination;
        c.trace(origin.add(0, 0.9, 0), end.add(0, 0.9, 0), 35);
        c.hits(origin.add(0, 0.7, 0), end.add(0, 0.7, 0), 0.65).forEach(hit -> {
            c.magicDamage(hit, 4);
            MagicRuntime.pin(c.player, hit, 23);
        });
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, end, 0.7F, 1.37F);
    }

    public static void shield(Cast c) {
        SpellEffects.ward(c.player, SpellEffects.Ward.STATIC_FIELD, 220, (source, amount) -> {
            if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker
                    && source.getDirectEntity() == attacker && c.enemy(attacker)) {
                c.later(1, age -> {
                    c.trace(c.player.getEyePosition(), attacker.getEyePosition(), 18);
                    c.magicDamage(attacker, 7);
                    MagicRuntime.pin(c.player, attacker, 16);
                    return false;
                });
            }
            return true;
        });
        c.later(220, age -> {
            if (age % 5 == 0) {
                for (int y = 0; y < 3; y++) {
                    c.ring(c.player.position().add(0, y * 0.68, 0), 1.03, 12, age * 0.35F + y);
                }
            }
            return true;
        });
    }

    public static void javelins(Cast c) {
        c.later(57, age -> {
            Vec3 facing = Vec3.directionFromRotation(0, c.player.getYRot());
            Vec3 side = new Vec3(-facing.z, 0, facing.x);
            int fired = age < 15 ? 0 : Math.min(5, 1 + (age - 15) / 10);
            for (int i = fired; i < 5; i++) {
                Vec3 from = c.player.getEyePosition().add(side.scale(0.44 * (i - 2))).add(0, 0.38 + Math.sin(i + age * 0.2) * 0.18, 0);
                if (age % 3 == 0) { c.trace(from, from.add(facing.scale(0.67)), 5); }
            }
            if (age >= 15 && (age - 15) % 10 == 0 && fired <= 5 && age <= 55) {
                Vec3 start = c.player.getEyePosition().add(side.scale(0.44 * (fired - 3)));
                c.projectile(start, c.player.getLookAngle(), 2.2, 32, 0.24, false,
                        hit -> { c.magicDamage(hit, 8); MagicRuntime.pin(c.player, hit, 15); },
                        point -> c.fx(point, 5));
            }
            return true;
        });
    }

    public static void overload(Cast c) {
        Vec3 center = c.player.position();
        c.enemies(center, 8).forEach(hit -> {
            MagicRuntime.pin(c.player, hit, 60);
            c.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 60, 6);
            c.fx(hit.position().add(0, 0.65, 0), 17);
            ElementalCombos.touch(c, hit);
        });
        c.later(15, age -> { c.ring(center.add(0, 0.17, 0), 0.5 + age * 0.54, 32, 0); return true; });
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, center, 1.05F, 0.75F);
    }

    public static void thunderGod(Cast c) {
        SpellMotion.boost(c, "thunder_god", 300, 1, List.of(Attributes.MOVEMENT_SPEED, Attributes.ATTACK_SPEED, Attributes.JUMP_STRENGTH));
        c.later(300, age -> {
            if (age % 3 == 0) {
                c.particles(ParticleTypes.ELECTRIC_SPARK, c.player.position().add(0, 1, 0), 13, 0.55, 0.075);
                c.ring(c.player.position().add(0, 1.8, 0), 0.60, 8, age * 0.30F);
            }
            return true;
        });
    }

    private static void strike(Cast c, Vec3 at, double radius, float damage) {
        c.trace(at, at.add(0, 15, 0), 33);
        c.particles(ParticleTypes.ELECTRIC_SPARK, at.add(0, 1, 0), 47, 0.57, 0.11);
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, at, 1.12F, 0.72F);
        c.enemies(at, radius).forEach(hit -> {
            c.magicDamage(hit, damage);
            c.push(hit, hit.position().subtract(at).normalize().scale(0.65).add(0, 0.36, 0));
        });
    }

    public static void judgment(Cast c) {
        Vec3 at = c.aimGround(34);
        c.focusVisual(at);
        c.showSkyDrop(com.arcanegrimoires.net.ArcaneVisuals.DropForm.SKY_BOLT, at, new Vec3(0, 15, 0), 16, 4);
        c.sound(SoundEvents.BEACON_POWER_SELECT, at, 0.85F, 0.65F);
        c.later(21, age -> {
            if (age % 5 == 0) { c.ring(at, 3.3, 32, age * 0.13F); }
            if (age == 20) { strike(c, at, 4.7, 29); }
            return true;
        });
    }

    public static void storm(Cast c) {
        c.effect(c.player, MobEffects.INVISIBILITY, 120, 0);
        c.effect(c.player, MobEffects.DAMAGE_RESISTANCE, 120, 1);
        c.later(120, age -> {
            Vec3 center = c.player.position();
            if (age % 4 == 0) { c.ring(center.add(0, 1.02, 0), 1.35, 20, age * 0.15F); }
            if (age % 3 == 0) {
                double angle = c.player.getRandom().nextDouble() * Math.PI * 2;
                double radius = c.radius(2.1 + c.player.getRandom().nextDouble() * 12);
                strike(c, c.ground(center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius)), 2.65, 6);
            }
            return true;
        });
    }
}
