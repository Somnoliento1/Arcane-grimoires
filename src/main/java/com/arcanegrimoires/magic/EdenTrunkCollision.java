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

/**
 * The Sacred Tree is solid from the roots to the last leaf, exactly as it is drawn, although none of it is in the world.
 * Shared by the movement of the server and the prediction of the clients.
 */
public final class EdenTrunkCollision {
    private static final ConcurrentHashMap<Level, ConcurrentHashMap<Integer, Trunk>> LEVELS = new ConcurrentHashMap<>();

    private record Trunk(long start, Vec3 center, AABB bounds) {
        int frame(Level level) { return EdenTree.frame(level.getGameTime() - start, -1); }
    }

    private EdenTrunkCollision() {}

    public static float growth(float age) {
        float progress = Mth.clamp((age - EdenGarden.SEED_PLANE_END) / 40, 0, 1);
        return (1 - Mth.cos(progress * Mth.PI)) * .5F;
    }

    public static void open(Level level, int caster, Vec3 center, long start) {
        double half = EdenTree.HALF + .5;
        var bounds = new AABB(center.add(-half, 0, -half), center.add(half, EdenTree.HEIGHT, half));
        LEVELS.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>()).put(caster, new Trunk(start, center, bounds));
    }

    /** Once it begins to wither nothing holds on to it any more. */
    public static void close(Level level, int caster, long start) {
        LEVELS.computeIfPresent(level, (ignored, trunks) -> {
            trunks.computeIfPresent(caster, (id, trunk) -> trunk.start() == start ? null : trunk);
            return trunks.isEmpty() ? null : trunks;
        });
    }

    public static void clear(Level level) { LEVELS.remove(level); }

    public static List<VoxelShape> append(Level level, AABB swept, List<VoxelShape> previous) {
        var trunks = LEVELS.get(level);
        if (trunks == null) return previous;
        ArrayList<VoxelShape> result = null;
        for (var trunk : trunks.values()) {
            if (!trunk.bounds().intersects(swept)) continue;
            if (result == null) result = new ArrayList<>(previous);
            collect(trunk, trunk.frame(level), swept, result);
        }
        return result == null ? previous : result;
    }

    /** Whether some tree of this world is in the way. */
    public static boolean blocked(Level level, AABB box) {
        var trunks = LEVELS.get(level);
        if (trunks == null) return false;
        for (var trunk : trunks.values()) {
            if (trunk.bounds().intersects(box) && collect(trunk, trunk.frame(level), box, null)) return true;
        }
        return false;
    }

    /** Whether it is standing on a branch: for the game there is nothing under its feet. */
    public static boolean carries(net.minecraft.world.entity.Entity entity) {
        return !LEVELS.isEmpty() && blocked(entity.level(), entity.getBoundingBox().inflate(.0625).expandTowards(0, -.55, 0));
    }

    /** Where a flight between two points meets a tree, or null. */
    public static Vec3 hit(Level level, Vec3 from, Vec3 to) {
        var trunks = LEVELS.get(level);
        if (trunks == null) return null;
        for (var trunk : trunks.values()) {
            if (!trunk.bounds().intersects(new AABB(from, to))) continue;
            int steps = Mth.ceil(from.distanceTo(to) * 4), frame = trunk.frame(level);
            for (int i = 1; i <= steps; i++) {
                Vec3 at = from.lerp(to, i / (double) steps).subtract(trunk.center());
                var voxel = EdenTree.at(Mth.floor(at.x + .5), Mth.floor(at.y), Mth.floor(at.z + .5));
                if (voxel != null && voxel.visible(frame)) return from.lerp(to, (i - 1) / (double) steps);
            }
        }
        return null;
    }

    /** Blocks that lie one over the other go as one box. */
    private static boolean collect(Trunk trunk, int frame, AABB box, List<VoxelShape> into) {
        Vec3 center = trunk.center();
        int x0 = Math.max(-EdenTree.HALF, Mth.floor(box.minX - center.x + .5)), x1 = Math.min(EdenTree.HALF, Mth.floor(box.maxX - center.x + .5));
        int z0 = Math.max(-EdenTree.HALF, Mth.floor(box.minZ - center.z + .5)), z1 = Math.min(EdenTree.HALF, Mth.floor(box.maxZ - center.z + .5));
        int y0 = Math.max(0, Mth.floor(box.minY - center.y)), y1 = Math.min(EdenTree.HEIGHT - 1, Mth.floor(box.maxY - center.y));
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            int from = -1;
            for (int y = y0; y <= y1 + 1; y++) {
                var voxel = y > y1 ? null : EdenTree.at(x, y, z);
                boolean solid = voxel != null && voxel.visible(frame);
                if (solid && into == null) return true;
                if (solid && from < 0) from = y;
                if (solid || from < 0) continue;
                into.add(Shapes.create(center.x + x - .5, center.y + from, center.z + z - .5, center.x + x + .5, center.y + y, center.z + z + .5));
                from = -1;
            }
        }
        return false;
    }
}
