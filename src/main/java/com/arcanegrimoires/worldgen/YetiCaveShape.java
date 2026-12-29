package com.arcanegrimoires.worldgen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The hollow iceberg, one byte per block. A structure template would copy its 300,000 blocks again
 * for each of the 49 chunks it crosses. Positions are relative to the pivot, the middle of the hole in the roof.
 */
final class YetiCaveShape {
    static final int OUTSIDE = 0;
    static final int CASING = 1;
    private static YetiCaveShape loaded;

    final BlockPos size;
    final BlockPos pivot;
    final BlockPos yeti;
    final BlockPos[] bats;
    final BlockState[] palette;
    /** Highest block of the capsule, casing included, by horizontal distance to the pivot. */
    final int[] roof;
    private final byte[] cells;
    private final boolean[] hole;

    static synchronized YetiCaveShape get(HolderGetter<Block> blocks) {
        if (loaded != null) return loaded;
        try (var in = YetiCaveShape.class.getResourceAsStream("/data/arcane_grimoires/yeti_cave.nbt")) {
            if (in == null) throw new IOException("Missing yeti_cave.nbt");
            return loaded = new YetiCaveShape(NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap()), blocks);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private YetiCaveShape(CompoundTag tag, HolderGetter<Block> blocks) {
        size = pos(tag.getIntArray("size"));
        pivot = pos(tag.getIntArray("pivot"));
        yeti = pos(tag.getIntArray("yeti")).subtract(pivot);
        bats = tag.getList("bats", Tag.TAG_INT_ARRAY).stream()
                .map(bat -> pos(((IntArrayTag) bat).getAsIntArray()).subtract(pivot)).toArray(BlockPos[]::new);
        palette = tag.getList("palette", Tag.TAG_COMPOUND).stream()
                .map(state -> NbtUtils.readBlockState(blocks, (CompoundTag) state)).toArray(BlockState[]::new);
        cells = tag.getByteArray("cells");
        hole = new boolean[size.getX() * size.getZ()];
        int[] columns = tag.getIntArray("hole");
        for (int i = 0; i < columns.length; i += 2)
            hole[(columns[i + 1] + pivot.getZ()) * size.getX() + columns[i] + pivot.getX()] = true;
        roof = new int[(int) Math.hypot(size.getX(), size.getZ()) + 1];
        Arrays.fill(roof, Integer.MIN_VALUE);
        for (int x = 0; x < size.getX(); x++) for (int z = 0; z < size.getZ(); z++) {
            int y = size.getY() - 1;
            while (y >= 0 && cells[index(x, y, z)] == OUTSIDE) y--;
            int distance = (int) Math.hypot(x - pivot.getX(), z - pivot.getZ());
            if (y >= 0) roof[distance] = Math.max(roof[distance], y - pivot.getY());
        }
    }

    private static BlockPos pos(int[] values) { return new BlockPos(values[0], values[1], values[2]); }

    private int index(int x, int y, int z) { return (y * size.getZ() + z) * size.getX() + x; }

    int cell(int dx, int dy, int dz) {
        int x = dx + pivot.getX(), y = dy + pivot.getY(), z = dz + pivot.getZ();
        if (x < 0 || y < 0 || z < 0 || x >= size.getX() || y >= size.getY() || z >= size.getZ()) return OUTSIDE;
        return cells[index(x, y, z)] & 255;
    }

    boolean hole(int dx, int dz) {
        int x = dx + pivot.getX(), z = dz + pivot.getZ();
        return x >= 0 && z >= 0 && x < size.getX() && z < size.getZ() && hole[z * size.getX() + x];
    }

    /** Whether a hole column lies within this many blocks, diagonals included. */
    boolean nearHole(int dx, int dz, int reach) {
        for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) if (hole(dx + x, dz + z)) return true;
        return false;
    }

    /** The template offset that ends up at this world offset once the cave is rotated. */
    static BlockPos unrotate(int dx, int dz, Rotation rotation) {
        return new BlockPos(dx, 0, dz).rotate(switch (rotation) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rotation;
        });
    }
}
