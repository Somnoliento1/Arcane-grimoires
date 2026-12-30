package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class StranglingRoots {
    public static final int DURATION = 105, INTERVAL = 15;
    static final double RANGE = 9;
    static final int WEAKNESS_TICKS = 60;
    static final float DAMAGE = 3;

    static boolean drainPulse(int tick) {
        return tick > 0 && tick <= DURATION && tick % INTERVAL == 0;
    }

    static float healing(float healthLost) {
        return Math.max(0, healthLost) * .75F;
    }

    private StranglingRoots() {}

    public static int arrival(double distance) {
        return 3 + (int) Math.round(Math.clamp(distance, 0, RANGE) * .55);
    }

    static void cast(Cast cast) {
        Vec3 origin = cast.caster.position();
        cast.focusVisual(origin);
        var targets = cast.enemies(origin, RANGE);
        if (targets.isEmpty()) return;
        var woods = ThornWoodSpecies.detectBlend(cast.level, origin);
        for (LivingEntity target : targets) {
            grip(cast, target, origin, woods.at(target.getX() - origin.x).species(), DURATION);
        }
    }

    /** @param duration ticks it holds, up to DURATION: only the whole grip leaves its victim weak */
    static void grip(Cast cast, LivingEntity target, Vec3 origin, ThornWoodSpecies wood, int duration) {
        int arrival = arrival(target.position().distanceTo(origin));
        // The opening snare and traveling tendrils share the same clock.
        hold(target, 0);
        ArcaneVisuals.rootGrip(cast, target.getId(), origin, wood, 0, false);
        cast.schedule(duration, age -> {
            if (!cast.enemy(target) || target.isRemoved()) return false;
            int tick = age + 1;
            if (tick == arrival && !target.isPassenger()) {
                Vec3 raised = target.position().add(0, .14, 0);
                if (cast.canPlace(target, raised)) {
                    if (target instanceof ServerPlayer player) player.teleportTo(raised.x, raised.y, raised.z);
                    else target.setPos(raised);
                }
            }
            hold(target, DURATION - duration + tick);
            if (drainPulse(tick)) {
                float before = target.getHealth();
                cast.magicDamage(target, DAMAGE);
                float drained = Math.max(0, before - target.getHealth());
                if (drained > 0) cast.caster.heal(healing(drained));
                ArcaneVisuals.rootGrip(cast, target.getId(), origin, wood, tick, drained > 0);
                if (tick == DURATION && target.isAlive()) cast.effect(target, MobEffects.WEAKNESS, WEAKNESS_TICKS, 0);
            }
            return tick < duration && target.isAlive();
        }, () -> ArcaneVisuals.rootGrip(cast, target.getId(), origin, wood, -1, false), true);
    }

    private static void hold(LivingEntity target, int tick) {
        // Short renewable grip avoids stale movement locks on a cancelled cast.
        if (tick < DURATION) SpellEffects.mark(target, SpellEffects.Mark.ROOT_GRIP, Math.min(2, DURATION - tick));
        target.setDeltaMovement(Vec3.ZERO);
        target.resetFallDistance();
    }
}
