package com.arcanegrimoires.magic;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public final class PhoenixMantle {
    public static final int RISE_TICKS = 16;
    public static final int TRANSFORM_TICKS = 30;
    public static final int DURATION = 35 * 20;

    private PhoenixMantle() {}

    static void start(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        data.phoenixTicks = DURATION;
        data.phoenixStartedAt = player.tickCount;
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, DURATION, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DURATION, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, DURATION, 1, false, false, true));
        ArcaneVisuals.phoenix(player);
    }

    public static boolean active(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && GrimoireHolder.of(player).phoenixTicks > 0;
    }

    public static void tick(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        if (data.phoenixTicks <= 0) { return; }
        if (!player.isAlive() || player.isSpectator()) {
            data.phoenixTicks = 0;
        } else if (data.phoenixStartedAt != player.tickCount) {
            data.phoenixTicks--;
        }
        if (data.phoenixTicks == 0) { ArcaneVisuals.phoenix(player); }
    }
}
