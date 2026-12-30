package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What comes down when something takes its foot away. A block holds if there is ground under it, or a neighbour at its side that holds:
 * a wall with a hole stays, and a pillar does not. A pillar that loses a third of one of its courses does not hold either.
 */
final class PillarFall {
    /** Blocks of a course of a pillar at most, how far around it is looked at, how high over the damage, and how many can fall. */
    private static final int PILLAR = 9, AROUND = 8, ABOVE = 20, MOST = 600;

    /** Blocks that hold each other. */
    record Mass(Set<BlockPos> blocks) {
        /** Drums of two by two, one over the other, as they are drawn. */
        List<ArcaneVisuals.Stack> stacks(Function<BlockPos, BlockState> states) {
            int west = blocks.stream().mapToInt(BlockPos::getX).min().orElse(0), north = blocks.stream().mapToInt(BlockPos::getZ).min().orElse(0);
            Map<BlockPos, List<ArcaneVisuals.Piece>> stacks = new HashMap<>();
            for (var pos : blocks) stacks.computeIfAbsent(new BlockPos(west + (pos.getX() - west) / 2 * 2, 0, north + (pos.getZ() - north) / 2 * 2), key -> new ArrayList<>())
                    .add(new ArcaneVisuals.Piece(pos, states.apply(pos)));
            return stacks.values().stream().map(ArcaneVisuals.Stack::new).toList();
        }
    }

    private final Function<BlockPos, BlockState> before;
    private final Map<BlockPos, Boolean> solid = new HashMap<>();
    private final int west, north, bottom, east, south, top;

    private PillarFall(Function<BlockPos, BlockState> before, Collection<BlockPos> gone) {
        this.before = before;
        var x = gone.stream().mapToInt(BlockPos::getX).summaryStatistics();
        var y = gone.stream().mapToInt(BlockPos::getY).summaryStatistics();
        var z = gone.stream().mapToInt(BlockPos::getZ).summaryStatistics();
        west = x.getMin() - AROUND;
        east = x.getMax() + AROUND;
        bottom = y.getMin() - 1;
        top = y.getMax() + ABOVE;
        north = z.getMin() - AROUND;
        south = z.getMax() + AROUND;
    }

    /** @param breaks what is allowed to fall */
    static List<Mass> of(Function<BlockPos, BlockState> before, Set<BlockPos> gone, BiPredicate<BlockPos, BlockState> breaks) {
        if (gone.isEmpty()) return List.of();
        return new PillarFall(before, gone).masses(gone, breaks);
    }

    private boolean solid(BlockPos pos) {
        return solid.computeIfAbsent(pos, at -> {
            var state = before.apply(at);
            return !state.isAir() && state.blocksMotion() && !state.is(BlockTags.LEAVES);
        });
    }

    private List<Mass> masses(Set<BlockPos> gone, BiPredicate<BlockPos, BlockState> breaks) {
        var loose = new HashSet<BlockPos>();
        for (var pos : gone) if (solid(pos)) {
            var course = course(pos);
            if (course.size() <= PILLAR && course.stream().filter(gone::contains).count() * 3 >= course.size()) loose.addAll(course);
        }
        loose.removeAll(gone);
        // Only what is over the damage can lose its foot.
        var over = new HashSet<BlockPos>(loose);
        for (var pos : gone) if (!gone.contains(pos.above()) && solid(pos.above())) over.add(pos.above());
        if (over.isEmpty()) return List.of();
        var held = holding(pos -> false);
        var holds = holding(pos -> gone.contains(pos) || loose.contains(pos));
        var falls = new HashSet<BlockPos>();
        for (var pos : held) if (!holds.contains(pos) && !gone.contains(pos) && breaks.test(pos, before.apply(pos))) falls.add(pos);
        if (falls.size() > MOST) return List.of();
        var masses = new ArrayList<Mass>();
        while (!falls.isEmpty()) {
            var start = falls.iterator().next();
            var mass = new HashSet<BlockPos>();
            var open = new ArrayDeque<BlockPos>(List.of(start));
            falls.remove(start);
            while (!open.isEmpty()) {
                var pos = open.remove();
                mass.add(pos);
                for (var side : Direction.values()) if (falls.remove(pos.relative(side))) open.add(pos.relative(side));
            }
            masses.add(new Mass(mass));
        }
        return masses;
    }

    /** The blocks around this one at its height, until they are too many for a pillar. */
    private Set<BlockPos> course(BlockPos start) {
        var course = new HashSet<BlockPos>(List.of(start));
        var open = new ArrayDeque<BlockPos>(course);
        while (!open.isEmpty() && course.size() <= PILLAR) {
            var pos = open.remove();
            for (var side : Direction.Plane.HORIZONTAL) if (solid(pos.relative(side)) && course.add(pos.relative(side))) open.add(pos.relative(side));
        }
        return course;
    }

    /** From the ground up and sideways, never down: what hangs does not hold. */
    private Set<BlockPos> holding(Predicate<BlockPos> missing) {
        var held = new HashSet<BlockPos>();
        var open = new ArrayDeque<BlockPos>();
        for (int x = west; x <= east; x++) for (int z = north; z <= south; z++) for (int y = bottom; y <= top; y++) {
            if (y > bottom && x > west && x < east && z > north && z < south) continue;
            var pos = new BlockPos(x, y, z);
            if (solid(pos) && !missing.test(pos)) {
                held.add(pos);
                open.add(pos);
            }
        }
        while (!open.isEmpty()) {
            var pos = open.remove();
            for (var side : Direction.values()) {
                if (side == Direction.DOWN) continue;
                var next = pos.relative(side);
                if (next.getX() < west || next.getX() > east || next.getZ() < north || next.getZ() > south || next.getY() > top) continue;
                if (!held.contains(next) && solid(next) && !missing.test(next)) {
                    held.add(next);
                    open.add(next);
                }
            }
        }
        return held;
    }
}
