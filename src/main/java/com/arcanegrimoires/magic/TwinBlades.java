package com.arcanegrimoires.magic;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.mixin.InvulnerabilityWindow;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.SteelCue;
import com.arcanegrimoires.net.SteelCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The two swords left by the final blow of the Forja Infinita. Once taken they orbit their wielder, sweep in
 * turns after every attack, stop some of the hits received, and leave as a drill when their time is over.
 * Everything is timed with the ability's own counter, so being frozen pauses the swords as a whole.
 */
public final class TwinBlades {
    public enum State {
        PLANTED(160), BINDING(15), ORBIT(300), RISE(15), CHARGE(30), LAUNCH(30), RELEASE(15), CLOSED(0);

        public final int ticks;
        State(int ticks) { this.ticks = ticks; }

        public boolean finale() { return this == RISE || this == CHARGE || this == LAUNCH || this == RELEASE; }
    }

    /** The key that brings the sentence forward must not also take the swords. */
    public static final int KEY_GRACE = 10;
    public static final int WARNING = 260;
    public static final double BIND_RANGE = 32;

    public static final int SWING_INTERVAL = 6, SWING_HIT = 3, EXTRA_TARGETS = 4;
    public static final float SWING_SCALE = 1.35F, EXTRA_SCALE = .75F, ARMOR_KEPT = .75F;
    public static final double EXTRA_REACH = 2.5, SWING_HALF_ANGLE = 55;

    public static final float GUARD_CHANCE = .35F;
    public static final int GUARD_COOLDOWN = 40, GUARD_TICKS = 5;

    public static final float FINALE_DAMAGE = 60;
    public static final double FINALE_RADIUS = 3, FINALE_SPEED = 1, FINALE_TURN = 3, FINALE_MAX_DOWN = 35;
    public static final double FINALE_HEIGHT = 2.9, FINALE_SIDE = .55, FINALE_AIM = 30;

    private static final Map<ServerPlayer, TwinBlades> ACTIVE = new IdentityHashMap<>();

    private final Cast cast;
    private final ServerPlayer player;
    private final Vec3 center;
    private final int cooldownSlot;
    private State state = State.PLANTED;
    private int clock, stateStart;

    private int turn;
    private int swingStart = -SWING_INTERVAL, swinging;
    private boolean swingPending;
    private float swingStrength, swingBase;
    private LivingEntity swingTarget;
    private int guardReady;

    private Vec3 tip = Vec3.ZERO, heading = Vec3.ZERO;
    private final List<Set<Integer>> pierced = List.of(new HashSet<>(), new HashSet<>());
    private FinaleTunnel tunnel;

    private TwinBlades(Cast cast, Vec3 center, int cooldownSlot) {
        this.cast = cast;
        this.player = cast.player;
        this.center = center;
        this.cooldownSlot = cooldownSlot;
    }

    static void plant(Cast cast, Vec3 center, int cooldownSlot) {
        stop(cast.player);
        var blades = new TwinBlades(cast, center, cooldownSlot);
        ACTIVE.put(cast.player, blades);
        ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.twin.bind");
        blades.sync();
        int total = 2;
        for (State state : State.values()) { total += state.ticks; }
        cast.schedule(total, age -> blades.tick(), blades::finish, true);
    }

    public static boolean active(ServerPlayer player) { return ACTIVE.containsKey(player); }

    /** From the moment they are taken until they leave: Arsenal del Rey cannot be open at the same time. */
    static boolean linked(ServerPlayer player) {
        var blades = ACTIVE.get(player);
        return blades != null && blades.state != State.PLANTED && blades.state != State.RELEASE;
    }

    /** The cooldown of the domain waits at its full value until the swords are gone. */
    public static int heldCooldown(ServerPlayer player) {
        var blades = ACTIVE.get(player);
        return blades == null ? InfiniteForge.heldCooldown(player) : blades.cooldownSlot;
    }

    static void stop(ServerPlayer player) {
        var blades = ACTIVE.get(player);
        if (blades != null) { blades.finish(); }
    }

    static void snapshot(ServerPlayer player, List<SteelCue> cues) {
        var blades = ACTIVE.get(player);
        if (blades != null && player.level() == blades.cast.level) { cues.add(blades.cue()); }
    }

    /** Repeating the key takes the planted swords; afterwards it only tells how long they will stay. */
    public static boolean press(ServerPlayer player) {
        var blades = ACTIVE.get(player);
        if (blades == null) { return false; }
        if (blades.state == State.ORBIT) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.twin.time", String.format(java.util.Locale.ROOT, "%.1f",
                    (State.ORBIT.ticks - blades.age()) / 20.0));
            return false;
        }
        if (blades.state != State.PLANTED || blades.age() < KEY_GRACE) { return false; }
        if (player.position().distanceToSqr(blades.center) > BIND_RANGE * BIND_RANGE) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.twin.distance");
            return false;
        }
        RoyalArsenal.stop(player);
        blades.enter(State.BINDING);
        blades.cast.sound(SoundEvents.TRIDENT_RETURN, blades.center, 1.4F, .6F);
        blades.cast.sound(SoundEvents.TRIDENT_RETURN, player.position(), 1, .8F);
        return true;
    }

    private int age() { return clock - stateStart; }

    private void enter(State next) {
        state = next;
        stateStart = clock;
        sync();
    }

    private boolean tick() {
        if (ACTIVE.get(player) != this) { return false; }
        var data = GrimoireHolder.of(player);
        if (player.isSpectator() || data.binding || !data.assigned()) {
            finish();
            return false;
        }
        clock++;
        if (swingPending && clock >= swingStart + SWING_HIT) { sweep(); }
        if (state == State.ORBIT && age() == WARNING) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.twin.launch");
            cast.sound(SoundEvents.BELL_BLOCK, player.position(), 1.2F, 1.4F);
        }
        if (state == State.LAUNCH && !fly()) {
            release();
            return true;
        }
        if (state == State.CHARGE && age() % 6 == 0) {
            cast.sound(SoundEvents.PLAYER_ATTACK_SWEEP, player.getEyePosition(), .7F, .6F + age() * .04F);
        }
        if (age() >= state.ticks) { advance(); }
        else if (clock % 20 == 0) { sync(); }
        return ACTIVE.get(player) == this;
    }

    private void advance() {
        switch (state) {
            case BINDING -> {
                SpellEffects.ward(player, SpellEffects.Ward.TWIN_BLADES, Integer.MAX_VALUE / 2, this::allow);
                enter(State.ORBIT);
                cast.sound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), player.position(), 1, 1.2F);
            }
            case ORBIT -> {
                SpellEffects.clearWard(player, SpellEffects.Ward.TWIN_BLADES);
                swingPending = false;
                enter(State.RISE);
                cast.sound(SoundEvents.TRIDENT_RIPTIDE_1.value(), player.position(), 1.2F, .7F);
            }
            case RISE -> enter(State.CHARGE);
            case CHARGE -> launch();
            case LAUNCH -> release();
            default -> finish();
        }
    }

    // ---------------------------------------------------------------- sweeps

    /** One request per click of the wielder, sent just before the ordinary attack it goes with. */
    public static void swing(ServerPlayer player) {
        var blades = ACTIVE.get(player);
        if (blades == null || blades.state != State.ORBIT || ThornBeast.active(player)
                || blades.clock - blades.swingStart < SWING_INTERVAL) { return; }
        blades.swingStart = blades.clock;
        blades.swingPending = true;
        blades.swingStrength = player.getAttackStrengthScale(.5F);
        blades.swingBase = -1;
        blades.swingTarget = null;
        blades.swinging = blades.turn;
        blades.turn = otherBlade(blades.turn);
        blades.cast.sound(SoundEvents.PLAYER_ATTACK_SWEEP, player.getEyePosition(), 1, .65F + .1F * blades.swinging);
        SteelCue.sendAroundCaster(blades.cast, SteelCue.of(blades.cast, Kind.TWIN_SWING, player.position(), Vec3.ZERO,
                blades.swinging, blades.turn, 0));
    }

    public static int otherBlade(int blade) { return 1 - blade; }

    /** Notes what the ordinary hit was worth, critical and enchantments included. The first one is the aimed enemy. */
    static void recordHit(LivingEntity target, DamageSource source, float amount) {
        if (!source.is(DamageTypes.PLAYER_ATTACK) || !(source.getEntity() instanceof ServerPlayer player)) { return; }
        var blades = ACTIVE.get(player);
        if (blades != null && blades.swingPending && blades.swingTarget == null) {
            blades.swingTarget = target;
            blades.swingBase = amount;
        }
    }

    private void sweep() {
        swingPending = false;
        if (state != State.ORBIT || !SpellEffects.canAttack(player)) { return; }
        double reach = player.entityInteractionRange() + EXTRA_REACH;
        Vec3 eye = player.getEyePosition();
        LivingEntity main = swingTarget;
        if (main == null) { main = cast.aimedEnemy(eye, cast.clip(eye, eye.add(player.getLookAngle().scale(reach))), .3); }
        var others = cast.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach + 1),
                target -> threat(target) && inArc(target, eye, reach));
        others.sort(Comparator.comparingDouble(player::distanceToSqr));
        if (main == null && !others.isEmpty()) { main = others.getFirst(); }
        if (main == null) { return; }
        others.remove(main);
        float damage = (swingTarget == null ? ordinaryDamage(main) : swingBase) * SWING_SCALE;
        cut(main, damage);
        for (var target : others.subList(0, Math.min(EXTRA_TARGETS, others.size()))) { cut(target, damage * EXTRA_SCALE); }
    }

    private void cut(LivingEntity target, float damage) {
        if (cast.piercingDamage(target, damage, SteelDamage.source(cast.level, SteelDamage.TWIN_BLADES, player))) {
            cast.fx(target.getBoundingBox().getCenter(), 8);
            cast.sound(SoundEvents.TRIDENT_HIT, target.position(), .6F, 1.2F);
        }
    }

    /** What an ordinary attack would have been worth when the enemy is only within reach of the sword. */
    private float ordinaryDamage(LivingEntity target) {
        var source = player.damageSources().playerAttack(player);
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float enchanted = EnchantmentHelper.modifyDamage(cast.level, player.getWeaponItem(), target, source, damage) - damage;
        return SpellEffects.critical(source, charged(damage, enchanted, swingStrength));
    }

    /** A hurried click loses damage exactly like an ordinary attack. */
    static float charged(float damage, float enchanted, float strength) {
        return damage * (.2F + strength * strength * .8F) + enchanted * strength;
    }

    private boolean inArc(LivingEntity target, Vec3 eye, double reach) {
        var box = target.getBoundingBox();
        Vec3 near = new Vec3(Math.clamp(eye.x, box.minX, box.maxX), Math.clamp(eye.y, box.minY, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ));
        return near.distanceToSqr(eye) <= reach * reach && inArc(player.getYRot(), box.getCenter().subtract(eye)) && player.hasLineOfSight(target);
    }

    static boolean inArc(float yaw, Vec3 offset) {
        Vec3 flat = offset.multiply(1, 0, 1);
        return flat.lengthSqr() < .25 || flat.normalize().dot(Vec3.directionFromRotation(0, yaw)) >= Math.cos(Math.toRadians(SWING_HALF_ANGLE));
    }

    /** Villagers, animals and pets only suffer the sweep when they are the ones being aimed at. */
    private boolean threat(LivingEntity target) {
        return cast.enemy(target) && (target instanceof Enemy || target instanceof ServerPlayer
                || target instanceof Mob mob && mob.getTarget() == player);
    }

    // ---------------------------------------------------------------- interception

    private boolean allow(DamageSource source, float amount) {
        if (state != State.ORBIT || clock < guardReady || !stoppable(source) || !wouldHurt(source, amount)
                || player.getRandom().nextFloat() >= GUARD_CHANCE) { return true; }
        guardReady = clock + GUARD_COOLDOWN;
        // The sword that is not attacking, now or next.
        int blade = clock - swingStart < SWING_INTERVAL ? otherBlade(swinging) : otherBlade(turn);
        Vec3 origin = source.getSourcePosition();
        Vec3 side = origin == null ? Vec3.ZERO : origin.subtract(player.position()).multiply(1, 0, 1).normalize();
        if (side.lengthSqr() < .5) { side = Vec3.directionFromRotation(0, player.getYRot()); }
        cast.sound(SoundEvents.SHIELD_BLOCK, player.position(), 1, .8F);
        cast.sound(SoundEvents.ANVIL_PLACE, player.position(), .5F, 1.8F);
        SteelCue.sendAroundCaster(cast, SteelCue.of(cast, Kind.TWIN_GUARD, player.position(), side, blade, 0, 0));
        return false;
    }

    /** Hits with someone behind them and loose projectiles; never the environment nor explosions. */
    private boolean stoppable(DamageSource source) {
        return source.getEntity() != player && (source.getEntity() != null || source.is(DamageTypeTags.IS_PROJECTILE))
                && !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypeTags.IS_FALL)
                && !source.is(DamageTypeTags.IS_DROWNING) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !source.is(SteelDamage.ORBITING_SWORDS);
    }

    /** The game also asks about hits that the invulnerability window or a shield are about to discard. */
    private boolean wouldHurt(DamageSource source, float amount) {
        if (amount <= 0 || player.getAbilities().invulnerable || player.isInvulnerableTo(source)
                || player.isDamageSourceBlocked(source)) { return false; }
        return source.is(DamageTypeTags.BYPASSES_COOLDOWN)
                || !absorbed(player.invulnerableTime, amount, ((InvulnerabilityWindow) player).arcane$getLastHurt());
    }

    static boolean absorbed(int invulnerableTime, float amount, float lastHurt) { return invulnerableTime > 10 && amount <= lastHurt; }

    // ---------------------------------------------------------------- finale

    /**
     * Direction from the swords to what the wielder is looking at, never steeply down.
     * Looking straight down leaves no heading of its own, so the pitch stops a little before.
     */
    public static Vec3 aim(Vec3 from, Vec3 eye, float pitch, float yaw, double distance) {
        return limitDown(eye.add(Vec3.directionFromRotation(Math.min(pitch, 80), yaw).scale(distance)).subtract(from));
    }

    static Vec3 limitDown(Vec3 direction) {
        Vec3 unit = direction.normalize();
        double lowest = -Math.sin(Math.toRadians(FINALE_MAX_DOWN));
        if (unit.y >= lowest) { return unit; }
        double flat = unit.horizontalDistance();
        if (flat < 1.0E-4) { return unit; }
        double scale = Math.cos(Math.toRadians(FINALE_MAX_DOWN)) / flat;
        return new Vec3(unit.x * scale, lowest, unit.z * scale);
    }

    private Vec3 aimFrom(Vec3 from, double distance) {
        return aim(from, player.getEyePosition(), player.getXRot(), player.getYRot(), distance);
    }

    private void launch() {
        tip = player.position().add(0, FINALE_HEIGHT, 0);
        heading = aimFrom(tip, FINALE_AIM);
        tunnel = new FinaleTunnel(player);
        enter(State.LAUNCH);
        cast.sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), tip, 2, .7F);
        cast.sound(SoundEvents.TRIDENT_THROW.value(), tip, 2, .5F);
    }

    /** One block forward; false when the next stretch of the world is not loaded. */
    private boolean fly() {
        if (age() > 1) {
            Vec3 wanted = aimFrom(tip, Math.max(FINALE_AIM, tip.distanceTo(player.getEyePosition()) + 8));
            heading = limitDown(BladeStorm.steer(heading, wanted, FINALE_TURN)).normalize();
        }
        Vec3 next = tip.add(heading.scale(FINALE_SPEED));
        if (!FinaleTunnel.loaded(cast.level, next)) { return false; }
        tunnel.carve(tip, next);
        Vec3 right = heading.cross(new Vec3(0, 1, 0)).normalize().scale(FINALE_SIDE);
        var near = cast.level.getEntitiesOfClass(LivingEntity.class,
                new AABB(tip, next).inflate(cast.radius(FINALE_RADIUS) + FINALE_SIDE), cast::enemy);
        for (int blade = 0; blade < 2; blade++) {
            Vec3 offset = right.scale(blade == 0 ? -1 : 1), at = next.add(offset);
            for (var target : near) {
                var box = target.getBoundingBox();
                Vec3 close = new Vec3(Math.clamp(at.x, box.minX, box.maxX), Math.clamp(at.y, box.minY, box.maxY), Math.clamp(at.z, box.minZ, box.maxZ));
                if (close.distanceToSqr(at) <= cast.radiusSquared(FINALE_RADIUS) && pierced.get(blade).add(target.getId())) {
                    cast.spectralDamage(target, FINALE_DAMAGE);
                }
            }
        }
        tip = next;
        if (age() % 3 == 0) { cast.sound(SoundEvents.TRIDENT_HIT_GROUND, tip, 1.1F, .7F); }
        SteelCue.send(cast, Kind.TWIN_FINALE, tip, heading, age(), 0, 0);
        return true;
    }

    private void release() {
        enter(State.RELEASE);
        cast.sound(SoundEvents.TRIDENT_HIT_GROUND, tip, 1.6F, .6F);
        cast.sound(SoundEvents.ANVIL_LAND, tip, 1, 1.4F);
    }

    // ---------------------------------------------------------------- state

    /** The single way out: end of the finale, planted swords nobody took, death, disconnection or change of dimension. */
    private void finish() {
        if (!ACTIVE.remove(player, this)) { return; }
        SpellEffects.clearWard(player, SpellEffects.Ward.TWIN_BLADES);
        swingPending = false;
        state = State.CLOSED;
        stateStart = clock;
        sync();
        if (!player.hasDisconnected()) { ArcaneNetwork.send(player); }
    }

    private Vec3 anchor() {
        return state == State.PLANTED || state == State.BINDING || state == State.CLOSED ? center
                : state == State.LAUNCH || state == State.RELEASE ? tip : player.position();
    }

    private void sync() {
        var cue = cue();
        SteelCue.send(cast, cue.kind(), cue.point(), cue.other(), cue.a(), cue.b(), cue.c());
    }

    private SteelCue cue() {
        Vec3 other = state == State.LAUNCH || state == State.RELEASE ? heading : cast.forward;
        return SteelCue.of(cast, Kind.TWIN_STATE, anchor(), other, state.ordinal(), age(), turn);
    }
}
