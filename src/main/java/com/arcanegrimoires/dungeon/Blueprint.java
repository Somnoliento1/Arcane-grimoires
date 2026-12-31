package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.worldgen.RuinNoise;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Every block of one dungeon before any of it exists in the world. The same kind and seed always give the same one, so only the seed is
 * saved, and the walls can be recognised for as long as the dungeon stands. Positions are relative to the corner of its plot.
 */
public final class Blueprint {
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public enum Role { START, COMBAT, GAP, HALL, ANTE, ELITE, TREASURE, SECRET, BOSS, LANDMARK }

    /** A room: {@code floor} is the height of the feet of whoever stands in it. */
    public record Room(int id, Role role, int x, int floor, int z, int half, int height, List<Door> doors) {
        BlockPos middle() { return new BlockPos(x, floor, z); }

        boolean inside(double px, double py, double pz, double margin) {
            return Math.abs(px - x - .5) <= half + .5 - margin && Math.abs(pz - z - .5) <= half + .5 - margin && py >= floor - 14 && py <= floor + height + 1;
        }

        /** The room that owns this seal, from 0, or -1. */
        boolean sealed() { return role == Role.COMBAT || role == Role.ELITE; }
    }

    /** An opening in the wall of a room. {@code pos} is the middle of its threshold, at the height of the feet, and {@code out} leaves the room. */
    public record Door(BlockPos pos, Direction out, int half, int height) {
        List<BlockPos> cells() {
            var cells = new ArrayList<BlockPos>();
            var side = out.getClockWise();
            for (int w = -half; w <= half; w++) for (int y = 0; y < height; y++) cells.add(pos.relative(side, w).above(y));
            return cells;
        }
        BlockPos within(int steps) { return pos.relative(out, -steps); }
    }

    public record Chest(BlockPos pos, Direction facing, boolean rich) {}
    /** A row of plates across a corridor that runs along this axis. */
    public record Trap(BlockPos pos, Direction.Axis along) {}

    public final DungeonKind kind;
    public final long seed;
    final RuinNoise noise;
    private final Long2ObjectOpenHashMap<BlockState[]> sections = new Long2ObjectOpenHashMap<>();
    final List<Room> rooms = new ArrayList<>();
    final List<Chest> chests = new ArrayList<>();
    final List<Trap> traps = new ArrayList<>();
    final List<BlockPos> mimics = new ArrayList<>();
    /** Lamps over the gate of the boss, one for each seal. */
    final List<BlockPos> lamps = new ArrayList<>();
    /** Cracked blocks that hide a room, the only walls that can be broken. */
    final LongOpenHashSet plugs = new LongOpenHashSet();
    /** What needs to look at its neighbours once they are all there. */
    final List<BlockPos> joints = new ArrayList<>();
    /** The gate of the boss, which also closes behind whoever fights it. */
    Door gate;
    /** Middle of the way out, at the feet of whoever comes through, and where a newcomer stands. */
    BlockPos wayOut, arrival;
    /** Where the boss appears, where its hall begins, and where the way home opens once it has fallen. */
    BlockPos boss, hallEntry, exit;
    private int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

    Blueprint(DungeonKind kind, long seed) {
        this.kind = kind;
        this.seed = seed;
        noise = new RuinNoise(seed);
    }

    private static int index(int x, int y, int z) { return (y & 15) << 8 | (z & 15) << 4 | x & 15; }

    /** Null where the dungeon has nothing to say: outside its walls. */
    public BlockState at(int x, int y, int z) {
        var section = sections.get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        return section == null ? null : section[index(x, y, z)];
    }

    public BlockState at(BlockPos pos) { return at(pos.getX(), pos.getY(), pos.getZ()); }

    void set(int x, int y, int z, BlockState state) {
        sections.computeIfAbsent(SectionPos.asLong(x >> 4, y >> 4, z >> 4), key -> new BlockState[4096])[index(x, y, z)] = state;
        minX = Math.min(minX, x); minY = Math.min(minY, y); minZ = Math.min(minZ, z);
        maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
    }

    void set(BlockPos pos, BlockState state) { set(pos.getX(), pos.getY(), pos.getZ(), state); }

    boolean open(int x, int y, int z) {
        var state = at(x, y, z);
        return state != null && !state.blocksMotion();
    }

    boolean empty(int x, int y, int z) {
        var state = at(x, y, z);
        return state != null && state.isAir();
    }

    /** Puts something in the empty space of a room, never through its walls. */
    boolean furnish(int x, int y, int z, BlockState state) {
        if (!empty(x, y, z)) return false;
        set(x, y, z, state);
        return true;
    }

    Long2ObjectOpenHashMap<BlockState[]> sections() { return sections; }

    BlockPos low() { return new BlockPos(minX, minY, minZ); }
    BlockPos high() { return new BlockPos(maxX, maxY, maxZ); }

    boolean contains(BlockPos pos) {
        return pos.getX() >= minX && pos.getX() <= maxX && pos.getY() >= minY && pos.getY() <= maxY && pos.getZ() >= minZ && pos.getZ() <= maxZ;
    }

    Room room(Role role) {
        for (var room : rooms) if (room.role == role) return room;
        return null;
    }

    /** What nobody can break: everything but the clutter, the plugs and the empty space. */
    boolean solid(BlockPos pos) {
        if (kind == DungeonKind.GLADIATOR && pos.equals(boss)) return true;
        var state = at(pos);
        return state != null && !state.isAir() && !plugs.contains(pos.asLong()) && !state.is(Blocks.COBWEB) && !state.is(Blocks.DECORATED_POT)
                && !state.is(Blocks.POWDER_SNOW) && !state.is(Blocks.SNOW);
    }
}