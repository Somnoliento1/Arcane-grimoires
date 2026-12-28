package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.WindEffect;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class HurricaneLance {
    static final int FLIGHT = 70, COMPRESSION = 6;
    private static final double SPEED = 1.35, REACH = 3.5;
    private static final ResourceKey<DamageType> PRESSURE =
            ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id("lance_pressure"));
    private static final Map<ServerPlayer, HurricaneLance> ACTIVE = new IdentityHashMap<>();

    private final Cast c;
    private final DamageSource pressure;
    private final Map<UUID, LivingEntity> caught = new LinkedHashMap<>();
    private final Set<UUID> struck = new HashSet<>();
    private Vec3 focus, forward;
    private int remaining = -1;
    private boolean requested;

    private HurricaneLance(Cast c) {
        this.c = c;
        pressure = new DamageSource(c.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(PRESSURE), c.player, c.player);
    }

    static void start(Cast c) {
        if (c.player.isPassenger()) {
            c.fail("message.arcane_grimoires.lance.dismount");
            return;
        }
        if (c.player.isFallFlying()) c.player.stopFallFlying();
        var lance = new HurricaneLance(c);
        ACTIVE.put(c.player, lance);
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), c.player.position(), 1.1F, .86F);
        lance.tick(0);
        c.schedule(FLIGHT + COMPRESSION, age -> lance.tick(age + 1), lance::end, false);
    }

    public static boolean detonate(ServerPlayer player) {
        var lance = ACTIVE.get(player);
        if (lance == null) return false;
        lance.requested = true;
        return true;
    }

    private boolean valid(LivingEntity e) {
        return !e.isRemoved() && c.enemy(e) && !c.allied(e) && !(e instanceof Player p && p.isCreative());
    }

    static boolean inFront(Vec3 delta, Vec3 direction) {
        return delta.lengthSqr() <= REACH * REACH && delta.dot(direction) > 0;
    }

    private boolean tick(int age) {
        var player = c.player;
        if (player.isSpectator() || player.isPassenger() || SpellEffects.frozenBeforeAction(player)) return false;
        player.resetFallDistance();
        SpellEffects.mark(player, SpellEffects.Mark.LANCE_FALL, 40);
        Vec3 center = player.getBoundingBox().getCenter();
        caught.values().removeIf(e -> !valid(e));
        if (remaining < 0) {
            Vec3 direction = player.getLookAngle().normalize();
            if (age < FLIGHT && !requested) {
                if (age % 5 == 0) ArcaneVisuals.wind(player, WindEffect.LANCE, center, direction);
                c.move(player, direction.scale(SPEED));
                c.particles(ParticleTypes.GUST, center.subtract(direction.scale(1.1)), 16, .77, .14);
                for (var e : c.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(REACH))) {
                    if (caught.containsKey(e.getUUID()) || !valid(e)) continue;
                    Vec3 point = e.getBoundingBox().getCenter();
                    if (!inFront(point.subtract(center), direction) || c.clip(center, point).distanceToSqr(point) > .001) continue;
                    caught.put(e.getUUID(), e);
                    // A temporary change of team can release a foe, but never resets its impact.
                    if (struck.add(e.getUUID())) c.piercingDamage(e, 16, pressure);
                    c.fx(point, 10);
                }
                // Lead by one movement tick so the victims ride ahead of the moving tip.
                gather(ahead(center, direction, 2.35 + SPEED), false);
                return true;
            }
            remaining = COMPRESSION;
            focus = ahead(center, direction, 2.35);
            forward = Vec3.directionFromRotation(0, player.getYRot());
            ArcaneVisuals.wind(player, WindEffect.COMPRESS, focus, direction);
            c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, focus, .9F, .65F);
        }
        c.move(player, Vec3.ZERO);
        if (remaining-- > 0) {
            gather(focus, true);
            c.particles(ParticleTypes.SMALL_GUST, focus, 12, .7, .05);
            return true;
        }
        int index = 0;
        for (var e : caught.values()) {
            c.piercingDamage(e, 6, pressure);
            if (e.isAlive()) c.move(e, fan(forward, index, caught.size()));
            index++;
        }
        ArcaneVisuals.wind(player, WindEffect.LANCE_BURST, focus, forward);
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), focus, 1.4F, .7F);
        c.particles(ParticleTypes.GUST, focus, 24, 1.4, .33);
        return false;
    }

    private Vec3 ahead(Vec3 origin, Vec3 direction, double distance) {
        Vec3 clipped = c.clip(origin, origin.add(direction.scale(distance)));
        double reach = origin.distanceTo(clipped);
        return origin.add(direction.scale(reach < distance - .001 ? Math.max(0, reach - .45) : distance));
    }

    private void gather(Vec3 point, boolean compress) {
        for (var e : caught.values()) {
            if (!e.isAlive()) continue;
            Vec3 delta = point.subtract(e.getBoundingBox().getCenter());
            double limit = compress ? 1.65 : 2.65;
            e.resetFallDistance();
            c.move(e, delta.scale(Math.min(compress ? .75 : .94, limit / Math.max(.01, delta.length()))));
        }
    }

    static Vec3 fan(Vec3 forward, int index, int count) {
        double angle = count <= 1 ? 0 : (index / (count - 1.0) - .5) * Math.toRadians(160);
        return forward.yRot((float) angle).scale(.82).add(0, .34, 0);
    }

    private void end() {
        if (!ACTIVE.remove(c.player, this) || !c.validCaster()) return;
        if (focus == null) ArcaneVisuals.wind(c.player, WindEffect.LANCE_END, c.player.position(), Vec3.ZERO);
    }
}
