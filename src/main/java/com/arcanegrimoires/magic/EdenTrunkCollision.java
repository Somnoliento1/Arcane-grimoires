package com.arcanegrimoires.magic;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Transient collision shapes shared by server movement and client prediction. */
public final class EdenTrunkCollision {
    private static final double[] TOPS = {3, 10, 22, 35};
    private static final double[] RADII = {3.34, 3.34, 2.96, 2.55};
    private static final VoxelShape[] TRUNK = createTrunk();
    private static final ConcurrentHashMap<Level, ConcurrentHashMap<Integer, Trunk>> LEVELS = new ConcurrentHashMap<>();

    private record Trunk(long start, List<VoxelShape> segments, AABB bounds) {}

    private EdenTrunkCollision() {}

    public static float growth(float age) {
        float progress = Mth.clamp((age - EdenGarden.SEED_PLANE_END) / 40, 0, 1);
        return (1 - Mth.cos(progress * Mth.PI)) * .5F;
    }

    public static void open(Level level, int caster, Vec3 center, long start) {
        var moved = new ArrayList<VoxelShape>(TRUNK.length);
        for (var segment : TRUNK) moved.add(segment.move(center.x, center.y, center.z));
        var trunk = new Trunk(start, List.copyOf(moved), new AABB(center.add(-3.5, 0, -3.5), center.add(3.5, 35, 3.5)));
        LEVELS.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>()).put(caster, trunk);
    }

    public static void close(Level level, int caster, long start) {
        LEVELS.computeIfPresent(level, (ignored, trunks) -> {
            trunks.computeIfPresent(caster, (id, trunk) -> trunk.start() == start ? null : trunk);
            return trunks.isEmpty() ? null : trunks;
        });
    }

    public static void clear(Level level) {
        LEVELS.remove(level);
    }

    public static List<VoxelShape> append(Level level, AABB swept, List<VoxelShape> previous) {
        var trunks = LEVELS.get(level);
        if (trunks == null) return previous;
        ArrayList<VoxelShape> result = null;
        for (var trunk : trunks.values()) {
            long age = level.getGameTime() - trunk.start();
            if (age < 36 || age >= EdenGarden.END_COMBAT || !trunk.bounds().intersects(swept)) continue;
            double height = 79 * growth(age);
            for (int i = 0; i < TOPS.length && TOPS[i] <= height; i++) {
                var shape = trunk.segments().get(i);
                if (!shape.bounds().intersects(swept)) continue;
                if (result == null) result = new ArrayList<>(previous);
                result.add(shape);
            }
        }
        return result == null ? previous : result;
    }

    private static VoxelShape[] createTrunk() {
        var segments = new VoxelShape[TOPS.length];
        double bottom = 0;
        for (int i = 0; i < TOPS.length; i++) {
            double radius = RADII[i];
            VoxelShape segment = Shapes.empty();
            for (int strip = -4; strip <= 4; strip++) {
                double left = (strip - .5) * radius / 4.5;
                double right = (strip + .5) * radius / 4.5;
                double distance = strip * radius / 4.5;
                double depth = Math.sqrt(radius * radius - distance * distance);
                segment = Shapes.or(segment, Shapes.box(left, bottom, -depth, right, TOPS[i], depth));
            }
            segments[i] = segment.optimize();
            bottom = TOPS[i];
        }
        return segments;
    }
}
