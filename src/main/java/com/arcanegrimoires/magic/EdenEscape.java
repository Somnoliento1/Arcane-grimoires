package com.arcanegrimoires.magic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Moves allied occupants out of the growing trunk over a short, collision-checked route. */
final class EdenEscape {
    private static final int TICKS = 14;
    private static final double EXIT_RADIUS = 6.5;

    private final Cast cast;
    private final Vec3 center;
    private final Map<UUID, Journey> journeys = new HashMap<>();

    private record Exit(Vec3 point, boolean clearRoute) {}
    private record Journey(LivingEntity entity, Vec3 origin, Exit exit, int start) {}

    EdenEscape(Cast cast, Vec3 center) {
        this.cast = cast;
        this.center = center;
    }

    void tick(int age) {
        double top = Math.min(35, 79 * EdenTrunkCollision.growth(age));
        if (top < .12) return;
        AABB trunk = new AABB(center.add(-4.2, -.10, -4.2), center.add(4.2, top, 4.2));
        for (var ally : cast.level.getEntitiesOfClass(LivingEntity.class, trunk, this::allied)) {
            if (journeys.containsKey(ally.getUUID()) || !inside(ally, top)) continue;
            Exit exit = findExit(ally);
            if (exit != null) journeys.put(ally.getUUID(), new Journey(ally, ally.position(), exit, age));
        }
        journeys.values().removeIf(journey -> advance(journey, age));
    }

    private boolean inside(LivingEntity entity, double top) {
        var box = entity.getBoundingBox();
        double low = Math.max(0, box.minY - center.y);
        double radius = (low < 10 ? 3.34 : low < 22 ? 2.96 : 2.55) + entity.getBbWidth() * .5;
        return box.maxY > center.y && box.minY < center.y + top
                && entity.position().subtract(center).horizontalDistanceSqr() < radius * radius;
    }

    private boolean allied(LivingEntity entity) {
        return entity.isAlive() && entity.level() == cast.level && !entity.isSpectator()
                && (entity == cast.player || cast.player.isAlliedTo(entity)
                || entity instanceof ServerPlayer other && !cast.player.canHarmPlayer(other)
                || SpellEffects.alliedSummon(cast.player, entity));
    }

    private Exit findExit(LivingEntity entity) {
        Vec3 delta = entity.position().subtract(center).multiply(1, 0, 1);
        if (delta.lengthSqr() < .001) delta = cast.forward.scale(-1);
        double heading = Math.atan2(delta.z, delta.x);
        Vec3 fallback = null;
        for (int ring = 0; ring < 3; ring++) {
            for (int attempt = 0; attempt < 24; attempt++) {
                double angle = heading + ((attempt + 1) / 2) * (attempt % 2 == 0 ? -1 : 1) * Math.TAU / 24;
                double distance = Math.max(EXIT_RADIUS, 3.34 + entity.getBbWidth() * .5 + .75) + ring * 1.0;
                Vec3 exit = new Vec3(center.x + Math.cos(angle) * distance, entity.getY(), center.z + Math.sin(angle) * distance);
                Vec3 ground = cast.ground(exit);
                if (Math.abs(ground.y - exit.y) <= 1.15) exit = ground;
                for (double rise : new double[]{0, .5, 1}) {
                    Vec3 candidate = exit.add(0, rise, 0);
                    if (!cast.canPlace(entity, candidate)) continue;
                    if (fallback == null && EdenGarden.supported(cast, candidate)) fallback = candidate;
                    if (clearRoute(entity, candidate)) return new Exit(candidate, true);
                }
            }
        }
        // Real terrain can seal all radial paths. Use a supported exit without crossing solid blocks.
        return fallback == null ? null : new Exit(fallback, false);
    }

    private boolean clearRoute(LivingEntity entity, Vec3 destination) {
        Vec3 start = entity.position();
        for (int step = 1; step <= 18; step++) {
            if (!cast.canPlace(entity, start.lerp(destination, step / 18.0))) return false;
        }
        return true;
    }

    private boolean advance(Journey journey, int age) {
        var entity = journey.entity();
        if (!allied(entity)) return true;
        float progress = journey.exit().clearRoute() ? Mth.clamp((age - journey.start() + 1) / (float) TICKS, 0, 1) : 1;
        float ease = (1 - Mth.cos(progress * Mth.PI)) * .5F;
        Vec3 point = journey.origin().lerp(journey.exit().point(), ease);
        if (!cast.canPlace(entity, point)) return true;
        if (entity instanceof ServerPlayer player) {
            player.connection.teleport(point.x, point.y, point.z, player.getYRot(), player.getXRot());
        } else {
            entity.setPos(point.x, point.y, point.z);
        }
        entity.setDeltaMovement(Vec3.ZERO);
        entity.resetFallDistance();
        return progress >= 1;
    }
}
