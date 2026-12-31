package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.duel.Beast;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** What only the dungeon of one beast has: the cut of its hall, the drawing on its floor and the monuments of its hall and of its own room. */
final class Landmarks {
    /**
     * The hall of a beast. The ring of the fight always fits.
     *
     * @param corners 2 for a round one, more for a square one, less for a diamond
     * @param wall    how high its walls are, and {@code dome} how much higher its middle is
     */
    record Hall(double corners, int wall, int dome) {}

    private final Blueprint plan;
    private final DungeonKind kind;

    Landmarks(Blueprint plan) {
        this.plan = plan;
        kind = plan.kind;
    }

    static Hall hall(Beast beast) {
        return switch (beast) {
            case SALAMANDER -> new Hall(2, 13, 11);
            case ROC -> new Hall(2, 27, 6);
            case TITAN -> new Hall(2.7, 12, 9);
            case LEVIATHAN -> new Hall(3.2, 13, 14);
            case BEHEMOTH -> new Hall(9, 18, 4);
            case HYDRA -> new Hall(2.3, 14, 13);
            case DRAGON -> new Hall(3, 17, 14);
            case WOLF -> new Hall(2, 13, 16);
            case SPHINX -> new Hall(12, 22, 5);
            case SOVEREIGN -> new Hall(1.5, 20, 12);
        };
    }

    /** The drawing on the floor of its hall. */
    static boolean drawn(Beast beast, int x, int z) {
        double far = Math.hypot(x, z), angle = Math.atan2(z, x);
        if (far > 23) return false;
        return switch (beast) {
            // Tongues of fire that turn.
            case SALAMANDER -> Math.sin(angle * 3 + far * .34) > .87;
            // A whirlwind.
            case ROC -> Math.sin(angle * 5 - far * .5) > .9;
            // Cracks from where it fell.
            case TITAN -> Math.abs(Math.sin(angle * 3.5 + .5 * Math.sin(far * .7))) * far < 1.1;
            // Waves.
            case LEVIATHAN -> Math.floorMod((int) Math.round(far + 1.6 * Math.sin(angle * 8)), 6) == 0;
            // Plates of a forge.
            case BEHEMOTH -> Math.max(Math.abs(x), Math.abs(z)) % 7 == 0 || Math.abs(x) == Math.abs(z) && far > 10;
            // Three roots.
            case HYDRA -> Math.abs(Math.sin(angle * 1.5 + far * .13)) * far < 1.4;
            // A flake of snow.
            case DRAGON -> Math.abs(Math.sin(angle * 3)) * far < 1.7 || Math.abs(Math.sin(angle * 3)) < .55 && (Math.abs(far - 11) < .6 || Math.abs(far - 17) < .6);
            // A moon that something is eating.
            case WOLF -> far < 15 && Math.hypot(x - 5, z + 2) > 12.5 || Math.abs(far - 19) < .5;
            // The face of a clock, close to midnight.
            case SPHINX -> Math.abs(far - 21) < .6 || far > 16 && far < 20 && Math.abs(Math.sin(angle * 6)) * far < 1.6 || x == 0 && z < 0 && far < 15 || Math.abs(x + z * .5) < .8 && z < 0 && far < 10;
            // Everything falls inwards.
            case SOVEREIGN -> (Math.abs(x) + Math.abs(z)) % 8 == 0;
        };
    }

    private static BlockState of(Block block) { return block.defaultBlockState(); }
    private void put(int x, int y, int z, Block block) { plan.furnish(x, y, z, of(block)); }
    private double grain(int x, int y, int z) { return plan.noise.grain(x, y, z, 61); }

    private void disc(int x, int y, int z, double radius, Block block) {
        int reach = (int) Math.ceil(radius);
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) if (Math.hypot(dx, dz) <= radius) put(x + dx, y, z + dz, block);
    }

    private void column(int x, int y, int z, int height, Block block) { for (int i = 0; i < height; i++) put(x, y + i, z, block); }

    /** One monument, never wider than two blocks around its middle. */
    void monument(int x, int y, int z, int height) {
        switch (kind.beast) {
            case SALAMANDER -> {
                // A chimney that is still lit.
                for (int i = 0; i < height; i++) disc(x, y + i, z, i == 0 ? 2.3 : i < height / 2 ? 1.5 : 1, grain(x, i, z) < .3 ? Blocks.MAGMA_BLOCK : i % 3 == 0 ? Blocks.SMOOTH_BASALT : Blocks.BLACKSTONE);
                put(x, y + height, z, Blocks.CAMPFIRE);
            }
            case ROC -> {
                // A nest on a column.
                int top = Math.max(4, height - 2);
                column(x, y, z, top, Blocks.QUARTZ_PILLAR);
                disc(x, y, z, 1, Blocks.SMOOTH_QUARTZ);
                disc(x, y + top, z, 2.3, Blocks.HAY_BLOCK);
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.hypot(dx, dz) > 1.5 && Math.hypot(dx, dz) <= 2.3) put(x + dx, y + top + 1, z + dz, Blocks.STRIPPED_BIRCH_WOOD);
                column(x, y + top + 1, z, 2, Blocks.CALCITE);
                put(x + 1, y + top + 1, z, Blocks.BONE_BLOCK);
            }
            case TITAN -> {
                // Two ribs of something larger, and amber between them.
                for (int i = 0; i < height; i++) {
                    int out = i < height - 2 ? 2 : i < height - 1 ? 1 : 0;
                    for (int side = -1; side <= 1; side += 2) put(x + side * out, y + i, z, Blocks.BONE_BLOCK);
                }
                for (int i = 0; i < Math.min(4, height - 3); i++) disc(x, y + i, z, i < 2 ? 1 : 0, i == 1 ? Blocks.SHROOMLIGHT : grain(x, i, z) < .5 ? Blocks.HONEYCOMB_BLOCK : Blocks.YELLOW_STAINED_GLASS);
            }
            case LEVIATHAN -> {
                // What is left of its aquarium.
                disc(x, y, z, 1.5, Blocks.DARK_PRISMARINE);
                for (int i = 1; i < height; i++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    boolean core = dx == 0 && dz == 0;
                    put(x + dx, y + i, z + dz, core ? i % 3 == 1 ? Blocks.SEA_LANTERN : i % 3 == 2 ? Blocks.DEAD_TUBE_CORAL_BLOCK : Blocks.PRISMARINE : dx != 0 && dz != 0 ? Blocks.DARK_PRISMARINE : Blocks.LIGHT_BLUE_STAINED_GLASS);
                }
                disc(x, y + height, z, 2.3, Blocks.PRISMARINE_BRICKS);
            }
            case BEHEMOTH -> {
                // A coil.
                disc(x, y, z, 2.3, Blocks.POLISHED_DEEPSLATE);
                for (int i = 1; i < height; i++) {
                    put(x, y + i, z, i % 3 == 2 ? Blocks.REDSTONE_BLOCK : Blocks.WAXED_COPPER_BLOCK);
                    if (i % 3 == 2) disc(x, y + i, z, i < height / 2 ? 2.3 : 1, Blocks.WAXED_COPPER_GRATE);
                }
                put(x, y + height, z, Blocks.WAXED_CHISELED_COPPER);
                put(x, y + height + 1, z, Blocks.LIGHTNING_ROD);
            }
            case HYDRA -> {
                // A tree with thorns that nobody planted.
                int lean = grain(x, 0, z) < .5 ? 1 : -1;
                for (int i = 0; i < height; i++) disc(x + (i > height / 2 ? lean : 0), y + i, z, i < 2 ? 1 : 0, Blocks.MANGROVE_WOOD);
                for (var side : Direction.Plane.HORIZONTAL) put(x + 2 * side.getStepX(), y, z + 2 * side.getStepZ(), grain(x, side.ordinal(), z) < .5 ? Blocks.MANGROVE_WOOD : Blocks.FLOWERING_AZALEA);
                var leaves = of(Blocks.FLOWERING_AZALEA_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
                for (int dx = -2; dx <= 2; dx++) for (int dy = -1; dy <= 2; dy++) for (int dz = -2; dz <= 2; dz++)
                    if (dx * dx + dy * dy * 1.5 + dz * dz <= 5.4 && grain(x + dx, dy, z + dz) < .85) plan.furnish(x + lean + dx, y + height + dy, z + dz, leaves);
            }
            case DRAGON -> {
                // Crystals that grew over a tomb.
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) put(x + dx, y, z + dz, dx == 0 ? Blocks.PACKED_ICE : Blocks.POLISHED_DEEPSLATE);
                int[][] crystals = {{0, 0, height}, {1, 1, height * 2 / 3}, {-1, 0, height / 2}, {0, -1, height * 3 / 5}, {-1, 2, height / 3}, {2, -1, height / 3}};
                for (var crystal : crystals) for (int i = 0; i < Math.max(1, crystal[2]); i++) put(x + crystal[0], y + i, z + crystal[1], i >= crystal[2] - 2 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE);
                put(x - 2, y, z - 1, Blocks.WITHER_SKELETON_SKULL);
            }
            case WOLF -> {
                // A fang of stone that points at the moon.
                for (int i = 0; i < height; i++) disc(x, y + i, z, i < height / 3 ? 1.5 : i < height * 2 / 3 ? 1 : 0, i % 5 == 4 ? Blocks.AMETHYST_BLOCK : grain(x, i, z) < .4 ? Blocks.COAL_BLOCK : Blocks.POLISHED_BLACKSTONE);
                put(x, y + height, z, Blocks.AMETHYST_CLUSTER);
            }
            case SPHINX -> {
                // An hourglass on a shelf of books.
                disc(x, y, z, 2.3, Blocks.CHISELED_QUARTZ_BLOCK);
                disc(x, y + 1, z, 1.5, Blocks.BOOKSHELF);
                double[] glass = {1.5, 1, 0, 1, 1.5};
                disc(x, y + 2, z, 1.5, Blocks.LAPIS_BLOCK);
                for (int i = 0; i < 5; i++) {
                    put(x, y + 3 + i, z, i < 2 ? Blocks.OCHRE_FROGLIGHT : Blocks.YELLOW_STAINED_GLASS);
                    disc(x, y + 3 + i, z, glass[i], Blocks.YELLOW_STAINED_GLASS);
                }
                disc(x, y + 8, z, 1.5, Blocks.LAPIS_BLOCK);
                for (int i = 9; i < height; i++) put(x, y + i, z, Blocks.QUARTZ_PILLAR);
            }
            case SOVEREIGN -> {
                // Stones that fall towards something else.
                put(x, y, z, Blocks.PURPUR_PILLAR);
                put(x, y + 1, z, Blocks.END_ROD);
                int low = 3 + (int) (3 * grain(x, 0, z));
                double[] stone = {0, 1, 1.5, 2.3, 1.5, 1, 0};
                for (int i = 0; i < stone.length; i++) disc(x, y + low + i, z, stone[i], i == 3 ? Blocks.PURPUR_BLOCK : grain(x, i, z) < .3 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
                put(x, y + low + 8, z, Blocks.PEARLESCENT_FROGLIGHT);
            }
        }
    }

    /** The room that no other dungeon has. Its middle is one block away from anything, and so are the ways from door to door. */
    void room(Blueprint.Room room) {
        int x = room.x(), y = room.floor(), z = room.z();
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) monument(x + dx * 7, y, z + dz * 7, 7 + (int) (3 * grain(dx, 1, dz)));
        for (int dx = -room.half(); dx <= room.half(); dx++) for (int dz = -room.half(); dz <= room.half(); dz++) {
            if (!plan.solid(new BlockPos(x + dx, y - 1, z + dz)) || !drawn(kind.beast, dx * 2, dz * 2)) continue;
            // Magma would hurt whoever only crosses the room.
            plan.set(x + dx, y - 1, z + dz, kind.accent());
        }
        middle(x, y, z);
    }

    private void middle(int x, int y, int z) {
        switch (kind.beast) {
            case SALAMANDER -> {
                disc(x, y, z, 1.5, Blocks.MAGMA_BLOCK);
                put(x, y + 1, z, Blocks.CAMPFIRE);
            }
            case ROC -> {
                disc(x, y, z, 1.5, Blocks.HAY_BLOCK);
                column(x, y + 1, z, 2, Blocks.CALCITE);
            }
            case TITAN -> {
                // Its skull.
                disc(x, y, z, 1.5, Blocks.BONE_BLOCK);
                disc(x, y + 1, z, 1.5, Blocks.BONE_BLOCK);
                disc(x, y + 2, z, 1, Blocks.HONEYCOMB_BLOCK);
            }
            case LEVIATHAN -> {
                disc(x, y, z, 1.5, Blocks.DARK_PRISMARINE);
                plan.furnish(x, y + 1, z, of(Blocks.CONDUIT).setValue(BlockStateProperties.WATERLOGGED, false));
            }
            case BEHEMOTH -> {
                disc(x, y, z, 1, Blocks.WAXED_CUT_COPPER);
                put(x, y + 1, z, Blocks.ANVIL);
            }
            case HYDRA -> {
                disc(x, y, z, 1, Blocks.MOSS_BLOCK);
                put(x, y + 1, z, Blocks.FLOWERING_AZALEA);
            }
            case DRAGON -> {
                // A tomb, left open.
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (dx != 0 || dz == -1) put(x + dx, y, z + dz, Blocks.POLISHED_DEEPSLATE);
                plan.furnish(x, y, z, of(Blocks.BONE_BLOCK).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
            }
            case WOLF -> {
                disc(x, y, z, 1, Blocks.AMETHYST_BLOCK);
                put(x, y + 1, z, Blocks.AMETHYST_CLUSTER);
            }
            case SPHINX -> {
                disc(x, y, z, 1, Blocks.CHISELED_BOOKSHELF);
                put(x, y + 1, z, Blocks.LECTERN);
            }
            case SOVEREIGN -> {
                // An empty throne.
                disc(x, y, z, 1.5, Blocks.OBSIDIAN);
                put(x, y + 1, z, Blocks.PURPUR_BLOCK);
                put(x + 1, y + 1, z, Blocks.PURPUR_PILLAR);
                put(x + 1, y + 2, z, Blocks.PURPUR_PILLAR);
            }
        }
    }

    /** Lanterns over the middle of the last room of a common dungeon. */
    void lanterns(int x, int top, int z, int links) {
        for (int k = 1; k <= links; k++) put(x, top - k, z, Blocks.CHAIN);
        plan.furnish(x, top - links - 1, z, kind.lantern().setValue(LanternBlock.HANGING, true));
    }
}
