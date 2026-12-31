package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.SecretCue;
import com.arcanegrimoires.secret.Secret;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The ninth techniques, except for the one of Stellar Void, which is {@link RealityRift}. No block is ever changed. */
public final class SecretArts {
    private static final double REACH = 30;
    /** The last blow also takes a share of the health of its victim, up to this much health. */
    private static final float SHARE = .10F, SHARED_HEALTH = 400;

    private SecretArts() {}

    public static void cast(Cast c, Secret secret) {
        if (secret == Secret.STELLAR_VOID) { RealityRift.cast(c); return; }
        Vec3 feet = c.player.position();
        Vec3 at = switch (secret) {
            case CUTTING_GALE -> feet;
            case ASH_FLAME -> c.aimGround(Secret.BIRD_REACH);
            case CRIMSON_LIGHTNING -> feet;
            default -> c.aimGround(REACH);
        };
        // The bird needs somewhere to go even when the caster is against a wall.
        if (secret == Secret.ASH_FLAME && at.distanceTo(feet) < 6) { at = feet.add(c.forward.scale(6)); }
        cue(c, secret, 0, feet, at);
        Vec3 spot = at;
        switch (secret) {
            case ASH_FLAME -> bird(c, feet, spot);
            case CUTTING_GALE -> brokenSky(c, spot);
            case PRIMORDIAL_STONE -> titanHands(c, spot);
            case ABYSSAL_TIDES -> kraken(c, spot);
            case CRIMSON_LIGHTNING -> lance(c);
            case THORNWOOD -> rose(c, spot);
            case ETERNAL_WINTER -> cathedral(c, spot);
            case PHANTOM_STEEL -> kingSword(c, spot);
            case SHADOW_ECLIPSE -> jaws(c, spot);
            case ETERNAL_CLOCK -> lastHour(c, spot);
            case SOVEREIGN_GRAVITY -> moon(c, spot);
            case STELLAR_VOID -> {}
        }
    }

    private static void cue(Cast c, Secret secret, int part, Vec3 from, Vec3 at) {
        new SecretCue(secret, part, c.player.getId(), from, at).send(c.level);
    }

    /** Runs to its end, or tells the clients that it was cut short. */
    private static void run(Cast c, Secret secret, java.util.function.IntConsumer step) {
        int[] last = {-1};
        c.schedule(secret.ticks, age -> { last[0] = age; step.accept(age); return true; }, () -> {
            if (last[0] < secret.ticks - 2) { cue(c, secret, SecretCue.STOP, c.player.position(), c.player.position()); }
        }, false);
    }

    private static void finish(Cast c, LivingEntity hit, float damage) {
        c.magicDamage(hit, damage + SHARE * Math.min(SHARED_HEALTH, hit.getMaxHealth()));
    }

    /** One of many blows: it must not knock its victim out of reach of the next. */
    private static void hold(LivingEntity hit, Runnable blow) {
        Vec3 motion = hit.getDeltaMovement();
        blow.run();
        hit.setDeltaMovement(motion);
    }

    /** Drags towards a point; the pull does not lift. */
    private static void drag(Cast c, LivingEntity hit, Vec3 to, double speed) {
        Vec3 way = to.subtract(hit.position()).multiply(1, 0, 1);
        if (way.lengthSqr() < .5) { c.move(hit, new Vec3(0, Math.min(0, hit.getDeltaMovement().y), 0)); return; }
        c.move(hit, way.normalize().scale(Math.min(speed, way.length() * .3)).add(0, hit.getDeltaMovement().y, 0));
    }

    private static Vec3 away(LivingEntity hit, Vec3 from, double force, double lift) {
        return hit.position().subtract(from).multiply(1, 0, 1).normalize().scale(force).add(0, lift, 0);
    }

    private static void hold(Cast c, LivingEntity hit, int ticks) { hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 6), c.caster); }

    /** A bird of fire flies over everybody ahead, climbs and falls on the end of its way. */
    private static void bird(Cast c, Vec3 nest, Vec3 target) {
        Secret secret = Secret.ASH_FLAME;
        Set<Integer> burnt = new HashSet<>();
        run(c, secret, age -> {
            if (age == 0) { c.sound(SoundEvents.FIRECHARGE_USE, nest, 2, .5F); }
            if (age == 10 || age == 30 || age == 48) { c.sound(SoundEvents.ENDER_DRAGON_FLAP, Secret.bird(age, nest, target), 3, .7F); }
            if (age == Secret.BIRD_LEAVES) {
                c.sound(SoundEvents.PHANTOM_AMBIENT, nest.add(0, 4, 0), 3, .5F);
                c.sound(SoundEvents.BLAZE_SHOOT, nest.add(0, 4, 0), 3, .5F);
            }
            if (age >= Secret.BIRD_LEAVES && age < Secret.BIRD_CLIMBS) {
                Vec3 from = Secret.bird(age, nest, target), to = Secret.bird(age + 1, nest, target);
                for (LivingEntity hit : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(Secret.BIRD_SPAN, 5, Secret.BIRD_SPAN), c::enemy)) {
                    if (!burnt.add(hit.getId())) { continue; }
                    c.magicDamage(hit, 40);
                    c.ignite(hit, 8);
                    c.push(hit, new Vec3(0, .45, 0));
                }
            }
            if (age == Secret.BIRD_DIVES) { c.sound(SoundEvents.PHANTOM_SWOOP, target.add(0, 14, 0), 4, .5F); }
            if (secret.landing(age) == 0) {
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), target, 5, .5F);
                c.sound(SoundEvents.FIRECHARGE_USE, target, 4, .5F);
                for (LivingEntity hit : c.enemies(target, secret.radius)) {
                    finish(c, hit, 75);
                    c.ignite(hit, 10);
                    c.push(hit, away(hit, target, 1.1, .6));
                }
            }
        });
    }

    /** The air gathers everybody around the caster, falls silent, and then seven cuts cross it. */
    private static void brokenSky(Cast c, Vec3 center) {
        Secret secret = Secret.CUTTING_GALE;
        run(c, secret, age -> {
            if (age % 20 == 0 && age < 84) { c.sound(SoundEvents.BREEZE_IDLE_AIR, center.add(0, 3, 0), 3, .5F + age * .006F); }
            if (age < 88) {
                for (LivingEntity hit : c.enemies(center, secret.radius)) {
                    Vec3 out = hit.position().subtract(center).multiply(1, 0, 1);
                    double far = Math.max(.1, out.length());
                    Vec3 radial = out.scale(1 / far), along = new Vec3(-radial.z, 0, radial.x);
                    double rise = Mth.clamp((center.y + 4.5 - hit.getY()) * .12, -.25, .3);
                    c.move(hit, along.scale(.55).add(radial.scale(Mth.clamp((7 - far) * .10, -.6, .4))).add(0, rise, 0));
                    hit.resetFallDistance();
                    if (age % 15 == 14) { c.magicDamage(hit, 7); }
                }
            } else if (age < 136) {
                for (LivingEntity hit : c.enemies(center, secret.radius)) { c.move(hit, Vec3.ZERO); hit.resetFallDistance(); }
            }
            if (age == 88) { c.sound(SoundEvents.BEACON_DEACTIVATE, center, 2, 1.8F); }
            int cut = secret.landing(age);
            if (cut < 0) { return; }
            c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, center.add(0, 3, 0), 3, .6F + cut * .08F);
            c.sound(SoundEvents.TRIDENT_RETURN, center.add(0, 3, 0), 2, 1.5F);
            DamageSource blade = SteelDamage.source(c.level, SteelDamage.SPECTRAL_BLADE, c.caster);
            boolean last = cut == secret.blows() - 1;
            for (LivingEntity hit : c.enemies(center, secret.radius)) {
                hold(hit, () -> c.piercingDamage(hit, last ? 24 + SHARE * Math.min(SHARED_HEALTH, hit.getMaxHealth()) : 13, blade));
                if (last) { c.push(hit, away(hit, center, 1.6, .5)); }
            }
            if (last) { c.sound(SoundEvents.WIND_CHARGE_BURST.value(), center, 4, .5F); }
        });
    }

    /** Two hands of stone rise from the ground, clap, and then come down together. */
    private static void titanHands(Cast c, Vec3 at) {
        Secret secret = Secret.PRIMORDIAL_STONE;
        run(c, secret, age -> {
            if (age % 6 == 0 && age < 26) { c.sound(SoundEvents.DEEPSLATE_BREAK, at, 3, .5F); }
            if (age < 34) { c.enemies(at, secret.radius).forEach(hit -> drag(c, hit, at, .16)); }
            int blow = secret.landing(age);
            if (blow == 0) {
                c.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, at.add(0, 3, 0), 5, .6F);
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 3, .7F);
                for (LivingEntity hit : c.enemies(at, 7)) { c.magicDamage(hit, 85); hold(c, hit, 40); }
            } else if (blow == 1) {
                c.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, at, 5, .5F);
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 5, .45F);
                for (LivingEntity hit : c.enemies(at, secret.radius)) {
                    finish(c, hit, 45);
                    c.push(hit, away(hit, at, .7, .9));
                }
            }
        });
    }

    /** Eight arms come out of a pool, strike one after another and then close on whatever is left. */
    private static void kraken(Cast c, Vec3 at) {
        Secret secret = Secret.ABYSSAL_TIDES;
        int arms = secret.blows() - 1;
        run(c, secret, age -> {
            if (age == 0) { c.sound(SoundEvents.ELDER_GUARDIAN_CURSE, at, 1.6F, .6F); }
            if (age == 8) { c.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, at, 3, .5F); }
            if (age < secret.blow(arms)) { c.enemies(at, secret.radius).forEach(hit -> drag(c, hit, at, age < 78 ? .10 : .34)); }
            int blow = secret.landing(age);
            if (blow < 0) { return; }
            if (blow < arms) {
                Vec3 root = arm(at, blow, secret.radius);
                c.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, at, 2.5F, .7F);
                c.sound(SoundEvents.MACE_SMASH_GROUND, at, 2, .7F);
                DamageSource crush = c.level.damageSources().indirectMagic(c.caster, c.caster);
                for (LivingEntity hit : c.hits(root.add(0, 1, 0), at.add(at.subtract(root).scale(.25)).add(0, 1, 0), 1.7)) {
                    c.piercingDamage(hit, 16, crush);
                    c.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 40, 2);
                }
                return;
            }
            c.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, at, 5, .4F);
            c.sound(SoundEvents.ELDER_GUARDIAN_DEATH, at, 3, .5F);
            for (LivingEntity hit : c.enemies(at, secret.radius)) { finish(c, hit, 70); }
        });
    }

    /** Where each arm comes out. The client draws them from the same place. */
    public static Vec3 arm(Vec3 at, int index, double radius) {
        // One and its opposite, so that two in a row never come from the same side.
        double angle = Math.TAU / 8 * (index / 2 + (index % 2 == 0 ? 0 : 4)) + .3;
        return at.add(Math.cos(angle) * (radius - 1), 0, Math.sin(angle) * (radius - 1));
    }

    /** A spear of red lightning grows over the caster and leaves towards wherever they are looking by then. */
    private static void lance(Cast c) {
        Secret secret = Secret.CRIMSON_LIGHTNING;
        Vec3[] way = new Vec3[2];
        run(c, secret, age -> {
            if (age % 8 == 0 && age < Secret.LANCE_LEAVES) { c.sound(SoundEvents.TRIDENT_RIPTIDE_1.value(), c.player.position(), 2, .5F + age * .03F); }
            if (age == Secret.LANCE_LEAVES) {
                Vec3 eye = c.player.getEyePosition(), end = c.clip(eye, eye.add(c.player.getLookAngle().scale(Secret.LANCE_REACH)));
                way[0] = eye.add(0, 1.4, 0);
                way[1] = end;
                cue(c, secret, 1, way[0], end);
                c.sound(SoundEvents.TRIDENT_THUNDER.value(), eye, 4, 1.4F);
            }
            int blow = secret.landing(age);
            if (blow == 0) {
                for (LivingEntity hit : c.hits(way[0], way[1], 2.2)) { finish(c, hit, 150); }
                c.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, way[1], 5, .8F);
            } else if (blow == 1) {
                c.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, way[1], 5, .6F);
                DamageSource shock = c.level.damageSources().indirectMagic(c.caster, c.caster);
                for (LivingEntity hit : c.enemies(way[1], secret.radius)) {
                    c.piercingDamage(hit, 45, shock);
                    c.push(hit, away(hit, way[1], .8, .5));
                    c.effect(hit, MobEffects.WEAKNESS, 120, 1);
                }
            }
        });
    }

    /** A rose opens under everybody, closes, feeds on them and gives part of it to the caster. */
    private static void rose(Cast c, Vec3 at) {
        Secret secret = Secret.THORNWOOD;
        int shut = secret.blow(0), burst = secret.blow(1);
        run(c, secret, age -> {
            if (age == 0) { c.sound(SoundEvents.CHORUS_FLOWER_GROW, at, 3, .5F); }
            if (age == 14) { c.sound(SoundEvents.AZALEA_LEAVES_BREAK, at, 3, .5F); }
            if (age < burst) { c.enemies(at, secret.radius).forEach(hit -> drag(c, hit, at, age < shut ? .18 : .5)); }
            if (age == shut) {
                c.sound(SoundEvents.EVOKER_FANGS_ATTACK, at, 3, .5F);
                c.enemies(at, secret.radius).forEach(hit -> { c.magicDamage(hit, 24); c.effect(hit, MobEffects.POISON, 140, 1); });
            }
            if (age > shut && age < burst && (age - shut) % 12 == 0) {
                var prey = c.enemies(at, 6);
                prey.forEach(hit -> c.magicDamage(hit, 11));
                if (!prey.isEmpty()) {
                    c.player.heal(Math.min(4, prey.size()) * c.bondPower);
                    c.sound(SoundEvents.GENERIC_DRINK, at, 2, .5F);
                }
            }
            if (age == burst) {
                c.sound(SoundEvents.SWEET_BERRY_BUSH_BREAK, at, 4, .5F);
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 2, 1.1F);
                for (LivingEntity hit : c.enemies(at, secret.radius)) { finish(c, hit, 40); c.push(hit, away(hit, at, .8, .5)); }
            }
        });
    }

    /** Spires close a ring and freeze whoever is inside; then the whole cathedral breaks. */
    private static void cathedral(Cast c, Vec3 at) {
        Secret secret = Secret.ETERNAL_WINTER;
        run(c, secret, age -> {
            if (age % 5 == 0 && age < 40) { c.sound(SoundEvents.GLASS_PLACE, at, 3, .5F + age * .015F); }
            if (age < 92 && age % 5 == 0) {
                for (LivingEntity hit : c.enemies(at, secret.radius)) {
                    hold(c, hit, 20);
                    if (hit.canFreeze()) { hit.setTicksFrozen(Math.max(hit.getTicksFrozen(), 160)); }
                }
            }
            if (age >= 40 && age < 92) { c.enemies(at, secret.radius).forEach(hit -> c.move(hit, new Vec3(0, Math.min(0, hit.getDeltaMovement().y), 0))); }
            if (age == 60 || age == 76) {
                c.sound(SoundEvents.BELL_BLOCK, at, 3, .6F);
                c.enemies(at, secret.radius).forEach(hit -> c.magicDamage(hit, 14));
            }
            int blow = secret.landing(age);
            if (blow == 0) {
                c.sound(SoundEvents.PLAYER_HURT_FREEZE, at, 3, .5F);
                c.enemies(at, secret.radius).forEach(hit -> c.magicDamage(hit, 25));
            } else if (blow == 1) {
                c.sound(SoundEvents.GLASS_BREAK, at, 5, .5F);
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 3, 1.3F);
                for (LivingEntity hit : c.enemies(at, secret.radius)) { finish(c, hit, 80); c.push(hit, away(hit, at, .5, .4)); }
            }
        });
    }

    /** A sword as tall as a tower falls, stays nailed to the ground and rings three times. */
    private static void kingSword(Cast c, Vec3 at) {
        Secret secret = Secret.PHANTOM_STEEL;
        run(c, secret, age -> {
            if (age == 0) { c.sound(SoundEvents.TRIDENT_RETURN, at.add(0, 10, 0), 4, .4F); }
            if (age == 24) { c.sound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), at.add(0, 10, 0), 5, .5F); }
            int blow = secret.landing(age);
            if (blow == 0) {
                c.sound(SoundEvents.ANVIL_LAND, at, 5, .4F);
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 5, .5F);
                for (LivingEntity hit : c.enemies(at, secret.radius)) {
                    boolean under = hit.position().distanceTo(at) < 7;
                    if (under) { finish(c, hit, 85); hold(c, hit, 50); } else { c.magicDamage(hit, 35); }
                    c.push(hit, away(hit, at, under ? .1 : .7, .35));
                }
            } else if (blow > 0) {
                c.sound(SoundEvents.ANVIL_PLACE, at, 3, .5F);
                c.sound(SoundEvents.BELL_BLOCK, at, 4, .5F);
                for (LivingEntity hit : c.enemies(at, secret.radius - 4)) { c.magicDamage(hit, 18); }
            }
        });
    }

    /** The jaws of the night close three times on whoever stands over them. */
    private static void jaws(Cast c, Vec3 at) {
        Secret secret = Secret.SHADOW_ECLIPSE;
        run(c, secret, age -> {
            if (age == 0) { c.sound(SoundEvents.WARDEN_EMERGE, at, 2, 1.3F); }
            if (age == 20) { c.sound(SoundEvents.WOLF_GROWL, at, 4, .4F); }
            if (age < secret.blow(2)) { c.enemies(at, secret.radius).forEach(hit -> drag(c, hit, at, .15)); }
            int bite = secret.landing(age);
            if (bite < 0) { return; }
            c.sound(SoundEvents.EVOKER_FANGS_ATTACK, at, 5, .4F);
            c.sound(SoundEvents.WARDEN_ATTACK_IMPACT, at, 4, .6F);
            for (LivingEntity hit : c.enemies(at, secret.radius)) {
                if (bite == 2) { finish(c, hit, 70); } else { c.magicDamage(hit, 45); }
                c.effect(hit, MobEffects.DARKNESS, 100, 0);
                c.effect(hit, MobEffects.WITHER, 80, 1);
            }
        });
    }

    /** Eleven chimes slow everybody down. The twelfth charges again for everything they lost meanwhile. */
    private static void lastHour(Cast c, Vec3 at) {
        Secret secret = Secret.ETERNAL_CLOCK;
        Map<LivingEntity, Float> before = new HashMap<>();
        DamageSource time = c.level.damageSources().indirectMagic(c.caster, c.caster);
        run(c, secret, age -> {
            int chime = secret.landing(age);
            if (age < 116) { c.enemies(at, secret.radius).forEach(hit -> before.putIfAbsent(hit, hit.getHealth())); }
            if (chime < 0) { return; }
            if (chime < 11) {
                c.sound(SoundEvents.BELL_BLOCK, at, 4, .55F + chime * .02F);
                for (LivingEntity hit : c.enemies(at, secret.radius)) {
                    hold(hit, () -> c.piercingDamage(hit, 6, time));
                    hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, Math.min(6, chime / 2)), c.caster);
                }
                return;
            }
            c.sound(SoundEvents.BELL_RESONATE, at, 5, .5F);
            c.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, at, 4, .5F);
            for (LivingEntity hit : c.enemies(at, secret.radius)) {
                // What already lost counts as it was lost, so the charms and the bond do not multiply it again.
                float lost = Math.max(0, before.getOrDefault(hit, hit.getHealth()) - hit.getHealth());
                finish(c, hit, 40 + Math.min(120, lost) / Math.max(1, c.scaledDamage(1)));
            }
        });
    }

    /** A moon comes down on them, slowly, and pulls them under it. */
    private static void moon(Cast c, Vec3 at) {
        Secret secret = Secret.SOVEREIGN_GRAVITY;
        Set<Integer> swept = new HashSet<>();
        run(c, secret, age -> {
            if (age % 12 == 0 && age < 70) { c.sound(SoundEvents.WARDEN_HEARTBEAT, at.add(0, 6, 0), 4, .5F); }
            if (age == 0) { c.sound(SoundEvents.END_PORTAL_SPAWN, at.add(0, 20, 0), 4, .4F); }
            if (age > 10 && age < 70) { c.enemies(at, secret.radius + 4).forEach(hit -> drag(c, hit, at, .12 + age * .003)); }
            int blow = secret.landing(age);
            if (blow == 0) {
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 6, .4F);
                c.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, at, 6, .4F);
                for (LivingEntity hit : c.enemies(at, secret.radius)) { swept.add(hit.getId()); finish(c, hit, 120); hold(c, hit, 40); }
            } else if (blow == 1) {
                c.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, at, 4, .4F);
                List<LivingEntity> late = new ArrayList<>(c.enemies(at, secret.radius + 8));
                late.removeIf(hit -> swept.contains(hit.getId()));
                late.sort(Comparator.comparingDouble(hit -> hit.distanceToSqr(at)));
                for (LivingEntity hit : late) { c.magicDamage(hit, 40); c.push(hit, away(hit, at, 1.1, .5)); }
            }
        });
    }
}
