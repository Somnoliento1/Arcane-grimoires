package com.arcanegrimoires.magic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import java.util.List;

public final class PlantSpells {
    private PlantSpells() {}

    public static void grapple(Cast c) {
        GrapplingVine.cast(c);
    }

    public static void cocoon(Cast c) {
        SpellEffects.ward(c.player, SpellEffects.Ward.IMMUNE, 60, (source, damage) -> false);
        MagicRuntime.pin(c.player, c.player, 60);
        c.later(60, age -> {
            if ((age + 1) % 10 == 0) {
                c.player.heal((c.player.getMaxHealth() * .4F / 6) * c.bondPower);
                Vec3 feet = c.player.position();
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + age * .14;
                    c.particles(ParticleTypes.HAPPY_VILLAGER,
                            feet.add(.89 * Math.cos(a), .58 + (i % 3) * .5, .89 * Math.sin(a)), 1, .12, .08);
                }
                if (age == 59) {
                    for (var enemy : c.enemies(feet, 2.5)) {
                        if (c.allied(enemy) || enemy.isAlliedTo(c.player)
                                || enemy instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isTame()
                                || !(enemy instanceof net.minecraft.world.entity.monster.Enemy
                                    || enemy instanceof net.minecraft.server.level.ServerPlayer rival && !rival.isCreative()
                                    || enemy instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == c.player)) continue;
                        Vec3 away = enemy.position().subtract(feet).multiply(1, 0, 1);
                        if (away.lengthSqr() < .0001) away = c.forward;
                        double resistance = enemy.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                        c.push(enemy, away.normalize().scale(.38).add(0, .12, 0).scale(1 - resistance));
                    }
                }
            }
            return true;
        });
    }

    public static void roots(Cast c) {
        StranglingRoots.cast(c);
    }

    public static void spores(Cast c) {
        HallucinogenicSpores.cast(c);
    }

    public static void ironwood(Cast c) {
        var leaves = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AZALEA_LEAVES.defaultBlockState());
        c.particles(leaves, c.player.position().add(0, .17, 0), 24, .28, .06);
        SpellMotion.boost(c, "ironwood", 300, 0.65, List.of(Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS));
        c.effect(c.player, MobEffects.DAMAGE_RESISTANCE, 300, 0);
        SpellEffects.onDamageTaken(c.player, 300, (source, amount) -> {
            if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker && c.enemy(attacker)
                    && !source.is(net.minecraft.world.damagesource.DamageTypes.THORNS)) {
                c.later(1, age -> {
                    if (c.enemy(attacker) && attacker.level() == c.level) {
                        Cast.spellHit(c.player, c.book.id, attacker, c.level.damageSources().thorns(c.player), amount * 0.30F);
                        c.fx(attacker.getEyePosition(), 7);
                        c.particles(leaves, c.player.position().add(0, 1.35, 0), 12, .36, .045);
                    }
                    return false;
                });
            }
        });
        c.later(300, age -> {
            if (age % 7 == 0) { c.ring(c.player.position().add(0, 1.0, 0), 0.75, 16, age * 0.09F); }
            if (age == 299) {
                var pos = c.player.position();
                var wood = ThornWoodSpecies.detectBlend(c.level, pos).primary().species();
                var bark = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                        net.minecraft.resources.ResourceLocation.withDefaultNamespace(wood.log()));
                var chips = new BlockParticleOption(ParticleTypes.BLOCK, bark.defaultBlockState());
                c.level.sendParticles(leaves, pos.x, pos.y + 1.28, pos.z, 28, .36, .46, .36, .10);
                c.level.sendParticles(chips, pos.x, pos.y + .81, pos.z, 22, .31, .49, .31, .13);
            }
            return true;
        });
    }

    public static void eden(Cast cast) {
        EdenGarden.cast(cast);
    }
}
