package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ImbueCue;
import com.arcanegrimoires.net.ImbueCue.Kind;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Puño Soberano: the caster's fist is filled with gravity, and that goes into whatever comes next. A plain blow drives the
 * enemy a block into the ground, in a scene of its own. A technique of the same grimoire comes out stronger: each of them asks here
 * with {@link #spend} once it knows that it will do something.
 */
public final class Imbue {
    /** Ticks until the fist is full, as in the Blender file, and for how long it stays so. */
    public static final int TAKE = 13, DURATION = 300;
    /** Tick of the scene in which the blow lands, in which the caster jumps back, how long the caster cannot do anything else, and the whole scene. */
    public static final int BLOW = 22, BACK = 31, BUSY = 42, SCENE = 46;
    /** Ticks that the enemy is stuck in the ground, and that it cannot see, run or hit properly. */
    public static final int NAILED = 50, DAZED = 100;
    private static final float DAMAGE = 26;
    /** Of the technique in its grimoire, so that what it fells is credited to it. */
    private static final int SLOT = 6;
    /** How far below it the ground can be, and how far away someone blind still notices others, in blocks. */
    private static final double DEPTH = 9, TOUCH = 3.5;
    /** Those with more health than this are used to worse, and do not lose sight of anyone. */
    private static final float BOSS = 150;
    private static final Map<ServerPlayer, Imbue> ACTIVE = new IdentityHashMap<>();
    /** Who sees nothing, and until when. */
    private static final Map<LivingEntity, Long> BLIND = new WeakHashMap<>();

    private final Cast cast;
    /** Whether it was rewritten by the forbidden page, and leaves a dying planet behind. */
    private final boolean dying;
    private final long start;
    private LivingEntity target;
    private Vec3 from, spot;
    private long struck;

    private Imbue(Cast cast, boolean dying) {
        this.cast = cast;
        this.dying = dying;
        start = cast.level.getGameTime();
    }

    public static void start(Cast cast) { start(cast, false); }
    static void start(Cast cast, boolean dying) {
        stop(cast.player);
        var charge = new Imbue(cast, dying);
        ACTIVE.put(cast.player, charge);
        charge.send(charge.cue(Kind.STATE, 0));
        ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.imbue.controls");
        cast.schedule(TAKE + DURATION + SCENE, charge::tick, () -> charge.finish(0), false);
    }

    public static void stop(ServerPlayer player) {
        var charge = ACTIVE.get(player);
        if (charge != null) { charge.finish(0); }
    }

    /** What someone who starts seeing this player now has missed, or null. */
    public static ImbueCue snapshot(ServerPlayer player) {
        var charge = ACTIVE.get(player);
        return charge == null || player.level() != charge.cast.level ? null : charge.target != null ? charge.blow() : charge.cue(Kind.STATE, 0);
    }

    /** Whether this player is in the middle of the blow. */
    public static boolean striking(LivingEntity player) {
        var charge = player instanceof ServerPlayer ? ACTIVE.get(player) : null;
        return charge != null && charge.target != null && charge.since() < BUSY;
    }

    /** Whether a blow is on its way to this one. */
    static boolean struck(LivingEntity victim) {
        for (var charge : ACTIVE.values()) { if (charge.target == victim && charge.since() <= BLOW) { return true; } }
        return false;
    }

    /** Whether it is on its way back, which may leave it further from the enemy than it was. */
    public static boolean retreating(ServerPlayer player) {
        var charge = ACTIVE.get(player);
        return charge != null && charge.target != null && charge.since() >= BACK;
    }

    private boolean tick(int age) {
        if (ACTIVE.get(cast.player) != this || cast.player.isSpectator()) { return false; }
        if (target != null) { return strike(since()); }
        // Something heavy lands on the hand, and closes around it piece by piece.
        if (age == 1) { cast.sound(SoundEvents.CONDUIT_ACTIVATE, cast.player.position(), .5F, .6F); }
        if (age == 6) { cast.sound(SoundEvents.MACE_SMASH_AIR, cast.player.position(), .8F, .55F); }
        if (age == 7 || age == 9 || age == 12) { cast.sound(SoundEvents.HEAVY_CORE_PLACE, cast.player.position(), 1, .5F + .05F * age / 3); }
        if (age == TAKE) {
            cast.sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, cast.player.position(), .7F, .6F);
        }
        return age < TAKE + DURATION;
    }

    private void finish(int spent) {
        if (ACTIVE.remove(cast.player, this)) { send(cue(Kind.END, spent)); }
    }

    // --- Into a technique ---

    /**
     * The next technique takes the gravity, if there is any.
     * @param at where it does its work @param reach how far around, in blocks
     */
    static boolean spend(Cast c, Vec3 at, double reach) {
        var charge = c.player == null ? null : ACTIVE.get(c.player);
        if (charge == null || charge.target != null || charge.age() < TAKE) { return false; }
        charge.finish(1);
        c.sound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, c.player.position(), .7F, .55F);
        ArcaneVisuals.imbue(c, at, new ImbueCue(Kind.WAVE, c.player.getId(), 0, 0, at, (float) reach));
        if (charge.dying) { ForbiddenForms.dyingPlanet(charge.blowing(), at); }
        return true;
    }

    // --- Into a blow ---

    /** A plain blow. @return whether it was this one, so that the ordinary one does not happen */
    public static boolean attack(ServerPlayer player, Entity entity) {
        var charge = ACTIVE.get(player);
        var victim = entity instanceof EnderDragonPart part ? part.parentMob : entity instanceof LivingEntity living ? living : null;
        if (charge == null || victim == null || charge.target != null || charge.age() < TAKE || !charge.cast.enemy(victim)) { return false; }
        charge.begin(victim);
        return true;
    }

    private void begin(LivingEntity victim) {
        var c = blowing();
        var floor = c.floorBelow(victim, DEPTH);
        if (!movable(victim) || floor.getType() == HitResult.Type.MISS || cast.player.isPassenger() || cast.player.isFallFlying() || cast.player.isSwimming()) {
            // No room for the whole scene, but the blow is the same.
            finish(1);
            hit(c, victim, victim.position());
            return;
        }
        target = victim;
        from = victim.position();
        spot = new Vec3(from.x, floor.getLocation().y, from.z);
        struck = cast.level.getGameTime();
        victim.stopRiding();
        victim.ejectPassengers();
        MagicRuntime.pin(cast.player, victim, BLOW + 2);
        cast.sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, cast.player.position(), .8F, .5F);
        send(blow());
    }

    private boolean strike(int since) {
        if (since <= BLOW && (target.isRemoved() || target.level() != cast.level || !target.isAlive())) { finish(0); return false; }
        cast.player.resetFallDistance();
        if (since <= BLOW) { bring(target, from.lerp(spot, Mth.clamp((since - 2) / 9.0, 0, 1))); }
        if (since == 8) { cast.sound(SoundEvents.MACE_SMASH_AIR, cast.player.position(), 1, .8F); }
        if (since == 18) { cast.sound(SoundEvents.PLAYER_ATTACK_SWEEP, spot, 1, .5F); }
        if (since == BLOW) { hit(blowing(), target, spot); }
        return since < SCENE;
    }

    private Cast blowing() { return new Cast(cast.player, cast.book, SLOT); }

    private void hit(Cast c, LivingEntity victim, Vec3 at) {
        c.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, at, 1.4F, .6F);
        c.sound(SoundEvents.GENERIC_EXPLODE.value(), at, .7F, .7F);
        c.sound(SoundEvents.ANVIL_LAND, at, .35F, .5F);
        nail(c, victim, at);
        victim.invulnerableTime = 0;
        c.magicDamage(victim, DAMAGE);
        if (dying) { ForbiddenForms.dyingPlanet(c, at); }
    }

    private static boolean movable(LivingEntity victim) {
        return !(victim instanceof ArmorStand) && !Weight.rooted(victim) && !Weight.carried(victim) && !BubblePrison.active(victim);
    }

    private static void bring(LivingEntity victim, Vec3 at) {
        victim.resetFallDistance();
        if (victim instanceof ServerPlayer player) {
            if (player.position().distanceToSqr(at) > .3) { player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot(), Set.of(RelativeMovement.X_ROT, RelativeMovement.Y_ROT)); }
            return;
        }
        victim.setPos(at);
        victim.setDeltaMovement(Vec3.ZERO);
    }

    // --- What it does to an enemy ---

    /** Drives an enemy a block into the ground, for a moment, and leaves it blind, slow and weak for longer. The blocks of the world are never touched, see ImbueView. */
    static void nail(Cast c, LivingEntity enemy, Vec3 at) {
        if (enemy instanceof ArmorStand || !c.enemy(enemy)) { return; }
        c.effect(enemy, MobEffects.BLINDNESS, DAZED, 0);
        c.effect(enemy, MobEffects.MOVEMENT_SLOWDOWN, DAZED, 2);
        c.effect(enemy, MobEffects.WEAKNESS, DAZED, 1);
        if (enemy instanceof Mob mob && mob.getMaxHealth() < BOSS) { BLIND.put(mob, c.level.getGameTime() + DAZED); }
        boolean stuck = !Weight.rooted(enemy) && c.player != null;
        if (stuck) {
            MagicRuntime.pin(c.player, enemy, NAILED);
            ArcaneVisuals.imbue(c, at, new ImbueCue(Kind.NAIL, c.player.getId(), 0, enemy.getId(), at, 0));
        }
        MagicRuntime.scheduleWorld(c.level, DAZED, age -> {
            if (!enemy.isAlive() || enemy.isRemoved() || enemy.level() != c.level) { return false; }
            if (stuck && age < NAILED && !Weight.carried(enemy)) { bring(enemy, at); }
            if (enemy instanceof Mob mob && mob.getTarget() != null && blind(mob, mob.getTarget())) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            return true;
        });
    }

    /** Whether this mob cannot see the other one. */
    public static boolean blind(Mob mob, LivingEntity other) {
        var until = BLIND.isEmpty() ? null : BLIND.get(mob);
        return until != null && mob.level().getGameTime() < until && mob.distanceToSqr(other) > TOUCH * TOUCH;
    }

    static void stop(ServerLevel level) {
        ACTIVE.values().removeIf(charge -> charge.cast.level == level);
        BLIND.keySet().removeIf(entity -> entity.level() == level);
    }

    private int age() { return (int) (cast.level.getGameTime() - start); }
    private int since() { return (int) (cast.level.getGameTime() - struck); }
    private ImbueCue blow() { return new ImbueCue(Kind.BLOW, cast.player.getId(), since(), target.getId(), spot, 0); }
    private ImbueCue cue(Kind kind, float value) { return new ImbueCue(kind, cast.player.getId(), age(), 0, Vec3.ZERO, value); }
    private void send(ImbueCue cue) { ArcaneVisuals.imbue(cast, cast.player.position(), cue); }
}
