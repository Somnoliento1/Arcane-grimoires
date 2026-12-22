package com.arcanegrimoires.magic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import java.util.List;

public final class PlantSpells {
    private PlantSpells() {}

    public static void grapple(Cast c) {
        var target = c.target(24);
        Vec3 end = target == null ? c.aim(24) : target.getEyePosition();
        if (target == null && end.distanceTo(c.eye) >= 23.98) { c.fail("La liana necesita un anclaje."); return; }
        c.sound(SoundEvents.VINE_STEP, c.eye, 1.0F, 0.68F);
        c.later(17, age -> {
            Vec3 destination = target != null && target.isAlive() ? target.getEyePosition() : end;
            Vec3 delta = destination.subtract(c.player.getEyePosition());
            if (delta.length() <= 1.2 || c.player.horizontalCollision && age > 3) { return false; }
            c.trace(c.player.getEyePosition(), destination, 18);
            c.move(c.player, delta.normalize().scale(Math.min(1.38, 0.44 + delta.length() * 0.09)));
            c.player.resetFallDistance();
            return true;
        });
    }

    public static void cocoon(Cast c) {
        SpellEffects.ward(c.player, SpellEffects.Ward.IMMUNE, 60, (source, damage) -> false);
        MagicRuntime.pin(c.player, c.player, 60);
        c.later(60, age -> {
            if (age % 4 == 0) {
                for (int h = 0; h < 4; h++) {
                    c.ring(c.player.position().add(0, h * 0.61, 0), 0.51 + Math.sin(h * Math.PI / 4) * 0.63,
                            19, age * 0.10F);
                }
            }
            if (age % 10 == 9) { c.player.heal(c.player.getMaxHealth() * 0.4F / 6); }
            return true;
        });
    }

    public static void roots(Cast c) {
        Vec3 center = c.ground(c.aim(23));
        c.focusVisual(center);
        var victims = c.enemies(center, 7);
        victims.forEach(hit -> MagicRuntime.pin(c.player, hit, 105));
        c.later(105, age -> {
            if (age % 15 == 14) {
                victims.stream().filter(hit -> hit.level() == c.level && c.enemy(hit)).forEach(hit -> {
                    float before = hit.getHealth();
                    c.magicDamage(hit, 3);
                    c.player.heal(Math.max(0, before - hit.getHealth()) * 0.65F);
                });
            }
            return true;
        });
    }

    public static void spores(Cast c) {
        Vec3 center = c.ground(c.aim(23));
        c.later(160, age -> {
            if (age % 4 == 0) {
                c.particles(ParticleTypes.SPORE_BLOSSOM_AIR, center.add(0, 1.2, 0), 28, 2.7, 0.09);
                c.particles(ParticleTypes.WITCH, center.add(0, 1.0, 0), 18, 2.4, 0.025);
            }
            if (age % 20 == 0) {
                var victims = c.enemies(center, 7);
                for (int i = 0; i < victims.size(); i++) {
                    var hit = victims.get(i);
                    c.effect(hit, MobEffects.POISON, 55, 0);
                    c.effect(hit, MobEffects.CONFUSION, 42, 0);
                    if (hit instanceof Mob mob) {
                        mob.setTarget(victims.size() > 1 ? victims.get((i + 1) % victims.size()) : null);
                    }
                }
            }
            return true;
        });
    }

    public static void ironwood(Cast c) {
        SpellMotion.boost(c, "ironwood", 300, 0.65, List.of(Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS));
        c.effect(c.player, MobEffects.DAMAGE_RESISTANCE, 300, 0);
        SpellEffects.onDamageTaken(c.player, 300, (source, amount) -> {
            if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker && c.enemy(attacker)
                    && !source.is(net.minecraft.world.damagesource.DamageTypes.THORNS)) {
                c.later(1, age -> {
                    if (c.enemy(attacker) && attacker.level() == c.level) {
                        attacker.hurt(c.level.damageSources().thorns(c.player), amount * 0.30F);
                        c.fx(attacker.getEyePosition(), 7);
                    }
                    return false;
                });
            }
        });
        c.later(300, age -> {
            if (age % 7 == 0) { c.ring(c.player.position().add(0, 1.0, 0), 0.75, 16, age * 0.09F); }
            return true;
        });
    }

    public static void eden(Cast cast) {
        EdenGarden.cast(cast);
    }
}
