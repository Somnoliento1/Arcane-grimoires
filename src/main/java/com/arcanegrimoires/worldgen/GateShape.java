package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.dungeon.DungeonKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What stands around a boss portal in the overworld, as a function of position. The origin is the floor under the middle of the portal,
 * which spreads along X. Everyone comes from the south, where Z grows.
 */
final class GateShape {
    static final int HALF = 15, TOP = 16;
    /** The cell of a portal, left for whoever builds it: this shape knows nothing about registered blocks. */
    static final BlockState DOOR = Blocks.NETHER_PORTAL.defaultBlockState();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final DungeonKind kind;
    private final RuinNoise noise;
    /** A hollow hill, or a broken circle under the sky. */
    private final boolean hill;
    private final DungeonKind.Theme theme;

    GateShape(DungeonKind kind, long seed) {
        this.kind = kind;
        theme = kind.theme;
        hill = kind == DungeonKind.YETI || theme != null && !kind.common() && theme.shape() == DungeonKind.Shape.CAVE;
        noise = new RuinNoise(seed);
    }

    /** Where a chest waits, and the way it looks. */
    BlockPos chest() { return kind.common() ? new BlockPos(4, 1, -2) : hill ? new BlockPos(5, 1, 1) : new BlockPos(6, 1, -5); }
    Direction chestFacing() { return hill ? Direction.WEST : Direction.SOUTH; }

    private static BlockState of(Block block) { return block.defaultBlockState(); }

    /** The same shape in the blocks of a beast. Those of the yeti and the Herald stay as they are. */
    private Block dressed(Block block) {
        if (theme == null) return block;
        if (block == Blocks.SNOW_BLOCK) return theme.wall()[1];
        if (block == Blocks.PACKED_ICE || block == Blocks.DEEPSLATE_TILES) return hill ? theme.wall()[0] : theme.floor()[0];
        if (block == Blocks.BLUE_ICE || block == Blocks.CRYING_OBSIDIAN) return theme.accent();
        if (block == Blocks.BONE_BLOCK || block == Blocks.CALCITE || block == Blocks.OBSIDIAN) return theme.pillar();
        if (block == Blocks.CRACKED_DEEPSLATE_TILES || block == Blocks.POLISHED_BLACKSTONE_BRICKS) return theme.floor()[2];
        if (block == Blocks.POLISHED_BLACKSTONE) return theme.floor()[1];
        if (block == Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS) return theme.stairs();
        if (block == Blocks.POLISHED_BLACKSTONE_SLAB) return theme.slab();
        if (block == Blocks.PURPLE_CANDLE || block == Blocks.AMETHYST_CLUSTER) return theme.candle();
        if (block == Blocks.SOUL_LANTERN && !theme.soul()) return Blocks.LANTERN;
        return block;
    }

    private BlockState dressed(BlockState state) {
        if (theme == null || state == null || state == AIR || state == DOOR) return state;
        var block = dressed(state.getBlock());
        return block == state.getBlock() ? state : block.withPropertiesOf(state);
    }

    /** The block here, air included, or null to leave the ground as it was. */
    BlockState at(int x, int y, int z) { return dressed(kind.common() ? ruin(x, y, z) : hill ? den(x, y, z) : sanctuary(x, y, z)); }

    // ---------- the walls of a house without a roof ----------

    /** The way into a common dungeon: small, so nobody takes it for that of a boss. */
    private BlockState ruin(int x, int y, int z) {
        int side = Math.abs(x);
        double grain = noise.grain(x, y, z, 11);
        if (side > 7 || z < -6 || z > 7) return null;
        boolean house = side <= 6 && z >= -5 && z <= 4;
        if (y == 0) {
            if (!house && noise.patch(x, 0, z, 3, 12) < .5) return null;
            return of(x == 0 && z > 0 ? Blocks.POLISHED_BLACKSTONE : grain < .7 ? Blocks.DEEPSLATE_TILES : Blocks.CRACKED_DEEPSLATE_TILES);
        }
        var frame = frame(x, y, z, 4);
        if (frame != null) return frame;
        if (!house) return y < 7 && side < 7 ? AIR : null;
        boolean corner = side == 6 && (z == -5 || z == 4), wall = side == 6 || z == -5;
        // What is left of each wall.
        int high = corner ? 4 + (int) (3 * noise.grain(x, 0, z, 13)) : 1 + (int) (5 * noise.patch(x, 0, z, 3, 14));
        if (corner && y <= high) return of(y == high ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
        if (corner && y == high + 1) return of(Blocks.SOUL_LANTERN);
        if (wall && y <= high) return theme.wall()[grain < .3 ? 2 : noise.patch(x, y, z, 3, 15) > .55 ? 1 : 0].defaultBlockState();
        if (y == 1 && !wall && side > 2 && z != -2 && grain < .1) return of(grain < .05 ? Blocks.PURPLE_CANDLE : Blocks.POLISHED_BLACKSTONE_SLAB);
        return y < 9 ? AIR : null;
    }

    // ---------- a hollow hill of ice between two tusks ----------

    private BlockState den(int x, int y, int z) {
        // The hill is a little south of its door, so there is room to stand in front of it.
        int cz = z - 2;
        double bump = (noise.patch(x, y, z, 4, 1) - .5) * 1.8, far = Math.sqrt(x * x + cz * cz + (y * 1.12) * (y * 1.12)) - bump, flat = Math.hypot(x, cz);
        if (y == 0) return flat <= 9.4 ? of(noise.patch(x, 0, z, 3, 2) > .66 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK) : tusk(x, 1, z) != null || spike(x, 1, z) != null ? of(Blocks.PACKED_ICE) : null;
        var frame = frame(x, y, z, 4);
        if (frame != null) return frame;
        if (cz > 3 && Math.abs(x) <= 2 && y <= 5 && far <= 10.5 && !(y == 5 && Math.abs(x) == 2)) return AIR;
        if (cz > 3 && Math.abs(x) <= 3 && y <= 6 && far > 7 && far <= 10.2) return of(Blocks.BLUE_ICE);
        if (far <= 9.4 && far > 7.4) {
            double grain = noise.grain(x, y, z, 3);
            return of(y > 6 || noise.patch(x, y, z, 4, 4) > .62 ? grain < .8 ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE : grain < .16 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
        }
        if (far <= 7.4) {
            if (Math.abs(x) == 4 && cz == 2 && y == 4) return of(Blocks.SOUL_LANTERN).setValue(LanternBlock.HANGING, true);
            if (Math.abs(x) == 4 && cz == 2 && y > 4) return of(Blocks.CHAIN);
            if (y == 1 && Math.abs(x) == 3 && z == 1) return of(Blocks.SKELETON_SKULL);
            if (y == 1 && x == -5 && (z == 2 || z == 3)) return of(Blocks.BONE_BLOCK).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
            return AIR;
        }
        var tusk = tusk(x, y, z);
        return tusk != null ? tusk : spike(x, y, z);
    }

    /** Two great tusks curve over the way in. */
    private BlockState tusk(int x, int y, int z) {
        double t = (y - 1) / 9D;
        if (y < 1 || t > 1) return null;
        double tx = 6.2 - 3.4 * t * t, tz = 12 + 1.8 * Math.sin(Math.PI * t), thick = 1.35 * (1 - t) + .55;
        return Math.hypot(Math.abs(x) - tx, z - tz) <= thick ? of(t > .8 ? Blocks.CALCITE : Blocks.BONE_BLOCK) : null;
    }

    private BlockState spike(int x, int y, int z) {
        for (int i = 0; i < 9; i++) {
            double angle = Math.toRadians(130 + i * 31 + 14 * noise.grain(i, 0, 0, 5)), out = 10.5 + 2.5 * noise.grain(i, 1, 0, 5);
            double sx = out * Math.cos(angle), sz = 2 + out * Math.sin(angle), high = 3 + 7 * noise.grain(i, 2, 0, 5);
            if (y <= high && Math.hypot(x - sx - y * .12 * Math.cos(angle), z - sz - y * .12 * Math.sin(angle)) <= 1.5 * (1 - y / (high + 1)) + .2) return of(y > high - 2 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
        }
        return null;
    }

    // ---------- a broken circle of obsidian ----------

    private BlockState sanctuary(int x, int y, int z) {
        double flat = Math.max(Math.max(Math.abs(x), Math.abs(z)), (Math.abs(x) + Math.abs(z)) * .72);
        if (flat > 12.4) return null;
        double grain = noise.grain(x, y, z, 6);
        if (y == 0) {
            // The edge has crumbled.
            if (flat > 10.5 && noise.patch(x, 0, z, 3, 7) < .45) return null;
            if (Math.abs(flat - 8) < .5) return of(Blocks.CRYING_OBSIDIAN);
            if (x == 0 || z == 0) return of(Blocks.POLISHED_BLACKSTONE);
            return of(grain < .5 ? Blocks.DEEPSLATE_TILES : grain < .7 ? Blocks.CRACKED_DEEPSLATE_TILES : grain < .85 ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.OBSIDIAN);
        }
        var frame = frame(x, y - 1, z, 5);
        if (frame != null) return frame;
        // The dais of the portal, with steps to the south and to the north.
        if (y == 1 && Math.abs(x) <= 4 && Math.abs(z) <= 3) {
            if (Math.abs(z) == 3) return Math.abs(x) <= 3 ? of(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS).setValue(StairBlock.FACING, z > 0 ? Direction.NORTH : Direction.SOUTH) : AIR;
            return of(Math.abs(x) == 4 ? Blocks.OBSIDIAN : grain < .3 ? Blocks.CRYING_OBSIDIAN : Blocks.POLISHED_BLACKSTONE);
        }
        if (y == 2 && Math.abs(x) == 4 && Math.abs(z) == 2) return of(Blocks.PURPLE_CANDLE).setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true);
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI / 8 + Math.PI * i / 4;
            int px = (int) Math.round(9.6 * Math.cos(angle)), pz = (int) Math.round(9.6 * Math.sin(angle)), high = 4 + (int) (8 * noise.grain(i, 0, 0, 8));
            int off = Math.max(Math.abs(x - px), Math.abs(z - pz)), near = Math.abs(x - px) + Math.abs(z - pz);
            if (off > 1) continue;
            if (y == 1) return near == 2 ? of(Blocks.POLISHED_BLACKSTONE_SLAB) : of(Blocks.POLISHED_BLACKSTONE);
            if (near == 0 && y <= high) return of(y == high ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
            if (near == 0 && y == high + 1 && i % 2 == 0) return of(Blocks.SOUL_LANTERN);
            if (near == 1 && y <= Math.min(high - 2, 3)) return of(Blocks.POLISHED_BLACKSTONE_BRICKS);
            // Those that are still whole keep a capital.
            if (near == 1 && high >= 9 && y == high) return of(Blocks.POLISHED_BLACKSTONE_SLAB).setValue(SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP);
        }
        // Stones that never finished falling.
        if (y >= 10 && flat < 7 && noise.patch(x, y, z, 3, 9) > .74) return of(grain < .25 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
        if (y == 1 && flat > 5 && flat < 11) {
            if (grain < .018) return of(Blocks.AMETHYST_CLUSTER);
            if (grain > .975) return of(Blocks.POLISHED_BLACKSTONE_SLAB);
        }
        return flat < 11.5 ? AIR : null;
    }

    /** The arch of the portal itself. Y 1 is its first row. */
    private BlockState frame(int x, int y, int z, int height) {
        int side = Math.abs(x);
        if (z != 0 || y < 0 || side > 3) return null;
        if (side <= 1 && y >= 1 && y <= height) return DOOR;
        boolean yeti = hill;
        if (kind.common() && side == 0 && y == height + 2) return of(Blocks.PURPLE_CANDLE);
        if (side == 2 && y <= height + 1 || side <= 1 && (y == 0 || y == height + 1)) return of(yeti ? y == height + 1 ? Blocks.BONE_BLOCK : Blocks.BLUE_ICE : (y + side) % 3 == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
        if (side == 3 && y >= height && y <= height + 2) return of(yeti ? Blocks.BONE_BLOCK : Blocks.OBSIDIAN);
        if (side == 0 && y == height + 2) return of(yeti ? Blocks.SKELETON_SKULL : Blocks.AMETHYST_CLUSTER);
        return null;
    }
}