package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;

public final class AdvancedSpells {
    public static final int AGE_RAY_TICKS = 110;

    private AdvancedSpells() {}

    public static void pressure(Cast c) {
        PressureBurst.cast(c);
    }

    public static void chain(Cast c) {
        var first = c.target(20);
        if (first == null) { c.fail("message.arcane_grimoires.chain.target"); return; }
        var hit = first;
        var struck = new java.util.HashSet<Integer>();
        for (int i = 0; i < 4 && hit != null; i++) {
            Vec3 to = hit.position().add(0, 0.9, 0);
            c.markChainLink(hit);
            c.magicDamage(hit, 9 - i);
            struck.add(hit.getId());
            hit = c.enemies(to, 6).stream().filter(next -> !struck.contains(next.getId()))
                    .min(java.util.Comparator.comparingDouble(next -> next.distanceToSqr(to))).orElse(null);
        }
        c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, c.eye, 0.66F, 1.55F);
    }

    public static void thorns(Cast c) { thorns(c, hit -> {}); }

    static void thorns(Cast c, java.util.function.Consumer<LivingEntity> pierced) {
        shootThorn(c, 0, pierced);
        c.later(4, age -> {
            if (!c.validCaster()) return false;
            if (age == 1) shootThorn(c, -1, pierced);
            if (age == 3) shootThorn(c, 1, pierced);
            return true;
        });
    }

    private static void shootThorn(Cast c, int shot, java.util.function.Consumer<LivingEntity> pierced) {
        Vec3 origin = c.caster.getEyePosition();
        Vec3 direction = c.look.add(c.right.scale(shot * .047));
        c.tracedProjectile(origin, direction, 1.55, 24, .24, hit -> {
            c.damage(hit, 4);
            hit.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            pierced.accept(hit);
        }, (step, from, to, impact) -> ArcaneVisuals.dart(c, shot, from, to, impact));
        c.sound(SoundEvents.BAMBOO_BREAK, origin, .48F, 1.32F + shot * .09F);
    }

    public static void icicle(Cast c) {
        c.projectile(c.eye, c.look, 1.65, 31, 0.48, true, hit -> {
            c.damage(hit, 8);
            ArcaneVisuals.ice(c.player,ArcaneVisuals.IceEffect.ICE_SPARK,hit.getBoundingBox().getCenter(),Vec3.ZERO);
            c.particles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.BLUE_ICE.defaultBlockState()),hit.getBoundingBox().getCenter(),20,.65,.34);
            hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 95, 2));
            hit.setTicksFrozen(Math.max(hit.getTicksFrozen(), 130));
        }, p -> { c.fx(p, 8); c.particles(ParticleTypes.ITEM_SNOWBALL, p, 2, 0.15, 0.02); },
                (step, from, to, impact) -> {
                    ArcaneVisuals.ice(c.player, ArcaneVisuals.IceEffect.ICICLE, from, to);
                    if (impact) ArcaneVisuals.ice(c.player,ArcaneVisuals.IceEffect.ICE_SPARK,to,Vec3.ZERO);
                });
        c.sound(SoundEvents.GLASS_BREAK, c.eye, 0.8F, 1.45F);
    }

    public static void darkSlash(Cast c) {
        c.projectile(c.eye, c.look, 1.95, 26, 0.63, false, hit -> {
            c.damage(hit, 3);
            c.magicDamage(hit, 7);
        }, p -> c.arc(p, 0, 0.85));
        c.sound(SoundEvents.ENDERMAN_TELEPORT, c.eye, 0.48F, 0.78F);
    }

    public static void rupture(Cast c) {
        c.aim(35);
        c.projectile(c.eye, c.look, 1.2, 35, 0.43, false, hit -> c.magicDamage(hit, 13), p -> {
            c.fx(p, 12);
            c.ring(p, 0.52, 13, 0);
            c.projectiles(p, 0.89).forEach(net.minecraft.world.entity.Entity::discard);
        });
        c.sound(SoundEvents.END_PORTAL_SPAWN, c.eye, 0.5F, 1.32F);
    }

    public static void ageRay(Cast c) {
        var hit = c.target(27);
        if (hit == null) { c.fail("message.arcane_grimoires.ray.target"); return; }
        Vec3 center = hit.position();
        var secondary = c.enemies(center, 3.5).stream()
                .filter(target -> target != hit)
                .sorted(Comparator.comparingDouble((LivingEntity target) -> target.distanceToSqr(center))
                        .thenComparingInt(LivingEntity::getId))
                .limit(2).toList();
        c.markChainLink(hit);
        secondary.forEach(c::markChainLink);
        c.trace(c.eye, hit.position().add(0, 0.9, 0), 35);
        c.magicDamage(hit, 7);
        ageRayEffects(hit);
        var magic = c.level.damageSources().indirectMagic(c.player, c.player);
        for (var target : secondary) {
            c.strike(target, magic, 2);
            ageRayEffects(target);
        }
        c.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, c.eye, 0.7F, 1.02F);
    }

    static void ageRayEffects(LivingEntity target) {
        if (!target.isAlive()) { return; }
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, AGE_RAY_TICKS, 4));
        target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, AGE_RAY_TICKS, 2));
        SpellEffects.mark(target, SpellEffects.Mark.AGING_RAY, AGE_RAY_TICKS);
        ArcaneVisuals.agingRay(target);
    }

    public static void weight(Cast c) {
        var hit = c.target(21);
        if (hit == null) { c.fail("message.arcane_grimoires.weight.target"); return; }
        c.magicDamage(hit, 10);
        MagicRuntime.pin(c.player, hit, 50);
        c.move(hit, new Vec3(0, -0.8, 0));
        c.later(26, age -> {
            if (age % 3 == 0 && hit.isAlive()) {
                c.ring(hit.position().add(0, (26 - age) * 0.082, 0), 1.1, 17, age * 0.2F);
            }
            return true;
        });
        c.sound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), hit.position(), 0.75F, 0.82F);
    }
}
