package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class PillarFallChecks {
    private PillarFallChecks() {}

    private static final Map<BlockPos, BlockState> WORLD = new HashMap<>();

    public static void verify() {
        // A pillar of two by two, under a beam that goes from wall to wall.
        ground();
        fill(0, 1, 0, 1, 8, 1, Blocks.QUARTZ_PILLAR);
        fill(-6, 9, 0, 7, 9, 1, Blocks.STONE_BRICKS);
        fill(-6, 1, 0, -6, 8, 1, Blocks.STONE_BRICKS);
        fill(7, 1, 0, 7, 8, 1, Blocks.STONE_BRICKS);
        var fell = fall(box(0, 1, 0, 1, 3, 1));
        check(fell.equals(box(0, 4, 0, 1, 8, 1)), "the pillar falls, and what the walls hold does not");
        check(fall(box(0, 2, 0, 0, 3, 1)).equals(union(box(1, 2, 0, 1, 3, 1), box(0, 4, 0, 1, 8, 1))), "half a pillar does not hold the rest, and its foot stays");
        check(fall(box(0, -1, 0, 1, 0, 1)).equals(box(0, 1, 0, 1, 8, 1)), "neither does a hole under it");
        check(fall(box(3, 0, 3, 5, 0, 5)).isEmpty(), "a hole next to it is nothing");
        // A wall with a hole.
        ground();
        fill(-8, 1, 0, 8, 7, 0, Blocks.STONE_BRICKS);
        check(fall(box(-2, 1, 0, 2, 4, 0)).isEmpty(), "a wall with a hole stays");
        // What hangs, and was never held.
        ground();
        fill(0, 6, 0, 3, 6, 3, Blocks.STONE_BRICKS);
        fill(0, 1, 5, 0, 5, 5, Blocks.OAK_LOG);
        check(fall(box(0, 1, 5, 0, 2, 5)).equals(box(0, 3, 5, 0, 5, 5)), "a trunk falls, and what was in the air stays there");
        System.out.println("Verificado el derrumbe: caen los pilares y troncos sin pie, y no las paredes con un agujero.");
    }

    private static void ground() {
        WORLD.clear();
        fill(-30, -3, -30, 30, 0, 30, Blocks.STONE);
    }

    private static Set<BlockPos> fall(Set<BlockPos> gone) {
        var fell = new HashSet<BlockPos>();
        PillarFall.of(pos -> WORLD.getOrDefault(pos, Blocks.AIR.defaultBlockState()), gone, (pos, state) -> true).forEach(mass -> fell.addAll(mass.blocks()));
        return fell;
    }

    private static void fill(int x, int y, int z, int east, int top, int south, Block block) { box(x, y, z, east, top, south).forEach(pos -> WORLD.put(pos, block.defaultBlockState())); }

    private static Set<BlockPos> box(int x, int y, int z, int east, int top, int south) {
        var box = new HashSet<BlockPos>();
        BlockPos.betweenClosed(x, y, z, east, top, south).forEach(pos -> box.add(pos.immutable()));
        return box;
    }

    private static Set<BlockPos> union(Set<BlockPos> a, Set<BlockPos> b) {
        a.addAll(b);
        return a;
    }

    private static void check(boolean passes, String what) { if (!passes) throw new AssertionError("Excalibur: " + what); }
}
