package com.arcanegrimoires.magic;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Moves whoever the growing tree would swallow to the nearest free place, over a short, collision-checked route. */
final class EdenEscape {
    private static final int TICKS = 14;
    private static final double EXIT_RADIUS = 6.5, ROOTS = 13;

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
        // The leaves only matter while they grow. Later nobody gets inside by walking, but a teleport can.
        boolean whole = age % 5 == 0;
        double half = whole ? EdenTree.HALF + 1 : ROOTS;
        AABB reach = new AABB(center.add(-half, -.10, -half), center.add(half, whole ? EdenTree.HEIGHT : 24, half));
        for (var body : cast.level.getEntitiesOfClass(LivingEntity.class, reach, this::movable)) {
            if (journeys.containsKey(body.getUUID()) || free(body, body.position())) continue;
            Exit exit = findExit(body);
            if (exit != null) journeys.put(body.getUUID(), new Journey(body, body.position(), exit, age));
        }
        journeys.values().removeIf(journey -> advance(journey, age));
    }

    /** Whether it does not touch the tree there. */
    private boolean free(LivingEntity entity, Vec3 at) {
        return !EdenTrunkCollision.blocked(cast.level, entity.getBoundingBox().move(at.subtract(entity.position())).deflate(.02));
    }

    private boolean movable(LivingEntity entity) {
        return entity.isAlive() && !entity.isSpectator() && !entity.noPhysics && !entity.isPassenger() && !Weight.rooted(entity) && !Weight.carried(entity);
    }

    private Exit findExit(LivingEntity entity) {
        Vec3 delta = entity.position().subtract(center).multiply(1, 0, 1);
        if (entity.getY() > center.y + 24 || delta.lengthSqr() > ROOTS * ROOTS) return above(entity);
        double already = delta.length();
        if (delta.lengthSqr() < .001) delta = cast.forward.scale(-1);
        double heading = Math.atan2(delta.z, delta.x);
        Vec3 fallback = null;
        for (int ring = 0; ring < 7; ring++) {
            for (int attempt = 0; attempt < 24; attempt++) {
                double angle = heading + ((attempt + 1) / 2) * (attempt % 2 == 0 ? -1 : 1) * Math.TAU / 24;
                double distance = Math.max(already, Math.max(EXIT_RADIUS, 3.34 + entity.getBbWidth() * .5 + .75)) + ring * 1.0;
                Vec3 exit = new Vec3(center.x + Math.cos(angle) * distance, entity.getY(), center.z + Math.sin(angle) * distance);
                Vec3 ground = cast.ground(exit);
                if (Math.abs(ground.y - exit.y) <= 1.15) exit = ground;
                for (double rise : new double[]{0, .5, 1}) {
                    Vec3 candidate = exit.add(0, rise, 0);
                    if (!cast.canPlace(entity, candidate) || !free(entity, candidate)) continue;
                    if (fallback == null && EdenGarden.supported(cast, candidate)) fallback = candidate;
                    if (clearRoute(entity, candidate)) return new Exit(candidate, true);
                }
            }
        }
        // Real terrain can seal all radial paths. Use a supported exit without crossing solid blocks.
        return fallback == null ? above(entity) : new Exit(fallback, false);
    }

    /** On top of the branch or the leaves that grew there. */
    private Exit above(LivingEntity entity) {
        for (int rise = 1; rise <= 40; rise++) {
            Vec3 at = new Vec3(entity.getX(), center.y + Mth.floor(entity.getY() - center.y) + rise, entity.getZ());
            if (cast.canPlace(entity, at) && free(entity, at)) return new Exit(at, false);
        }
        return null;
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
        if (!movable(entity) || entity.level() != cast.level) return true;
        float progress = journey.exit().clearRoute() ? Mth.clamp((age - journey.start() + 1) / (float) TICKS, 0, 1) : 1;
        float ease = (1 - Mth.cos(progress * Mth.PI)) * .5F;
        Vec3 point = journey.origin().lerp(journey.exit().point(), ease);
        if (!cast.canPlace(entity, point)) return true;
        EdenHarvest.put(entity, point);
        return progress >= 1;
    }
}
