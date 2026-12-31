package com.arcanegrimoires.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The great halls that already exist as structures, offered to whoever builds a dungeon around them. */
public final class BossHalls {
    /** Receives one block of a hall, relative to its middle. */
    public interface Painter { void set(int x, int y, int z, BlockState state); }

    /** Where the yeti sleeps, relative to the middle of the hole in the roof. */
    public static final int YETI_WEST = 43;
    public static final int COLISEUM_HALF_X = ColiseumShape.HALF_X, COLISEUM_HALF_Z = ColiseumShape.HALF_Z;

    private BossHalls() {}

    /** The hollow iceberg with its roof closed. */
    public static BlockPos yeti(HolderGetter<Block> blocks, Painter out) {
        var shape = YetiCaveShape.get(blocks);
        var low = BlockPos.ZERO.subtract(shape.pivot);
        var high = low.offset(shape.size);
        for (int x = low.getX(); x < high.getX(); x++) for (int z = low.getZ(); z < high.getZ(); z++) {
            for (int y = low.getY(); y < high.getY(); y++) {
                int cell = shape.cell(x, y, z);
                if (cell == YetiCaveShape.OUTSIDE) continue;
                out.set(x, y, z, cell == YetiCaveShape.CASING ? Blocks.PACKED_ICE.defaultBlockState() : shape.palette[cell]);
            }
            if (shape.nearHole(x, z, 1)) out.set(x, high.getY(), z, Blocks.PACKED_ICE.defaultBlockState());
        }
        return shape.yeti;
    }

    /** The coliseum as it was when it was new. Y 0 is its floor. */
    public static void coliseum(long seed, Painter out) {
        var shape = new ColiseumShape(seed, true, true);
        for (int x = -ColiseumShape.HALF_X; x <= ColiseumShape.HALF_X; x++) for (int z = -ColiseumShape.HALF_Z; z <= ColiseumShape.HALF_Z; z++) {
            var column = shape.column(x, z);
            if (!column.building()) continue;
            for (int y = 0; y <= ColiseumShape.TOP; y++) {
                var state = column.at(y);
                if (state != null) out.set(x, y, z, state);
            }
        }
    }
}