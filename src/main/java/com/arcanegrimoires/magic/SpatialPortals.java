package com.arcanegrimoires.magic;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class SpatialPortals {
    private record Pair(Vec3 a, Vec3 b, Vec3 direction) {}
    record Transit(Vec3 crossing, Vec3 exit) {}
    private static final Map<ServerLevel, List<Pair>> ACTIVE = new IdentityHashMap<>();

    private SpatialPortals() {}

    static void open(Cast c, Vec3 a, Vec3 b) {
        var portals = ACTIVE.computeIfAbsent(c.level, ignored -> new ArrayList<>());
        var pair = new Pair(a, b, c.forward);
        portals.add(pair);
        Map<Integer, Integer> used = new HashMap<>();
        MagicRuntime.schedule(c.player, 300, age -> {
            if (age % 4 == 0) {
                outline(c, pair.a, pair.direction, 0.96);
                outline(c, pair.b, pair.direction, 0.96);
            }
            cross(c, pair.a, pair.b, pair.direction, used, age);
            cross(c, pair.b, pair.a, pair.direction.scale(-1), used, age);
            used.values().removeIf(end -> end <= age);
            return true;
        }, () -> {
            portals.remove(pair);
            if (portals.isEmpty()) { ACTIVE.remove(c.level); }
        });
    }

    static void outline(Cast c, Vec3 point, Vec3 direction, double radius) {
        Vec3 cross = new Vec3(-direction.z, 0, direction.x);
        for (int i = 0; i < 18; i++) {
            double a = Math.PI * 2 * i / 18;
            c.fx(point.add(cross.scale(Math.cos(a) * radius)).add(0, Math.sin(a) * radius * 1.14, 0), 1);
        }
    }

    private static void cross(Cast c, Vec3 entry, Vec3 exit, Vec3 direction, Map<Integer, Integer> used, int age) {
        var box = new AABB(entry, entry).inflate(0.96, 1.16, 0.96);
        for (var entity : c.level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box, entity -> !entity.isSpectator()
                && (entity instanceof net.minecraft.world.entity.LivingEntity || entity instanceof net.minecraft.world.entity.projectile.Projectile))) {
            if (used.getOrDefault(entity.getId(), -1) > age || entity.isPassenger() || entity.isVehicle()) { continue; }
            Vec3 center = entity.getBoundingBox().getCenter();
            if (center.distanceToSqr(entry) > 0.92 || Math.abs(center.subtract(entry).dot(direction)) > 0.54) { continue; }
            Vec3 ahead = exit.add(direction.scale(1.05)).add(0, entity.getY() - center.y, 0);
            if (!c.canPlace(entity, ahead)) { continue; }
            Vec3 motion = entity.getDeltaMovement();
            SpellMotion.teleport(entity, ahead);
            c.move(entity, motion);
            used.put(entity.getId(), age + 12);
            c.fx(entry, 11);
            c.fx(exit, 11);
        }
    }

    static Transit route(ServerLevel level, Vec3 start, Vec3 end, Vec3 velocity) {
        var pairs = ACTIVE.get(level);
        if (pairs == null) { return null; }
        double nearest = Double.POSITIVE_INFINITY;
        Vec3 destination = null;
        for (Pair pair : pairs) {
            double first = crossing(start, end, pair.a, pair.direction);
            double second = crossing(start, end, pair.b, pair.direction);
            if (first < nearest) { nearest = first; destination = pair.b; }
            if (second < nearest) { nearest = second; destination = pair.a; }
        }
        return destination == null ? null : new Transit(start.lerp(end, nearest), destination.add(velocity.normalize().scale(1.04)));
    }

    static double crossing(Vec3 start, Vec3 end, Vec3 center, Vec3 normal) {
        Vec3 step = end.subtract(start);
        double denominator = step.dot(normal);
        if (Math.abs(denominator) < 1e-5) { return Double.POSITIVE_INFINITY; }
        double t = center.subtract(start).dot(normal) / denominator;
        return t >= 0 && t <= 1 && start.add(step.scale(t)).distanceToSqr(center) <= 0.92 ? t : Double.POSITIVE_INFINITY;
    }
}
