package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.SteelCue;
import com.arcanegrimoires.net.SteelCue.Kind;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** The short abilities of Acero Fantasmal; the sustained ones have their own classes. */
public final class SteelSpells {
    public static final double DAGGER_SPEED = 4, DAGGER_RANGE = 48;
    public static final double STEP_RANGE = 30;
    public static final int STEP_FLIGHT = 6;
    public static final int GUILLOTINE_DELAY = 9, GUILLOTINE_FLIGHT = 15;
    public static final double GUILLOTINE_HEIGHT = 14, GUILLOTINE_RADIUS = 3;
    public static final int GUILLOTINE_SLOW_TICKS = 60, GUILLOTINE_SLOW_AMPLIFIER = 3;
    public static final double HORIZON_RANGE = 25, HORIZON_WIDTH = 3.8;
    public static final int HORIZON_TICKS = 18;
    public static final float HORIZON_DAMAGE = 30;

    private SteelSpells() {}

    /** Ends every sustained ability of the player: death, disconnection or change of dimension. */
    public static void stop(ServerPlayer player) {
        SwordDance.stop(player);
        BladeStorm.stop(player);
        RoyalArsenal.stop(player);
        InfiniteForge.cancel(player);
        TwinBlades.stop(player);
    }

    /** What someone who starts seeing this player now has missed. */
    public static List<SteelCue> snapshots(ServerPlayer player) {
        var cues = new ArrayList<SteelCue>(5);
        SwordDance.snapshot(player, cues);
        BladeStorm.snapshot(player, cues);
        RoyalArsenal.snapshot(player, cues);
        InfiniteForge.snapshot(player, cues);
        TwinBlades.snapshot(player, cues);
        return cues;
    }

    public static void dagger(Cast c) {
        // The client draws each step as it is resolved, so the model is always where the projectile really is.
        c.tracedProjectile(c.eye, c.look, DAGGER_SPEED, DAGGER_RANGE, .23, hit -> {
            c.damage(hit, 10);
            c.fx(hit.position().add(0, .8, 0), 13);
        }, (step, from, to, struck) -> {
            SteelCue.send(c, Kind.DAGGER, from, to, step, struck ? 1 : 0, 0);
            if (struck) { c.sound(SoundEvents.TRIDENT_HIT, to, .55F, 1.75F); }
        });
        c.sound(SoundEvents.TRIDENT_THROW.value(), c.eye, .75F, 1.6F);
    }

    public static void swordStep(Cast c) {
        Vec3 end = c.aim(STEP_RANGE);
        if (end.distanceTo(c.eye) >= STEP_RANGE - .02) { c.fail("message.arcane_grimoires.blade.surface"); return; }
        if (landing(c, end) == null) { c.fail("message.arcane_grimoires.blade.space"); return; }
        SteelCue.send(c, Kind.STEP, end, c.eye, STEP_FLIGHT, 0, 0);
        c.sound(SoundEvents.TRIDENT_THROW.value(), c.eye, .8F, 1.05F);
        c.later(STEP_FLIGHT + 1, age -> {
            if (age < STEP_FLIGHT) { return true; }
            c.sound(SoundEvents.TRIDENT_HIT_GROUND, end, .9F, .82F);
            // Something may have closed the gap while the sword was in the air.
            Vec3 feet = landing(c, end);
            if (feet == null || !c.blink(feet)) {
                ArcaneNetwork.tell(c.player, "message.arcane_grimoires.blade.refund");
                SpellEffects.refundMana(c.player, com.arcanegrimoires.mob.YetiMantle.manaCost(c.player, c.book, c.book.spells.get(1)));
                return false;
            }
            c.fx(feet.add(0, .65, 0), 30);
            c.sound(SoundEvents.ENDERMAN_TELEPORT, feet, .8F, 1.56F);
            var nearby = c.enemies(end, SwordStepHook.ENEMY_RADIUS).stream()
                    .min(Comparator.comparingDouble(enemy -> enemy.position().distanceToSqr(end))).orElse(null);
            SwordStepHook.HOOKS.forEach(hook -> hook.onSwordPlanted(c, end, nearby));
            return false;
        });
    }

    private static Vec3 landing(Cast c, Vec3 end) {
        Vec3 feet = end.subtract(c.look.scale(.52)).add(0, -1.47, 0);
        if (c.canPlace(c.player, feet)) { return feet; }
        feet = c.ground(end.subtract(c.look.scale(1.13)));
        return c.canPlace(c.player, feet) ? feet : null;
    }

    public static void guillotine(Cast c) {
        var target = c.target(28);
        Vec3 center = target == null ? c.ground(c.aim(28)) : target.position();
        c.focusVisual(center);
        SteelCue.send(c, Kind.GUILLOTINE, center, c.forward, GUILLOTINE_DELAY, GUILLOTINE_FLIGHT, 0);
        c.sound(SoundEvents.CHAIN_PLACE, center, 1.2F, .62F);
        int fall = GUILLOTINE_DELAY + GUILLOTINE_FLIGHT;
        c.later(fall + 1, age -> {
            if (age == GUILLOTINE_DELAY) { c.sound(SoundEvents.CHAIN_BREAK, center.add(0, 4, 0), 1.3F, .7F); }
            if (age == fall) { behead(c, center); }
            return true;
        });
    }

    static void behead(Cast c, Vec3 center) {
        c.sound(SoundEvents.TRIDENT_HIT_GROUND, center, .8F, .7F);
        c.sound(SoundEvents.ANVIL_LAND, center, .45F, .8F);
        c.particles(ParticleTypes.CRIT, center, 17, .56, .1);
        for (var hit : c.enemies(center, GUILLOTINE_RADIUS)) {
            if (c.damage(hit, 17)) {
                c.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, GUILLOTINE_SLOW_TICKS, c.player == null ? 1 : GUILLOTINE_SLOW_AMPLIFIER);
            }
            c.push(hit, new Vec3(0, .25, 0));
        }
    }

    /** Distance covered by the cut when the server resolves the given tick. */
    public static double horizonReach(double age) {
        return Math.clamp(age, 0, HORIZON_TICKS - 1) * HORIZON_RANGE / (HORIZON_TICKS - 1);
    }

    public static void horizon(Cast c) {
        var hits = new HashSet<Integer>();
        Vec3 end = c.clip(c.eye, c.eye.add(c.look.scale(HORIZON_RANGE)));
        SteelCue.send(c, Kind.SLASH, c.eye, c.look, HORIZON_TICKS, (int) Math.round(end.distanceTo(c.eye) * 100), 0);
        c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, c.eye, 1.4F, .5F);
        c.sound(SoundEvents.TRIDENT_RETURN, c.eye, 1.1F, 1.8F);
        c.sound(SoundEvents.ANVIL_PLACE, c.eye, .28F, 2F);
        c.later(HORIZON_TICKS, age -> {
            Vec3 point = c.eye.add(c.look.scale(horizonReach(age)));
            if (c.clip(c.eye, point).distanceToSqr(point) > .05) { return false; }
            for (var hit : c.enemies(point, HORIZON_WIDTH)) {
                if (hits.add(hit.getId())) { c.magicDamage(hit, HORIZON_DAMAGE); }
            }
            return true;
        });
    }
}
