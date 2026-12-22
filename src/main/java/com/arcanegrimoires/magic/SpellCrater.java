package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashSet;
import java.util.Set;

final class SpellCrater {
    record Shape(int width, int depth, float magma, boolean lava, boolean breakUnbreakable) {
        boolean contains(int x, int layer, int z) {
            if (layer < 0 || layer >= depth) { return false; }
            double radius = width / 2.0;
            double offset = width % 2 == 0 ? .5 : 0;
            double y = offset == 0 ? layer : (layer + .5) * radius / depth;
            return (x + offset) * (x + offset) + (z + offset) * (z + offset) + y * y <= radius * radius;
        }
    }

    private SpellCrater() {}

    static void excavate(ServerLevel level, BlockPos origin, Shape shape) {
        TerrainLeases leases = TerrainLeases.of(level);
        Set<BlockPos> empty = new LinkedHashSet<>();
        int min = -shape.width / 2, max = min + shape.width - 1;
        for (int depth = 0; depth < shape.depth; depth++) {
            for (int z = min; z <= max; z++) {
                for (int x = min; x <= max; x++) {
                    if (!shape.contains(x, depth, z)) { continue; }
                    BlockPos pos = origin.offset(x, -depth, z);
                    if (clear(level, leases, pos, shape.breakUnbreakable)) { empty.add(pos); }
                }
            }
        }

        Set<BlockPos> surface = new LinkedHashSet<>();
        for (BlockPos pos : empty) {
            surface.add(pos.below());
            for (Direction direction : Direction.Plane.HORIZONTAL) { surface.add(pos.relative(direction)); }
        }
        double radius = shape.width / 2.0;
        for (int z = min - 1; z <= max + 1; z++) {
            for (int x = min - 1; x <= max + 1; x++) {
                double offset = shape.width % 2 == 0 ? .5 : 0;
                if (!shape.contains(x, 0, z) && Math.hypot(x + offset, z + offset) <= radius + 1) {
                    surface.add(origin.offset(x, 0, z));
                }
            }
        }
        int lavaSources = 0;
        for (BlockPos pos : surface) {
            if (!level.isInWorldBounds(pos)) { continue; }
            BlockState block = level.getBlockState(pos);
            if (block.isAir() || block.hasBlockEntity() || !block.getFluidState().isEmpty()
                    || protectedBlock(level, pos, block, shape.breakUnbreakable)
                    || !block.isCollisionShapeFullBlock(level, pos)) { continue; }
            BlockPos above = pos.above();
            boolean openAbove = level.isEmptyBlock(above);
            boolean openWall = Direction.Plane.HORIZONTAL.stream().anyMatch(direction -> empty.contains(pos.relative(direction)));
            if (!openAbove && !openWall) { continue; }
            if (level.random.nextFloat() < shape.magma) {
                leases.discard(level, pos);
                level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            }
            if (!openAbove || !level.isInWorldBounds(above)) { continue; }
            if (shape.lava && lavaSources < 7 && pos.getY() <= origin.getY() - shape.depth + 4
                    && level.random.nextFloat() < .045F) {
                leases.discard(level, above);
                level.setBlock(above, Blocks.LAVA.defaultBlockState(), Block.UPDATE_ALL);
                lavaSources++;
            } else if (level.random.nextFloat() < .035F) {
                fire(level, above);
            }
        }
    }

    static boolean clear(ServerLevel level, TerrainLeases leases, BlockPos pos, boolean breakUnbreakable) {
        if (!level.isInWorldBounds(pos)) { return false; }
        BlockState block = level.getBlockState(pos);
        if (protectedBlock(level, pos, block, breakUnbreakable)) { return false; }
        leases.discard(level, pos);
        if (!block.isAir()) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL); }
        return level.isEmptyBlock(pos);
    }

    static void magmaFloor(ServerLevel level, TerrainLeases leases, BlockPos pos, boolean breakUnbreakable) {
        if (!level.isInWorldBounds(pos)) { return; }
        BlockState block = level.getBlockState(pos);
        if (protectedBlock(level, pos, block, breakUnbreakable)) { return; }
        leases.discard(level, pos);
        level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
    }

    static void fire(ServerLevel level, BlockPos pos) {
        var fire = Blocks.FIRE.defaultBlockState();
        if (level.isInWorldBounds(pos) && level.isEmptyBlock(pos) && fire.canSurvive(level, pos)) {
            level.setBlock(pos, fire, Block.UPDATE_ALL);
        }
    }

    private static boolean protectedBlock(ServerLevel level, BlockPos pos, BlockState state, boolean breakUnbreakable) {
        return state.is(Blocks.BEDROCK) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_PORTAL_FRAME)
                || state.is(Blocks.END_GATEWAY) || !breakUnbreakable && state.getDestroySpeed(level, pos) < 0;
    }
}
