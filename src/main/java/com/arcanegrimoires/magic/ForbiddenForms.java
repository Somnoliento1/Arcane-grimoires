package com.arcanegrimoires.magic;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.IceEffect;
import com.arcanegrimoires.net.ArcaneVisuals.WindEffect;
import com.arcanegrimoires.net.ForbiddenCue;
import com.arcanegrimoires.net.SteelCue;
import com.arcanegrimoires.page.ForbiddenPage;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The twelve techniques as the forbidden pages rewrite them. The health they charge is in {@link ForbiddenPage}. */
public final class ForbiddenForms {
    static final double SPARK_RADIUS = 2.6, SEED_RADIUS = 3, WOUND_WIDTH = 1.1, WOUND_PULL = 3.5;
    static final double GALE_SPEED = 2.4, GALE_RANGE = 30;
    static final int JETS = PressureBurst.FORBIDDEN_SHOTS, SEED_TICKS = 20, SHARDS = 6;
    public static final int WOUND_TICKS = 100;
    static final int EXTRA_BOLTS = 5, EXTRA_BLADES = 4, EXILES = 7, AGED = 7, STOLEN_TICKS = 20;
    static final float EXECUTION = .3F;

    private ForbiddenForms() {}

    public static void cast(Cast c, ForbiddenPage page) {
        switch (page) {
            case ASH_FLAME -> voraciousSpark(c);
            case CUTTING_GALE -> returningEdge(c);
            case PRIMORDIAL_STONE -> collapse(c);
            case ABYSSAL_TIDES -> PressureBurst.cast(c, JETS);
            case CRIMSON_LIGHTNING -> sentences(c);
            case THORNWOOD -> hungrySeed(c);
            case ETERNAL_WINTER -> splinteredStake(c);
            case PHANTOM_STEEL -> insatiableGuillotine(c);
            case SHADOW_ECLIPSE -> openWound(c);
            case STELLAR_VOID -> massExile(c);
            case ETERNAL_CLOCK -> stolenCenturies(c);
            case SOVEREIGN_GRAVITY -> dyingPlanet(c);
        }
    }

    private static void burst(Cast c, Vec3 at, double radius) {
        ArcaneVisuals.forbidden(c.level, ForbiddenCue.burst(at, radius, c.book.color));
    }

    /** Every spark that touches something bursts, each one stronger than the one before. */
    private static void voraciousSpark(Cast c) {
        Vec3 palm = c.eye.add(c.look.scale(0.8)).add(0, -0.31, 0);
        c.later(2 * FireSpells.SPARK_INTERVAL + 1, age -> {
            if (age % FireSpells.SPARK_INTERVAL == 0) {
                int bolt = age / FireSpells.SPARK_INTERVAL;
                Vec3 direction = c.aimFrom(palm, 26).add(c.right.scale((bolt - 1) * 0.04));
                c.tracedProjectile(palm, direction, 1.85, 26, 0.16, hit -> {}, (step, from, to, impact) -> {
                    c.sparkTrace(bolt, step, from, to, impact);
                    if (!impact) { return; }
                    for (var hit : c.enemies(to.add(0, -.6, 0), SPARK_RADIUS)) {
                        c.damage(hit, 6 + 2 * bolt);
                        c.ignite(hit, 5);
                    }
                    burst(c, to, SPARK_RADIUS);
                    c.particles(ParticleTypes.FLAME, to, 20, .5, .12);
                    c.sound(SoundEvents.GENERIC_EXPLODE.value(), to, .5F, 1.35F + .12F * bolt);
                });
                c.sound(SoundEvents.FIRECHARGE_USE, palm, 0.58F, 1.05F);
            }
            return true;
        });
    }

    /** The edge goes through everybody and then comes back to the hand, wherever the caster is by then. */
    private static void returningEdge(Cast c) {
        int last = (int) Math.ceil(GALE_RANGE / GALE_SPEED) - 1;
        c.projectile(c.eye.add(c.look.scale(0.35)), c.look, GALE_SPEED, GALE_RANGE, 0.6, true,
                hit -> { c.damage(hit, 9); c.push(hit, c.look.scale(-0.2)); }, ignored -> {},
                (step, from, to, impact) -> {
                    ArcaneVisuals.wind(c.player, WindEffect.BLADE, from, to);
                    if (impact || step == last) { recall(c, to.subtract(c.look.scale(.1))); }
                });
        c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, c.eye, 0.9F, 1.05F);
    }

    private static void recall(Cast c, Vec3 turn) {
        burst(c, turn, 1.6);
        c.sound(SoundEvents.TRIDENT_RETURN, turn, 1, 1.4F);
        Vec3[] cursor = {turn};
        Set<Integer> cut = new HashSet<>();
        c.later(40, age -> {
            Vec3 from = cursor[0], home = c.player.getEyePosition().add(0, -.4, 0), way = home.subtract(from);
            boolean arrived = way.length() <= GALE_SPEED;
            Vec3 to = arrived ? home : from.add(way.normalize().scale(GALE_SPEED));
            Vec3 reached = c.clip(from, to);
            ArcaneVisuals.wind(c.player, WindEffect.BLADE, from, reached);
            for (var hit : c.hits(from, reached, .7)) { if (cut.add(hit.getId())) { c.damage(hit, 13); } }
            cursor[0] = reached;
            return !arrived && reached.distanceToSqr(to) < 1e-4;
        });
    }

    /** After the hammer, two tremors run outwards over whoever keeps their feet on the ground. */
    private static void collapse(Cast c) {
        StoneHammer.start(c, center -> tremors(c, center));
    }

    /** The hammer throws everybody up, and the second tremor waits for them to come down. */
    private static void tremors(Cast c, Vec3 center) {
        c.later(31, age -> {
            if (age != 14 && age != 30) { return true; }
            double radius = age == 14 ? 8 : 11;
            burst(c, center.add(0, .15, 0), radius);
            c.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1.2F, age == 14 ? .5F : .42F);
            for (var hit : c.enemies(center, radius)) {
                if (!hit.onGround()) { continue; }
                c.damage(hit, 12);
                c.push(hit, new Vec3(0, .55, 0));
            }
            return true;
        });
    }

    /** The first bolt is the usual one. Then each enemy nearby receives its own. */
    private static void sentences(Cast c) {
        Vec3 at = c.aimGround(34);
        LightningSpells.judgment(c);
        c.later(22, age -> {
            if (age < 21) { return true; }
            var condemned = c.enemies(at, 14).stream().filter(enemy -> enemy.position().distanceToSqr(at) > 4.7 * 4.7)
                    .sorted(Comparator.comparingDouble(enemy -> enemy.position().distanceToSqr(at))).limit(EXTRA_BOLTS).toList();
            for (int i = 0; i < condemned.size(); i++) { condemn(c, condemned.get(i), 5 * i); }
            return false;
        });
    }

    private static void condemn(Cast c, LivingEntity enemy, int delay) {
        c.later(delay + 9, age -> {
            if (age < delay) { return true; }
            if (age == delay) {
                if (!c.enemy(enemy) || enemy.level() != c.level) { return false; }
                Vec3 spot = enemy.position();
                c.showSkyDrop(ArcaneVisuals.DropForm.SKY_BOLT, spot, new Vec3(0, 15, 0), 4, 4);
                burst(c, spot.add(0, .1, 0), 3);
                // The place is fixed here: whoever sees the seal still has time to leave it.
                c.later(8, wait -> {
                    if (wait == 7) { LightningSpells.strike(c, spot, 3, 18); }
                    return true;
                });
                return false;
            }
            return true;
        });
    }

    /** The dart leaves a seed inside, which bursts one second later and feeds the caster. */
    private static void hungrySeed(Cast c) {
        Set<Integer> sown = new HashSet<>();
        AdvancedSpells.thorns(c, hit -> { if (sown.add(hit.getId())) { sprout(c, hit); } });
    }

    private static void sprout(Cast c, LivingEntity host) {
        c.later(SEED_TICKS, age -> {
            if (host.level() != c.level) { return false; }
            Vec3 heart = host.getBoundingBox().getCenter();
            if (age < SEED_TICKS - 1) {
                if (age % 4 == 0) { c.particles(ParticleTypes.CRIMSON_SPORE, heart, 10, .4, .02); }
                return true;
            }
            int fed = 0;
            for (var hit : c.enemies(host.position(), SEED_RADIUS)) {
                if (!c.damage(hit, 9)) { continue; }
                c.effect(hit, MobEffects.POISON, 80, 1);
                fed++;
            }
            if (fed > 0) { c.player.heal(Math.min(4, fed)); }
            burst(c, heart, SEED_RADIUS);
            c.sound(SoundEvents.CHORUS_FLOWER_GROW, heart, 1.2F, .6F);
            c.sound(SoundEvents.BAMBOO_BREAK, heart, 1, .6F);
            return true;
        });
    }

    /** The stake breaks against the first body or wall and its splinters fly in every direction. */
    private static void splinteredStake(Cast c) {
        c.tracedProjectile(c.eye, c.look, 1.65, 31, 0.48, hit -> chill(c, hit, 10), (step, from, to, impact) -> {
            ArcaneVisuals.ice(c.player, IceEffect.ICICLE, from, to);
            if (!impact) { return; }
            ArcaneVisuals.ice(c.player, IceEffect.ICE_SPARK, to, Vec3.ZERO);
            burst(c, to, 2);
            c.sound(SoundEvents.GLASS_BREAK, to, 1.2F, .8F);
            Vec3 origin = to.subtract(c.look.scale(.15));
            for (int i = 0; i < SHARDS; i++) {
                double angle = Math.PI * 2 * i / SHARDS;
                Vec3 way = c.forward.scale(Math.cos(angle)).add(c.right.scale(Math.sin(angle)));
                c.projectile(origin, way, 1.3, 9, .4, true, hit -> chill(c, hit, 8), ignored -> {}, (hop, a, b, struck) -> {
                    ArcaneVisuals.ice(c.player, IceEffect.ICICLE, a, b);
                    if (struck) { ArcaneVisuals.ice(c.player, IceEffect.ICE_SPARK, b, Vec3.ZERO); }
                });
            }
        });
        c.sound(SoundEvents.GLASS_BREAK, c.eye, 0.8F, 1.2F);
    }

    private static void chill(Cast c, LivingEntity hit, float damage) {
        c.damage(hit, damage);
        hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 95, 2));
        hit.setTicksFrozen(Math.max(hit.getTicksFrozen(), 130));
    }

    /** It finishes off the badly wounded, and while it kills it keeps falling on the next one. */
    private static void insatiableGuillotine(Cast c) {
        var target = c.target(28);
        Vec3 center = target == null ? c.ground(c.aim(28)) : target.position();
        c.focusVisual(center);
        dropBlade(c, center, EXTRA_BLADES);
    }

    private static void dropBlade(Cast c, Vec3 center, int left) {
        SteelCue.send(c, SteelCue.Kind.GUILLOTINE, center, c.forward, SteelSpells.GUILLOTINE_DELAY, SteelSpells.GUILLOTINE_FLIGHT, 0);
        c.sound(SoundEvents.CHAIN_PLACE, center, 1.2F, .5F);
        int fall = SteelSpells.GUILLOTINE_DELAY + SteelSpells.GUILLOTINE_FLIGHT;
        c.later(fall + 1, age -> {
            if (age == SteelSpells.GUILLOTINE_DELAY) { c.sound(SoundEvents.CHAIN_BREAK, center.add(0, 4, 0), 1.3F, .6F); }
            if (age < fall) { return true; }
            var under = c.enemies(center, SteelSpells.GUILLOTINE_RADIUS);
            SteelSpells.behead(c, center);
            under.stream().filter(ForbiddenForms::executable).forEach(hit -> c.spectralDamage(hit, 1000));
            burst(c, center.add(0, .1, 0), SteelSpells.GUILLOTINE_RADIUS);
            if (left > 0 && under.stream().anyMatch(LivingEntity::isDeadOrDying)) {
                c.enemies(center, 14).stream().min(Comparator.comparingDouble(enemy -> enemy.position().distanceToSqr(center)))
                        .ifPresent(next -> dropBlade(c, next.position(), left - 1));
            }
            return true;
        });
    }

    private static boolean executable(LivingEntity hit) {
        return hit.isAlive() && !(hit instanceof Player) && hit.getMaxHealth() < ForbiddenPage.BOSS_HEALTH
                && hit.getHealth() <= hit.getMaxHealth() * EXECUTION;
    }

    /** The cut stays open: it drags in whoever is beside it and cuts whoever touches it. */
    private static void openWound(Cast c) {
        ShadowSpells.dimension(c);
        Vec3 end = c.eye.add(c.look.scale(43));
        ArcaneVisuals.forbidden(c.level, ForbiddenCue.wound(c.eye.add(c.look.scale(1.6)), end, .55, c.book.color));
        c.later(WOUND_TICKS, age -> {
            if (age % 4 == 0) {
                Vec3 along = c.eye.add(c.look.scale(c.level.random.nextDouble() * 30));
                c.particles(ParticleTypes.SQUID_INK, along, 8, .3, .02);
            }
            for (var hit : c.hits(c.eye, end, WOUND_PULL)) {
                Vec3 middle = hit.getBoundingBox().getCenter();
                Vec3 near = c.eye.add(c.look.scale(Math.clamp(middle.subtract(c.eye).dot(c.look), 0, 43)));
                Vec3 delta = near.subtract(middle).multiply(1, 0, 1);
                if (delta.lengthSqr() > .16) { c.move(hit, delta.normalize().scale(.3).add(0, hit.getDeltaMovement().y, 0)); }
            }
            if (age > 0 && age % 10 == 0) { c.hits(c.eye, end, WOUND_WIDTH).forEach(hit -> c.magicDamage(hit, 4)); }
            return true;
        });
    }

    /** Everybody around the target leaves with it. */
    private static void massExile(Cast c) {
        var target = c.requireTarget(27);
        if (target == null) { return; }
        if (SpellEffects.has(target, SpellEffects.Mark.FROZEN)) { c.fail("message.arcane_grimoires.stasis.active"); return; }
        c.focusVisual(target.getBoundingBox().getCenter());
        burst(c, target.getBoundingBox().getCenter(), 6);
        SpatialSpells.banish(c, target);
        c.enemies(target.position(), 6).stream()
                .filter(other -> other != target && !SpellEffects.has(other, SpellEffects.Mark.FROZEN))
                .sorted(Comparator.comparingDouble(other -> other.distanceToSqr(target)))
                .limit(EXILES).forEach(other -> SpatialSpells.banish(c, other));
        c.sound(SoundEvents.ENDERMAN_TELEPORT, target.position(), 1.2F, .5F);
    }

    /** The years taken from each enemy shorten every recharge the caster is waiting for. */
    private static void stolenCenturies(Cast c) {
        var target = c.target(27);
        if (target == null) { c.fail("message.arcane_grimoires.ray.target"); return; }
        List<LivingEntity> others = c.enemies(target.position(), 8).stream().filter(other -> other != target)
                .sorted(Comparator.comparingDouble(other -> other.distanceToSqr(target))).limit(AGED).toList();
        c.markChainLink(target);
        others.forEach(c::markChainLink);
        c.trace(c.eye, target.position().add(0, 0.9, 0), 35);
        c.magicDamage(target, 8);
        AdvancedSpells.ageRayEffects(target);
        for (var other : others) {
            c.magicDamage(other, 5);
            AdvancedSpells.ageRayEffects(other);
            c.particles(ParticleTypes.REVERSE_PORTAL, other.getBoundingBox().getCenter(), 8, .3, .05);
        }
        burst(c, target.getBoundingBox().getCenter(), 8);
        var data = GrimoireHolder.of(c.player);
        steal(data.cooldowns, STOLEN_TICKS * (1 + others.size()));
        c.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, c.eye, 0.9F, .7F);
        c.sound(SoundEvents.BELL_RESONATE, target.position(), .6F, 1.5F);
    }

    static void steal(int[] cooldowns, int ticks) {
        for (int i = 0; i < cooldowns.length; i++) { cooldowns[i] = Math.max(0, cooldowns[i] - ticks); }
    }

    /** The core survives the crash, swallows its surroundings and dies in a second explosion. */
    private static void dyingPlanet(Cast c) {
        GravitySpells.planet(c, at -> {
            burst(c, at, 5.6);
            c.sound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), at, 1.4F, .5F);
            c.later(34, age -> {
                if (age < 33) {
                    if (age % 3 == 0) {
                        c.particles(ParticleTypes.SQUID_INK, at, 8, .5, .03);
                        c.ring(at, 9 * (1 - age / 33.0) + .4, 24, age * .3F);
                    }
                    for (var hit : c.enemies(at, 11)) {
                        Vec3 delta = at.subtract(hit.position());
                        c.move(hit, delta.normalize().scale(Math.min(delta.length() * .3, .62)));
                    }
                    return true;
                }
                burst(c, at, 7);
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 1.6F, .45F);
                for (var hit : c.enemies(at, 7)) {
                    c.magicDamage(hit, 20);
                    c.push(hit, hit.position().subtract(at).normalize().scale(1.1).add(0, .3, 0));
                }
                return true;
            });
        });
    }
}
