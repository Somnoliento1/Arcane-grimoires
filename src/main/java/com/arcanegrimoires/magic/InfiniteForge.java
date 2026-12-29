package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.SteelCue;
import com.arcanegrimoires.net.SteelCue.Kind;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dominio de la Forja Infinita. It opens without harming anyone, then marks the ground under its enemies
 * and raises a sword from every mark, and ends when a colossal sword falls on its center and splits into
 * the {@link TwinBlades}.
 */
public final class InfiniteForge {
    public static final int SLOT = 7;
    public static final double RADIUS = 20, HEART_RADIUS = 6, MARK_RADIUS = 1.5, LEASH = 32;
    public static final int OPENING = 40, PULSE = 20, PULSES = 8, MARK_DELAY = 10, MAX_MARKS = 8;
    public static final int VERDICT_READY = 60, VERDICT_FALL = 15, VERDICT = 200;
    public static final float MARK_DAMAGE = 6, HEART_DAMAGE = 40, DOMAIN_DAMAGE = 22;
    /** Whoever stands inside is slowed; it is renewed often and lasts little so it ends on the way out. */
    static final int SLOW_PERIOD = 5, SLOW_TICKS = 8, SLOW_AMPLIFIER = 1;
    /** Stages carried by the visual cue. */
    public static final int RUNNING = 0, STRUCK = 1, BROKEN = 2;
    private static final Map<ServerPlayer, InfiniteForge> ACTIVE = new IdentityHashMap<>();

    private record Mark(Vec3 point, int eruption) {}

    private final Cast cast;
    private final Vec3 center;
    private final int cooldownSlot;
    private final List<Mark> marks = new ArrayList<>();
    private int age;
    private int fallStart = -1;

    private InfiniteForge(Cast cast) {
        this.cast = cast;
        center = cast.aimGround(26);
        cooldownSlot = GrimoireHolder.of(cast.player).active * 8 + SLOT;
    }

    public static boolean isSpell(AbstractGrimoire book, int slot) {
        return slot == SLOT && book != null && "phantom_steel".equals(book.id);
    }

    public static boolean active(ServerPlayer player) { return ACTIVE.containsKey(player); }

    static int heldCooldown(ServerPlayer player) {
        var forge = ACTIVE.get(player);
        return forge == null ? -1 : forge.cooldownSlot;
    }

    public static void start(Cast cast) {
        cancel(cast.player);
        TwinBlades.stop(cast.player);
        var forge = new InfiniteForge(cast);
        ACTIVE.put(cast.player, forge);
        cast.focusVisual(forge.center);
        cast.sound(SoundEvents.ANVIL_LAND, forge.center, 1.6F, .6F);
        cast.sound(SoundEvents.BEACON_ACTIVATE, forge.center, 1.4F, .6F);
        forge.sync(RUNNING);
        cast.schedule(VERDICT + 2, forge::tick, () -> forge.close(BROKEN), true);
    }

    static void cancel(ServerPlayer player) {
        var forge = ACTIVE.get(player);
        if (forge != null) { forge.close(BROKEN); }
    }

    static void snapshot(ServerPlayer player, List<SteelCue> cues) {
        var forge = ACTIVE.get(player);
        if (forge != null && player.level() == forge.cast.level) { cues.add(forge.cue(RUNNING)); }
    }

    /** Repeating the key gives up the remaining pulses and brings the final sword down at once. */
    public static boolean pronounce(ServerPlayer player) {
        var forge = ACTIVE.get(player);
        if (forge == null || forge.fallStart >= 0) { return false; }
        if (forge.age < VERDICT_READY) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.judgment.forging");
            return false;
        }
        forge.beginFall();
        return true;
    }

    static boolean marksAt(int age) {
        return age >= OPENING && age < OPENING + PULSE * PULSES && (age - OPENING) % PULSE == 0;
    }

    private boolean tick(int scheduledAge) {
        if (ACTIVE.get(cast.player) != this) { return false; }
        age = scheduledAge;
        if (cast.player.isSpectator() || cast.player.position().distanceToSqr(center) > LEASH * LEASH) {
            ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.judgment.distance");
            close(BROKEN);
            return false;
        }
        if (age % SLOW_PERIOD == 0) { slow(); }
        if (fallStart < 0 && age == VERDICT - VERDICT_FALL) { beginFall(); }
        if (fallStart < 0 && marksAt(age)) { mark(); }
        if (age == VERDICT_READY && fallStart < 0) {
            ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.judgment.ready");
        }
        marks.removeIf(mark -> {
            if (mark.eruption > age) { return false; }
            erupt(mark.point);
            return true;
        });
        if (fallStart >= 0 && age >= fallStart + VERDICT_FALL) {
            strike();
            return false;
        }
        if (age % 20 == 0) { sync(RUNNING); }
        return true;
    }

    /** Radius covered by the ring while it opens, as it is drawn. */
    static double reach(int age) { return RADIUS * (1 - Math.pow(1 - Math.clamp(age / (double) OPENING, 0, 1), 3)); }

    private void slow() {
        for (var target : cast.enemies(center, reach(age))) {
            cast.effect(target, MobEffects.MOVEMENT_SLOWDOWN, SLOW_TICKS, SLOW_AMPLIFIER);
        }
    }

    private void mark() {
        cast.sound(SoundEvents.ANVIL_USE, center, 1.1F, .75F);
        cast.sound(SoundEvents.SMITHING_TABLE_USE, center, 1.2F, .7F);
        var targets = new ArrayList<>(cast.enemies(center, RADIUS));
        Collections.shuffle(targets, new java.util.Random(cast.visualSequence + age));
        for (LivingEntity target : targets.subList(0, Math.min(MAX_MARKS, targets.size()))) {
            Vec3 point = cast.ground(target.position());
            marks.add(new Mark(point, age + MARK_DELAY));
            SteelCue.send(cast, Kind.FORGE_MARK, point, Vec3.ZERO, MARK_DELAY, 0, 0);
        }
    }

    private void erupt(Vec3 point) {
        cast.sound(SoundEvents.TRIDENT_HIT_GROUND, point, .6F, 1.15F);
        var column = new AABB(point, point).inflate(cast.radius(MARK_RADIUS), 0, cast.radius(MARK_RADIUS)).expandTowards(0, 3, 0).expandTowards(0, -.6, 0);
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, column, cast::enemy)) {
            if (Math.hypot(target.getX() - point.x, target.getZ() - point.z) > cast.radius(MARK_RADIUS) + target.getBbWidth() / 2) { continue; }
            if (cast.damage(target, MARK_DAMAGE)) { cast.push(target, new Vec3(0, .24, 0)); }
        }
    }

    private void beginFall() {
        fallStart = age;
        cast.sound(SoundEvents.TRIDENT_RIPTIDE_3.value(), center.add(0, 12, 0), 1.5F, .5F);
        sync(RUNNING);
    }

    private void strike() {
        cast.sound(SoundEvents.BELL_BLOCK, center, 3, .5F);
        cast.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, center, 2.4F, .75F);
        cast.sound(SoundEvents.ANVIL_LAND, center, 1.8F, .5F);
        cast.particles(ParticleTypes.EXPLOSION_EMITTER, center, 1, 0, 0);
        for (var target : cast.enemies(center, RADIUS)) {
            boolean heart = target.position().distanceToSqr(center) <= cast.radiusSquared(HEART_RADIUS);
            // A sword that erupted moments ago must not absorb part of the sentence.
            target.invulnerableTime = 0;
            if (cast.damage(target, heart ? HEART_DAMAGE : DOMAIN_DAMAGE)) {
                cast.effect(target, MobEffects.MOVEMENT_SLOWDOWN, 60, 1);
            }
        }
        close(STRUCK);
        TwinBlades.plant(cast, center, cooldownSlot);
    }

    private void close(int stage) {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        marks.clear();
        sync(stage);
    }

    private void sync(int stage) { SteelCue.send(cast, Kind.FORGE, center, cast.forward, age, stage, fallStart); }

    private SteelCue cue(int stage) { return SteelCue.of(cast, Kind.FORGE, center, cast.forward, age, stage, fallStart); }
}
