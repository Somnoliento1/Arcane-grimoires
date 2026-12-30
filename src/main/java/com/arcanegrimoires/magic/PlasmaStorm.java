package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.CrimsonCue;
import com.arcanegrimoires.net.CrimsonCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tormenta Apocalíptica: the caster becomes plasma and the storm hunts the enemies, the charged ones first. */
public final class PlasmaStorm {
    /** The change happens inside the cinematic, and the storm begins when it ends. */
    public static final int CHANGE = 34, INTRO = 52, STORM = 120, TOTAL = INTRO + STORM, REFORM = 14;
    public static final int BOLT_GAP = 4, REST = 16, WARNING = 5;
    public static final double REACH = 14, BOLT_RADIUS = 2.3, CHANGE_RADIUS = 5;
    public static final float DAMAGE = 6, CHARGE_DAMAGE = 2, CHANGE_DAMAGE = 6;
    private static final Map<ServerPlayer, PlasmaStorm> ACTIVE = new IdentityHashMap<>();

    private final Cast cast;
    private final long start;
    private final Map<UUID, Long> rested = new HashMap<>();

    private PlasmaStorm(Cast cast) {
        this.cast = cast;
        start = cast.level.getGameTime();
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var storm = new PlasmaStorm(cast);
        ACTIVE.put(cast.player, storm);
        cast.player.setDeltaMovement(Vec3.ZERO);
        CrimsonCue.aroundCaster(cast, storm.cue());
        cast.sound(SoundEvents.TRIDENT_THUNDER.value(), cast.eye, .7F, .55F);
        cast.sound(SoundEvents.WARDEN_SONIC_CHARGE, cast.eye, .8F, 1.25F);
        cast.schedule(TOTAL, age -> storm.tick(age), storm::finish, false);
    }

    static void stop(ServerPlayer player) {
        var storm = ACTIVE.get(player);
        if (storm != null) { storm.finish(); }
    }

    static void snapshot(ServerPlayer player, List<CrimsonCue> cues) {
        var storm = ACTIVE.get(player);
        if (storm != null && player.level() == storm.cast.level) { cues.add(storm.cue()); }
    }

    /** During the cinematic the caster can neither act nor be hurt. */
    static boolean invoking(ServerPlayer player) {
        var storm = ACTIVE.isEmpty() ? null : ACTIVE.get(player);
        return storm != null && player.level().getGameTime() - storm.start < INTRO;
    }

    private int age() { return (int) (cast.level.getGameTime() - start); }

    private boolean tick(int age) {
        if (ACTIVE.get(cast.player) != this) { return false; }
        if (age < INTRO) {
            cast.player.setDeltaMovement(0, Math.min(0, cast.player.getDeltaMovement().y), 0);
            cast.player.resetFallDistance();
            if (age == 14) { cast.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, cast.eye, .8F, .7F); }
            if (age == CHANGE - WARNING) {
                CrimsonCue.send(cast, Kind.BOLT, cast.player.position(), Vec3.ZERO, 500, WARNING, CrimsonCue.JUDGMENT_BOLT);
            }
            if (age == CHANGE) { change(); }
            return true;
        }
        if (age == INTRO) {
            cast.effect(cast.player, MobEffects.DAMAGE_RESISTANCE, STORM, 1);
            SpellMotion.boost(cast, "plasma_storm", STORM, .35, List.of(Attributes.MOVEMENT_SPEED));
        }
        if ((age - INTRO) % BOLT_GAP == 0 && age < TOTAL - WARNING) { hunt(); }
        return true;
    }

    /** The great bolt falls on the caster, and the blast throws everyone around away. */
    private void change() {
        Vec3 feet = cast.player.position();
        // From here on the client draws a body of plasma instead of the player's.
        cast.effect(cast.player, MobEffects.INVISIBILITY, TOTAL - CHANGE, 0);
        cast.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, feet, 1.4F, 1.1F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), feet, .8F, 1.5F);
        LightningSpells.near(cast, feet, CHANGE_RADIUS).forEach(hit -> {
            cast.magicDamage(hit, CHANGE_DAMAGE);
            StaticCharge.add(cast, hit);
            cast.push(hit, hit.position().subtract(feet).multiply(1, 0, 1).normalize().scale(.7).add(0, .34, 0));
        });
    }

    private void hunt() {
        long now = cast.level.getGameTime();
        Vec3 center = cast.player.position();
        LivingEntity prey = LightningSpells.near(cast, center, REACH).stream()
                .filter(enemy -> hunted(enemy) && rested.getOrDefault(ElementalCombos.body(enemy).getUUID(), 0L) <= now)
                .min(Comparator.comparingInt((LivingEntity enemy) -> -StaticCharge.of(enemy))
                        .thenComparingLong(enemy -> rested.getOrDefault(ElementalCombos.body(enemy).getUUID(), 0L))).orElse(null);
        if (prey != null) {
            rested.put(ElementalCombos.body(prey).getUUID(), now + REST);
            fall(prey.position(), prey);
            return;
        }
        var random = cast.player.getRandom();
        double angle = random.nextDouble() * Math.PI * 2, distance = cast.radius(3 + random.nextDouble() * (REACH - 3));
        fall(cast.ground(center.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance)), null);
    }

    /** Villagers, animals and pets are only hunted if they carry a charge or attack the caster. */
    private boolean hunted(LivingEntity target) {
        return target instanceof Enemy || target instanceof ServerPlayer || StaticCharge.of(target) > 0
                || target instanceof com.arcanegrimoires.coliseum.ColossusPartEntity
                || target instanceof Mob mob && mob.getTarget() == cast.player;
    }

    private void fall(Vec3 spot, LivingEntity prey) {
        CrimsonCue.send(cast, Kind.BOLT, spot, Vec3.ZERO, (int) (cast.radius(BOLT_RADIUS) * 100), WARNING, CrimsonCue.STORM_BOLT);
        cast.later(WARNING + 1, age -> {
            if (age < WARNING) { return true; }
            cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, spot, 1, .8F + cast.player.getRandom().nextFloat() * .5F);
            for (var hit : LightningSpells.near(cast, spot, BOLT_RADIUS)) {
                // Its charges make the bolt that was looking for it stronger.
                float extra = prey != null && ElementalCombos.body(hit) == ElementalCombos.body(prey) ? CHARGE_DAMAGE * StaticCharge.spend(cast, hit) : 0;
                CrimsonDamage.jolt(cast, hit, DAMAGE + extra);
                Vec3 away = hit.position().subtract(spot).multiply(1, 0, 1);
                cast.push(hit, away.lengthSqr() < .01 ? new Vec3(0, .16, 0) : away.normalize().scale(.22).add(0, .16, 0));
            }
            return false;
        });
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        if (age() < TOTAL) {
            CrimsonCue.aroundCaster(cast, CrimsonCue.of(cast, Kind.STORM, cast.player.position(), cast.forward, -1, TOTAL, 0));
        }
        cast.sound(SoundEvents.BEACON_DEACTIVATE, cast.player.position(), .8F, 1.4F);
    }

    private CrimsonCue cue() {
        return CrimsonCue.of(cast, Kind.STORM, cast.player.position(), cast.forward, age(), TOTAL,
                cast.channelResult() == ChannelTrial.Result.PERFECT ? 1 : 0);
    }
}
