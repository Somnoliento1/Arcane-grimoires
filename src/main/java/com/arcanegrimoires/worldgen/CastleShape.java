package com.arcanegrimoires.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Saber's ruined castle as a function of position: a great hall without a roof, a tower at each corner, and the Grail on a dais at the
 * north end. The origin is the middle of the hall, at the height of its floor. The gate opens to the south.
 */
public final class CastleShape {
    /** Half sizes of the hall, inside its walls. */
    static final int HALL_X = 11, HALL_Z = 20;
    private static final int WALL_X = HALL_X + 2, WALL_Z = HALL_Z + 2;
    private static final int RUBBLE = 6;
    static final int HALF_X = WALL_X + RUBBLE + 1, HALF_Z = WALL_Z + RUBBLE + 1, TOP = 27;
    /** Distance between two columns, and the height of the side walls. */
    private static final int BAY = 6, EAVES = 15, WHOLE = 16;
    private static final int TOWER_X = 13, TOWER_Z = 21;
    private static final double TOWER = 4.6, ROOM = 2.75;
    /** The two towers that still stand, one with its roof and one with its battlements, and what is left of the other two. */
    private static final int ROOFED = 17, LOOKOUT = 21;
    static final BlockPos GRAIL = new BlockPos(0, 4, -17);
    /** From the Grail to the middle of the hall, where Saber comes. */
    public static final int GRAIL_TO_CENTER = 17;
    static final BlockPos[] CHESTS = {new BlockPos(-13, 1, 23), new BlockPos(13, 1, -23)};

    private final RuinNoise noise;

    CastleShape(long seed) { noise = new RuinNoise(seed); }

    Column column(int x, int z) { return new Column(x, z); }

    private static BlockState of(Block block) { return block.defaultBlockState(); }
    private static BlockState air() { return Blocks.AIR.defaultBlockState(); }
    private static BlockState stairs(Block block, Direction up) { return of(block).setValue(StairBlock.FACING, up); }

    final class Column {
        final int x, z;
        private final int ax, az, bay;
        /** From the middle of the nearest tower. */
        private final double round;
        /** From 0 where the hall stands to 1 where its east side fell. */
        private final double ruin;
        /** Highest block of the wall still standing here. */
        private final int top;

        private Column(int x, int z) {
            this.x = x;
            this.z = z;
            ax = Math.abs(x);
            az = Math.abs(z);
            bay = Math.floorMod(z, BAY);
            round = Math.hypot(ax - TOWER_X, az - TOWER_Z);
            ruin = x < 0 ? 0 : Mth.smoothstep(Mth.clamp((10.5 - Math.abs(z - 1)) / 5.5, 0, 1));
            double jag = (noise.patch(x, 0, z, 4, 1) - .5) * 7 + (noise.grain(x, 0, z, 2) - .5) * 1.4;
            int whole = az > HALL_Z ? EAVES + (WALL_X - ax) * 3 / 5 : EAVES;
            top = Math.max(1, Math.min(whole, (int) (EAVES + (az > HALL_Z ? 7 : 1.5) - 13 * ruin + jag)));
        }

        boolean tower() { return round <= TOWER; }
        private boolean room() { return round <= ROOM; }
        private boolean hall() { return ax <= HALL_X && az <= HALL_Z; }
        private boolean wall() { return !hall() && ax <= WALL_X && az <= WALL_Z; }
        private boolean buttress() { return ax > WALL_X && ax <= WALL_X + 2 && bay <= 1 && az <= 13; }
        /** Whether anything but fallen stone belongs here. */
        boolean building() { return tower() || hall() || wall() || buttress(); }

        /** Blocks of the dais here: two steps on three sides. */
        private int dais() {
            int step = Math.max(ax - 4, z + 15);
            return !hall() || z > -13 || step > 2 ? 0 : step <= 0 ? 2 : 3 - step;
        }
        /** Whether this is what everybody stands on, its carpets included, or holds the Grail. */
        boolean floor(int y) {
            return building() && y <= dais() || x == GRAIL.getX() && z == GRAIL.getZ() && y < GRAIL.getY()
                    || hall() && y <= 3 && at(y).getBlock() instanceof CarpetBlock;
        }

        /** The block at this height, air included, or null to leave the ground as it was. */
        BlockState at(int y) {
            var roof = roof(y);
            if (roof != null) return roof;
            if (!building()) return fallen(y);
            if (y < 0) return of(Blocks.STONE_BRICKS);
            if (tower()) return tower(y);
            if (y == 0) return hall() ? floor() : stone(y);
            if (hall()) return inside(y);
            if (buttress()) return y <= Math.min(top, ax == WALL_X + 1 ? 11 : 7) ? y == (ax == WALL_X + 1 ? 11 : 7)
                    ? stairs(Blocks.STONE_BRICK_STAIRS, x > 0 ? Direction.WEST : Direction.EAST) : stone(y) : air();
            return wall(y);
        }

        // The walls.

        private boolean gate(int y) { return z > HALL_Z && (ax <= 2 && y <= 6 || ax <= 1 && y == 7 || ax == 0 && y == 8); }

        private BlockState wall(int y) {
            if (y > top) return y == top + 1 ? loose(y) : air();
            if (az > HALL_Z) {
                boolean inner = az == HALL_Z + 1;
                // The portcullis stayed up.
                if (gate(y)) return inner && y >= 6 ? of(Blocks.IRON_BARS).setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true) : air();
                if (z < 0) {
                    double rose = Math.hypot(x, y - 12);
                    if (rose <= 4.6) return inner ? glass(y, rose <= 1.2 ? Blocks.YELLOW_STAINED_GLASS_PANE : rose <= 2.4 ? Blocks.WHITE_STAINED_GLASS_PANE
                            : rose <= 3.6 ? Blocks.BLUE_STAINED_GLASS_PANE : Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, .1) : air();
                    if (rose <= 5.6) return of(Blocks.POLISHED_DIORITE);
                } else {
                    double eye = Math.hypot(x, y - 13);
                    if (eye <= 2.3) return inner ? glass(y, eye <= 1 ? Blocks.YELLOW_STAINED_GLASS_PANE : Blocks.BLUE_STAINED_GLASS_PANE, .4) : air();
                    if (eye <= 3.3 || ax == 3 && y <= 7 || ax == 2 && (y == 7 || y == 8) || ax == 1 && (y == 8 || y == 9) || ax == 0 && y == 9)
                        return of(Blocks.POLISHED_DIORITE);
                }
            } else if (az <= 17) {
                if (bay >= 2 && y >= 4 && y <= 11 || (bay == 3 || bay == 4) && y == 12) {
                    if (ax != HALL_X + 1) return air();
                    if (y == 4) return of(Blocks.STONE_BRICK_WALL);
                    return glass(y, (y + bay) % 4 == 0 ? Blocks.YELLOW_STAINED_GLASS_PANE : bay == 2 || bay == 5 ? Blocks.BLUE_STAINED_GLASS_PANE : Blocks.LIGHT_BLUE_STAINED_GLASS_PANE, .5);
                }
                if (bay >= 2 && (y == 12 || y == 13)) return of(Blocks.POLISHED_DIORITE);
            }
            return y == EAVES || y == 1 ? of(Blocks.POLISHED_ANDESITE) : stone(y);
        }

        /** What is left of a window. */
        private BlockState glass(int y, Block pane, double broken) {
            return noise.grain(x, y, z, 3) < broken + ruin || noise.patch(x, y, z, 3, 4) < .26 ? air() : of(pane);
        }

        private BlockState loose(int y) {
            double grain = noise.grain(x, y, z, 5);
            return grain < .18 ? of(Blocks.STONE_BRICK_SLAB) : grain < .28 ? of(Blocks.STONE_BRICK_WALL) : air();
        }

        // The hall.

        private BlockState floor() {
            double r = Math.hypot(x, z), grain = noise.grain(x, 0, z, 6);
            // The circle where Saber appears: two rings joined by golden rays.
            if (r <= 5.4 && grain > .05) return of(r > 4.4 || r > 1.5 && r <= 2.5 ? Blocks.BLUE_CONCRETE
                    : r < 1 || r > 2.5 && (x == 0 || z == 0 || ax == az && ax == 3) ? Blocks.YELLOW_TERRACOTTA : Blocks.CALCITE);
            if (noise.patch(x, 0, z, 5, 7) > .62) return of(grain < .5 ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSSY_STONE_BRICKS);
            if (grain < .1) return of(Blocks.CRACKED_STONE_BRICKS);
            return of((x + z & 1) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE);
        }

        private boolean pillar() { return (ax == 6 || ax == 7) && bay <= 1 && az <= 13; }

        /** What is left of this pillar. Those that hold an arch are whole. */
        private int pillar(int row) { return (x < 0 ? new int[]{WHOLE, 11, 13, 7, WHOLE} : new int[]{WHOLE, 6, 5, 9, WHOLE})[row + 2]; }

        /** Never lower than 3, so that each of them covers whoever stands behind it. */
        private int pillarTop() {
            int height = pillar(Math.floorDiv(z, BAY));
            return height == WHOLE ? WHOLE : height - (int) (noise.grain(x, 0, z, 20) * 2.9);
        }

        /** Two arches still cross the hall, over its first and last columns. Of the others there are only the springers of the west side. */
        private boolean arch(int y) {
            if (bay > 1 || az > 13) return false;
            boolean whole = z >= 12 || z < -10;
            if (!whole && (x > 0 || ax < 7 + (int) (noise.grain(0, y, z, 8) * 3))) return false;
            double under = 9 + 7.5 * Math.sqrt(1 - Mth.square(x / 11.6));
            return y >= under && y < under + 1.9 + (ax > 8 ? 1.5 : 0);
        }

        private BlockState inside(int y) {
            if (y <= dais()) {
                int step = Math.max(ax - 4, z + 15);
                if (y == 3 - step) return stairs(Blocks.POLISHED_DIORITE_STAIRS, z + 15 >= ax - 4 ? Direction.NORTH : x > 0 ? Direction.WEST : Direction.EAST);
                return of(y == 2 || step > 0 ? Blocks.POLISHED_DIORITE : Blocks.STONE_BRICKS);
            }
            if (y == 3 && x == 0 && z == GRAIL.getZ()) return of(Blocks.CHISELED_QUARTZ_BLOCK);
            if (y == 3 && ax == 3 && (z == -15 || z == -19)) return of(Blocks.CHISELED_STONE_BRICKS);
            if (y == 4 && ax == 3 && (z == -15 || z == -19)) return of(Blocks.WHITE_CANDLE).setValue(CandleBlock.CANDLES, z == -15 ? 4 : 3).setValue(CandleBlock.LIT, true);
            if (y == 3 && ax <= 1 && (z == -15 || z == -16)) return of(Blocks.BLUE_CARPET);

            if (arch(y)) return noise.grain(x, y, z, 9) < .75 ? of(Blocks.POLISHED_DIORITE) : stone(y);
            if (pillar() && y <= pillarTop()) {
                if (y == 1 || y == 13 && pillarTop() == WHOLE) return of(Blocks.CHISELED_STONE_BRICKS);
                if (y == pillarTop() && y > 3 && y < WHOLE && noise.grain(x, y, z, 21) < .45) return of(Blocks.QUARTZ_SLAB);
                return noise.grain(x, y, z, 10) < .82 ? of(Blocks.QUARTZ_PILLAR).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y) : of(Blocks.CALCITE);
            }
            if (ax == 5 && bay == 0 && az <= 13 && y == 8 && pillar(Math.floorDiv(z, BAY)) > 10)
                return of(Blocks.BLUE_WALL_BANNER).setValue(WallBannerBlock.FACING, x < 0 ? Direction.EAST : Direction.WEST);
            // Stone fell into the aisles, but never into the nave.
            double heap = ax < 8 ? 0 : ruin * (ax - 7) * 1.1 + (noise.patch(x, 0, z, 3, 11) - .62) * (ax - 7) * 1.6;
            if (y <= heap) return stone(y);
            if (y == 1 && ax <= 1 && z > -13 && Math.hypot(x, z) > 5.4 && noise.patch(x, 0, z, 3, 12) > .34) return of(Blocks.BLUE_CARPET);
            if (y == 1 && heap <= 0 && ax > 2 && noise.patch(x, 0, z, 5, 7) > .62 && noise.grain(x, y, z, 13) < .5) return of(Blocks.MOSS_CARPET);
            return ax == HALL_X ? vine(y, x > 0 ? Direction.EAST : Direction.WEST) : az == HALL_Z ? vine(y, z > 0 ? Direction.SOUTH : Direction.NORTH) : air();
        }

        // The towers.

        private int towerTop() {
            if (x < 0 && z > 0) return ROOFED;
            if (x > 0 && z < 0) return LOOKOUT;
            return Math.max(3, (int) ((z > 0 ? 9 : 12) + (noise.patch(x, 0, z, 4, 1) - .5) * 9 + (noise.grain(x, 0, z, 2) - .5) * 1.4));
        }

        private boolean whole() { return x < 0 == z > 0; }

        private BlockState tower(int y) {
            int roof = towerTop();
            if (room() && whole()) {
                boolean rungs = ax == 15 && az == TOWER_Z;
                if (rungs && y >= 1 && y <= roof) return of(Blocks.LADDER).setValue(LadderBlock.FACING, x > 0 ? Direction.WEST : Direction.EAST);
                if (y == 0) return of(Blocks.POLISHED_ANDESITE);
                if (y == 9 || y == roof) return of(y == roof ? Blocks.STONE_BRICKS : Blocks.DARK_OAK_PLANKS);
                if (y < roof) return y == 8 && ax == TOWER_X && az == TOWER_Z ? of(Blocks.LANTERN).setValue(LanternBlock.HANGING, true) : air();
            } else if (room()) {
                return y == 0 || y <= (noise.patch(x, 0, z, 3, 11) - .3) * 3 && !door() ? stone(y) : air();
            }
            if (y >= 1 && y <= 3 && door()) return air();
            if (y <= roof) {
                // Arrow slits on the outer sides.
                if ((ax == TOWER_X || az == TOWER_Z) && !(hall() || wall()) && (y % 7 == 5 || y % 7 == 6)) return air();
                return y % 7 == 0 && y > 0 ? of(Blocks.POLISHED_ANDESITE) : stone(y);
            }
            if (!whole()) return y == roof + 1 ? loose(y) : air();
            if (z < 0) return round > ROOM + .8 && (y == roof + 1 || y == roof + 2 && (ax + az & 1) == 0) ? stone(y) : air();
            return air();
        }

        /** Two blocks wide, from the corner of the hall. */
        private boolean door() { return ax >= 8 && ax <= 11 && (az == HALL_Z || az == HALL_Z - 1); }

        // Shared.

        private BlockState stone(int y) {
            double grain = noise.grain(x, y, z, 14), age = noise.patch(x, y, z, 5, 15);
            if (y < 9 && age > .58 && grain < .6) return of(grain < .2 ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSSY_STONE_BRICKS);
            if (age < .34 && grain < .5) return of(grain < .3 ? Blocks.ANDESITE : Blocks.CRACKED_STONE_BRICKS);
            return of(grain > .93 ? Blocks.CRACKED_STONE_BRICKS : grain > .86 ? Blocks.ANDESITE : Blocks.STONE_BRICKS);
        }

        private BlockState vine(int y, Direction wall) {
            if (y < 2 || noise.patch(x, y / 2, z, 4, 17) + (noise.grain(x, 0, z, 22) - .5) * .35 < .62) return air();
            var behind = column(x + wall.getStepX(), z + wall.getStepZ()).at(y);
            return behind != null && behind.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                    ? of(Blocks.VINE).setValue(VineBlock.getPropertyForFace(wall), true) : air();
        }

        /** Outside: the roof of the standing tower, the heap under the fallen side, and vines. */
        private BlockState fallen(int y) {
            if (y < 1) return null;
            if (ax > WALL_X && ax <= WALL_X + RUBBLE && az <= HALL_Z) {
                double heap = ruin * 3.6 * (1 - (ax - WALL_X) / (double) RUBBLE) + (noise.patch(x, 0, z, 3, 16) - .6) * 2.5;
                if (ruin > .15 && y <= heap) return stone(y);
                if (ax == WALL_X + 1) {
                    var vine = vine(y, x > 0 ? Direction.WEST : Direction.EAST);
                    return vine.isAir() ? null : vine;
                }
            }
            return null;
        }

        /** The pointed roof of the south-west tower, wider than the tower itself, with holes on the side of the hall. */
        private BlockState roof(int y) {
            if (x > 0 || z < 0 || y <= ROOFED) return null;
            double edge = 5.4 - (y - ROOFED - 1) * .62;
            if (round > edge || round < edge - 1.5 && y < TOP || x > -TOWER_X && noise.patch(x, y, z, 3, 18) < .3) return null;
            double grain = noise.grain(x, y, z, 19);
            return of(grain < .6 ? Blocks.BLUE_CONCRETE : grain < .82 ? Blocks.BLUE_TERRACOTTA : Blocks.DEEPSLATE_TILES);
        }
    }
}
