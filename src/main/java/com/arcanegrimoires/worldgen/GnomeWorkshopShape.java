package com.arcanegrimoires.worldgen;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BlastFurnaceBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** The gnome's cottage, with its door to the north: a steep copper roof, a smoking chimney and a great gear on the wall. */
final class GnomeWorkshopShape {
    static final int WALL = 4;
    static final int RIDGE = 9;
    static final int WEST = -7, EAST = 6, NORTH = -12, SOUTH = 6, TOP = 11;
    static final BlockPos CHEST = new BlockPos(-3, 1, -1);
    static final BlockPos GNOME = new BlockPos(0, 1, 0);

    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    private final Random random;

    GnomeWorkshopShape(long seed) {
        random = new Random(seed);
        for (int x = -WALL - 1; x <= WALL + 1; x++) for (int z = -WALL - 1; z <= WALL + 1; z++) for (int y = 1; y <= RIDGE; y++) put(x, y, z, Blocks.AIR);
        walls();
        roof();
        porch();
        gear();
        furniture();
        chimney();
        yard();
    }

    Map<BlockPos, BlockState> blocks() { return blocks; }
    BlockState at(int x, int y, int z) { return blocks.get(new BlockPos(x, y, z)); }

    /** The house itself, which stands on its own foundation. */
    static boolean founded(int x, int z) { return Math.abs(x) <= WALL && Math.abs(z) <= WALL || Math.abs(x) <= 2 && z < 0 && z >= -6; }

    private void put(int x, int y, int z, Block block) { put(x, y, z, block.defaultBlockState()); }
    private void put(int x, int y, int z, BlockState state) { blocks.put(new BlockPos(x, y, z), state); }
    private static BlockState log(Block log, Direction.Axis axis) { return log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis); }

    private void walls() {
        for (int x = -WALL; x <= WALL; x++) for (int z = -WALL; z <= WALL; z++) {
            boolean side = Math.abs(x) == WALL, end = Math.abs(z) == WALL;
            put(x, 0, z, side || end ? Blocks.STONE_BRICKS : Blocks.SPRUCE_PLANKS);
            if (!side && !end) continue;
            for (int y = 1; y <= WALL; y++) {
                if (side && end) put(x, y, z, Blocks.SPRUCE_LOG);
                else if (y == WALL) put(x, y, z, log(Blocks.SPRUCE_LOG, side ? Direction.Axis.Z : Direction.Axis.X));
                else if (y == 1) put(x, y, z, random.nextInt(4) == 0 ? Blocks.MOSSY_STONE_BRICKS : random.nextInt(5) == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
                else put(x, y, z, Blocks.CALCITE);
            }
            if (end) for (int y = WALL + 1; y < RIDGE - Math.max(1, Math.abs(x)); y++) put(x, y, z, x == 0 && y == 6 ? Blocks.GLASS_PANE : Blocks.SPRUCE_PLANKS);
        }
        for (int y = 1; y <= 3; y++) for (int x : new int[]{-1, 1}) put(x, y, -WALL, Blocks.SPRUCE_LOG);
        var door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        put(0, 1, -WALL, door);
        put(0, 2, -WALL, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        put(0, 3, -WALL, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
        for (int y = 2; y <= 3; y++) {
            for (int x : new int[]{-2, 2}) { put(x, y, -WALL, Blocks.GLASS_PANE); put(x, y, WALL, Blocks.GLASS_PANE); }
            put(WALL, y, -2, Blocks.GLASS_PANE);
            put(-WALL, y, 3, Blocks.GLASS_PANE);
            put(-WALL, y, -3, Blocks.GLASS_PANE);
        }
        for (int z : new int[]{-1, 1}) for (int x = -3; x <= 3; x++) put(x, WALL + 1, z, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
        for (int z : new int[]{-1, 1}) put(0, WALL, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void roof() {
        for (int z = -WALL - 1; z <= WALL + 1; z++) {
            for (int x = 1; x <= WALL + 1; x++) for (int side = -1; side <= 1; side += 2) {
                Block tile = random.nextInt(4) == 0 ? Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS : Blocks.WAXED_OXIDIZED_CUT_COPPER_STAIRS;
                put(x * side, RIDGE - x, z, tile.defaultBlockState().setValue(StairBlock.FACING, side < 0 ? Direction.EAST : Direction.WEST));
            }
            put(0, RIDGE - 1, z, Blocks.WAXED_OXIDIZED_CUT_COPPER);
            put(0, RIDGE, z, Blocks.WAXED_EXPOSED_CUT_COPPER_SLAB);
        }
    }

    private void porch() {
        for (int x = -2; x <= 2; x++) for (int z = -6; z <= -5; z++) {
            put(x, 0, z, Blocks.SPRUCE_PLANKS);
            put(x, WALL, z, Blocks.SPRUCE_SLAB);
            for (int y = 1; y < WALL; y++) put(x, y, z, Math.abs(x) == 2 && z == -6 ? Blocks.SPRUCE_FENCE : Blocks.AIR);
        }
        put(0, 3, -6, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        for (int x : new int[]{-2, 2}) {
            put(x, 1, NORTH + 1, Blocks.SPRUCE_FENCE);
            put(x, 2, NORTH + 1, Blocks.LANTERN);
        }
        for (int x : new int[]{-3, 3}) {
            put(x, 0, -5, Blocks.MOSS_BLOCK);
            put(x, 1, -5, Blocks.FLOWERING_AZALEA);
        }
        put(5, 1, 3, log(Blocks.BARREL));
        put(5, 1, 4, Blocks.WAXED_EXPOSED_COPPER);
        put(5, 2, 4, Blocks.LIGHTNING_ROD);
        put(5, 1, -3, Blocks.ANVIL);
    }

    /** Trodden ground, where no tree can grow against the walls or in front of the door. */
    private void yard() {
        for (int x = WEST; x <= EAST; x++) for (int z = NORTH; z <= SOUTH; z++) {
            boolean corner = Math.abs(x) > 4 && (z < NORTH + 3 || z == SOUTH);
            boolean rim = x == WEST || x == EAST || z == NORTH && Math.abs(x) > 1 || z == SOUTH;
            if (corner || rim && random.nextBoolean() || blocks.containsKey(new BlockPos(x, 0, z))) continue;
            BlockState above = at(x, 1, z);
            boolean covered = above != null && !above.isAir();
            put(x, 0, z, covered || random.nextInt(4) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH);
            for (int y = 1; y <= 4; y++) if (at(x, y, z) == null) put(x, y, z, Blocks.AIR);
        }
    }

    private static BlockState log(Block barrel) { return barrel.defaultBlockState().setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP); }

    private void gear() {
        for (int z = -3; z <= 3; z++) for (int up = -3; up <= 3; up++) {
            int far = Math.max(Math.abs(z), Math.abs(up)), near = Math.min(Math.abs(z), Math.abs(up));
            Block block = far == 0 ? Blocks.WAXED_COPPER_BLOCK : far == 3 && near == 0 ? Blocks.WAXED_EXPOSED_COPPER
                    : far == 2 ? near == 2 ? Blocks.WAXED_EXPOSED_COPPER : Blocks.DARK_OAK_PLANKS : far == 1 && near == 0 ? Blocks.STRIPPED_DARK_OAK_LOG : null;
            if (block == null) continue;
            put(-6, 4 + up, z, block == Blocks.STRIPPED_DARK_OAK_LOG ? log(block, z == 0 ? Direction.Axis.Y : Direction.Axis.Z) : block.defaultBlockState());
        }
        put(-5, 4, 0, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
        put(-4, 4, 0, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
    }

    private void furniture() {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) put(x, 1, z, Blocks.ORANGE_CARPET);
        var bed = Blocks.CYAN_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        put(-3, 1, 2, bed);
        put(-3, 1, 3, bed.setValue(BedBlock.PART, BedPart.HEAD));
        for (int y = 1; y <= 3; y++) put(-3, y, -3, Blocks.BOOKSHELF);
        put(-3, 1, -2, Blocks.BOOKSHELF);
        put(-3, 2, -2, Blocks.POTTED_FERN);
        for (int x = -1; x <= 1; x++) put(x, 1, 3, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE,
                net.minecraft.world.level.block.state.properties.SlabType.TOP));
        put(-1, 2, 3, Blocks.LIGHTNING_ROD);
        put(0, 2, 3, Blocks.BREWING_STAND);
        put(1, 2, 3, Blocks.POTTED_TORCHFLOWER);
        put(3, 1, 3, log(Blocks.BARREL));
        put(3, 2, 3, log(Blocks.BARREL));
        put(3, 1, 2, Blocks.SMITHING_TABLE);
        put(3, 1, 0, Blocks.CRAFTING_TABLE);
        put(3, 1, -1, Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACING, Direction.WEST)
                .setValue(GrindstoneBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        put(3, 1, -3, Blocks.STONECUTTER.defaultBlockState().setValue(StonecutterBlock.FACING, Direction.WEST));
    }

    private void chimney() {
        put(WALL, 1, 1, Blocks.BLAST_FURNACE.defaultBlockState().setValue(BlastFurnaceBlock.FACING, Direction.WEST).setValue(BlastFurnaceBlock.LIT, true));
        for (int y = 2; y <= TOP - 2; y++) put(WALL, y, 1, Blocks.BRICKS);
        // Hay under the fire makes its smoke rise high enough to find the house by it.
        put(WALL, TOP - 1, 1, Blocks.HAY_BLOCK);
        put(WALL, TOP, 1, Blocks.CAMPFIRE);
    }
}
