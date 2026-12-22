package com.arcanegrimoires.magic;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.Progression;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class TimeSpells {
    public static final int ACCELERATION_TICKS = 200;
    public static final int ACCELERATION_SUPPORT_TICKS = 100;
    static final double ACCELERATION_RADIUS = 8;
    public static final int ACCELERATION_ANIMATION_TICKS = 20;
    public static final int ACCELERATION_LIFT_TICKS = 8;
    public static final int ACCELERATION_ABSORB_TICK = 16;
    public static final int STASIS_TICKS = 80;
    private static final int STASIS_RANGE = 12;
    private static final List<Holder<MobEffect>> PARADOX_PURGE = List.of(
            MobEffects.POISON, MobEffects.WITHER, MobEffects.MOVEMENT_SLOWDOWN, MobEffects.WEAKNESS,
            MobEffects.HUNGER, MobEffects.BLINDNESS, MobEffects.CONFUSION);
    public static final int REWIND_SLOT = 1;
    public static final int SYNCHRONY_COOLDOWN_TICKS = 500;
    public static final int SYNCHRONY_RANGE = 18;

    private TimeSpells() {}

    public static void rewind(Cast c) {
        var snapshot = SpellEffects.rewindSnapshot(c.player);
        if (snapshot == null) { c.fail("Todavía no hay cinco segundos de historia en esta dimensión."); return; }
        if (!c.canPlace(c.player, snapshot.position())) { c.fail("Ese punto del pasado está bloqueado."); return; }
        if (!SpellEffects.collectRewindDrops(c.player, snapshot)) {
            c.fail("No se puede rebobinar: un objeto que soltaste ya no está disponible en el suelo.");
            return;
        }
        Vec3 origin = c.player.position();
        c.focusVisual(snapshot.position().add(0, .8, 0));
        c.player.connection.teleport(snapshot.position().x, snapshot.position().y, snapshot.position().z,
                snapshot.yaw(), snapshot.pitch());
        SpellEffects.restoreRewindState(c.player, snapshot);
        c.player.resetFallDistance();
        c.move(c.player, Vec3.ZERO);
        var data = GrimoireHolder.of(c.player);
        data.mana = Math.min(Progression.MAX_MANA, snapshot.mana());
        c.trace(origin.add(0, 0.8, 0), snapshot.position().add(0, 0.8, 0), 31);
        c.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, snapshot.position(), 0.94F, 0.72F);
    }

    /** Separate cast path: never snapshots, rewinds or emits the personal rewind's visual cue. */
    public static boolean synchronize(Cast c) {
        Chronostasis field = Chronostasis.activeOwnedBy(c.player);
        if (field == null) {
            c.fail("Sincronía Temporal requiere tu Cronostasis Absoluta activa.");
            return false;
        }
        ServerPlayer ally = c.aimedAlly(SYNCHRONY_RANGE);
        String failure = field.synchronyFailure(ally);
        if (failure != null) {
            c.fail(failure);
            return false;
        }
        if (!MagicRuntime.beginCast(c.player)) return false;
        Vec3 hand = c.player.getEyePosition().add(c.look.scale(.46)).add(c.right.scale(.34)).add(0, -.35, 0);
        field.grantSynchrony(ally, hand);
        c.sound(SoundEvents.AMETHYST_BLOCK_CHIME, ally.position(), .82F, 1.34F);
        c.sound(SoundEvents.BELL_RESONATE, ally.position(), .67F, 1.6F);
        return true;
    }

    public static void acceleration(Cast c) {
        // Sneaking is checked server-side, so the configured skill key works unchanged.
        boolean sneaking = c.player.isShiftKeyDown();
        List<ServerPlayer> allies = sneaking
                ? c.allies(c.player.position(), ACCELERATION_RADIUS).stream()
                    .filter(target -> target instanceof ServerPlayer ally && ally != c.player
                            && eligibleAccelerationAlly(ally))
                    .map(ServerPlayer.class::cast).toList()
                : List.of();
        accelerate(c.player, casterAcceleration(sneaking, !allies.isEmpty()));
        for (ServerPlayer ally : allies) {
            accelerate(ally, AccelerationMode.FULL);
            ArcaneNetwork.send(ally);
        }
        // The same authorized recipients drive the visuals; no estimates on the client.
        ArcaneVisuals.acceleration(c, allies);
        accelerationAudio(c, allies);
    }

    private static boolean eligibleAccelerationAlly(ServerPlayer ally) {
        var data = GrimoireHolder.of(ally);
        return ally.isAlive() && !ally.isSpectator() && !ally.hasDisconnected() && !ally.isChangingDimension()
                && data.assigned() && !data.binding;
    }

    enum AccelerationMode {
        FULL(ACCELERATION_TICKS, 2), SUPPORT_CASTER(ACCELERATION_SUPPORT_TICKS, 4);
        final int ticks;
        private final int divisor;
        AccelerationMode(int ticks, int divisor) {
            this.ticks = ticks;
            this.divisor = divisor;
        }
        void reducePending(int[] cooldowns) {
            for (int i = 0; i < cooldowns.length; i++) {
                // Round remaining ticks up, as before, rather than expiring a last partial tick early.
                cooldowns[i] -= cooldowns[i] / divisor;
            }
        }
    }

    static AccelerationMode casterAcceleration(boolean sneaking, boolean hasValidAllies) {
        return sneaking && hasValidAllies ? AccelerationMode.SUPPORT_CASTER : AccelerationMode.FULL;
    }

    private static void accelerate(ServerPlayer player, AccelerationMode mode) {
        SpellEffects.mark(player, SpellEffects.Mark.HASTE, mode.ticks);
        var data = GrimoireHolder.of(player);
        mode.reducePending(data.cooldowns);
    }

    /** Mechanical cadence speeds up as the hands spin, followed by the synchronized absorption chime. */
    private static void accelerationAudio(Cast c, List<ServerPlayer> allies) {
        Vec3 origin=c.player.position();
        c.sound(SoundEvents.COPPER_BULB_TURN_ON,origin,.58F,1.03F);
        MagicRuntime.scheduleWorld(c.level, ACCELERATION_ABSORB_TICK, age -> {
            int t=age+1;
            if(t==3||t==7||t==10||t==12||t==14||t==15){
                c.sound(t%2==0?SoundEvents.CHAIN_PLACE:SoundEvents.LEVER_CLICK,origin,.40F,1.05F+t*.045F);
            }
            if(t==ACCELERATION_ABSORB_TICK){
                if(c.player.isAlive()&&c.player.level()==c.level)
                    c.sound(SoundEvents.AMETHYST_BLOCK_CHIME,c.player.position(),allies.isEmpty()?.9F:.49F,1.52F);
                for(var ally:allies)if(ally.isAlive()&&!ally.hasDisconnected()&&ally.level()==c.level)
                    c.sound(SoundEvents.AMETHYST_BLOCK_CHIME,ally.position(),.86F,1.52F);
            }
            return t<ACCELERATION_ABSORB_TICK;
        });
    }

    public static void stasis(Cast c) {
        var target = c.requireTarget(STASIS_RANGE);
        if (target == null) { return; }
        if (target.getBoundingBox().distanceToSqr(c.eye) > STASIS_RANGE * STASIS_RANGE) {
            c.fail("Apuntá a un objetivo a 12 bloques o menos.");
            return;
        }
        if (SpellEffects.has(target, SpellEffects.Mark.FROZEN) || SpellEffects.wardRegistered(target, SpellEffects.Ward.STASIS)) {
            c.fail("El objetivo ya está suspendido.");
            return;
        }
        float[] stored = {0};
        target.stopRiding();
        target.stopUsingItem();
        c.move(target, Vec3.ZERO);
        c.focusVisual(target.getBoundingBox().getCenter());
        SpellEffects.mark(target, SpellEffects.Mark.FROZEN, STASIS_TICKS);
        SpellEffects.ward(target, SpellEffects.Ward.STASIS, STASIS_TICKS, (source, amount) -> {
            stored[0] = Math.min(512, stored[0] + amount);
            ArcaneVisuals.stasis(target, ArcaneVisuals.StasisStage.HIT);
            return false;
        });
        ArcaneVisuals.stasis(target, ArcaneVisuals.StasisStage.START);
        MagicRuntime.scheduleWorld(c.level, STASIS_TICKS, age -> {
            if (target.level() != c.level) { return false; }
            if (!target.isAlive()) {
                SpellEffects.clearWard(target, SpellEffects.Ward.STASIS);
                ArcaneVisuals.stasis(target, ArcaneVisuals.StasisStage.CANCEL);
                return false;
            }
            if (age + 1 < STASIS_TICKS) { return true; }
            SpellEffects.clearWard(target, SpellEffects.Ward.STASIS);
            ArcaneVisuals.stasis(target, ArcaneVisuals.StasisStage.RELEASE);
            c.sound(SoundEvents.AMETHYST_BLOCK_BREAK, target.position(), 1, 0.6F);
            if (stored[0] > 0 && c.player.isAlive() && !c.player.hasDisconnected()) {
                c.magicDamage(target, stored[0]);
            }
            return false;
        });
    }

    public static void paradox(Cast c) {
        var ally = c.aimedAlly(12);
        purify(c, c.player);
        if (ally != null) {
            c.focusVisual(ally.getBoundingBox().getCenter());
            purify(c, ally);
        }
    }

    private static void purify(Cast cast, ServerPlayer player) {
        float wounds = SpellEffects.recentInjury(player, 100, true);
        PARADOX_PURGE.forEach(player::removeEffect);
        player.heal(6 + wounds * .5F);
        ArcaneVisuals.paradox(player);
        cast.sound(SoundEvents.AMETHYST_BLOCK_CHIME, player.position(), .56F, .93F);
        cast.sound(SoundEvents.AMETHYST_BLOCK_CHIME, player.position(), .32F, 1.24F);
    }

    public static void foresight(Cast c) {
        Foresight.cast(c);
    }

    public static void erase(Cast c) {
        TemporalLoop.cast(c);
    }

    static boolean hasEternalClock(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        return "eternal_clock".equals(data.first) || "eternal_clock".equals(data.second);
    }

    static final int CHRONOSTASIS_TICKS = 200;

    public static void chronostasis(Cast c) {
        Chronostasis.cast(c);
    }
}
