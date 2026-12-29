package com.arcanegrimoires.worldgen;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The coliseum as a function of position, so each chunk can build its part alone and always agree with its neighbours.
 * The origin is the middle of the arena, at the height of its floor. X runs along the great gates. Depth is the distance
 * to the edge of the arena: negative on the sand, then the podium, the seats, and the outer wall.
 */
public final class ColiseumShape {
    /** Half axes of the arena. */
    public static final int LONG = 17, SHORT = 13;
    static final int TOP = 24;
    /** Depth of the outer face, and of the last fallen stone. */
    static final int FACE = 15, RUBBLE = 20;
    static final int HALF_X = LONG + RUBBLE, HALF_Z = SHORT + RUBBLE;
    /** The arches: one in the middle of each gate, and six between two gates. */
    private static final int BAYS = 28;
    private static final double BAY_WIDTH = 6.5;
    /** Direction of the side that fell down, away from every gate. */
    private static final double FALLEN = 2.3;
    private static final int WALL = 20;

    private final long seed;
    /** Desert ruins have no moss. */
    private final boolean dry;

    ColiseumShape(long seed, boolean dry) {
        this.seed = seed;
        this.dry = dry;
    }

    static double depth(int x, int z) {
        if (x == 0 && z == 0) return -SHORT;
        double f = Math.hypot(x / (double) LONG, z / (double) SHORT);
        double slope = Math.hypot(x / (double) (LONG * LONG), z / (double) (SHORT * SHORT));
        return f * (f - 1) / slope;
    }

    /** Height of the seats at this depth when they were new. */
    static int seat(double depth) {
        if (depth <= 1.2) return 3;
        if (depth <= 6.2) return 4 + (int) (depth - 1.2);
        if (depth <= 8.2) return 8;
        return 10 + (int) (Math.min(depth, 13) - 8.2);
    }

    Column column(int x, int z) { return new Column(x, z); }

    /** Even noise from 0 to 1, one value per position. */
    private double grain(int x, int y, int z, int salt) {
        long h = seed + salt * 0x9E3779B97F4A7C15L + x * 0x632BE59BD9B4E019L + y * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
    }

    /** The same noise blended over patches of this size. */
    private double patch(int x, int y, int z, int size, int salt) {
        int cx = Math.floorDiv(x, size), cy = Math.floorDiv(y, size), cz = Math.floorDiv(z, size);
        double fx = Mth.smoothstep(Math.floorMod(x, size) / (double) size), fy = Mth.smoothstep(Math.floorMod(y, size) / (double) size),
                fz = Mth.smoothstep(Math.floorMod(z, size) / (double) size);
        return Mth.lerp3(fx, fy, fz, grain(cx, cy, cz, salt), grain(cx + 1, cy, cz, salt), grain(cx, cy + 1, cz, salt), grain(cx + 1, cy + 1, cz, salt),
                grain(cx, cy, cz + 1, salt), grain(cx + 1, cy, cz + 1, salt), grain(cx, cy + 1, cz + 1, salt), grain(cx + 1, cy + 1, cz + 1, salt));
    }

    private static BlockState of(Block block) { return block.defaultBlockState(); }

    final class Column {
        final int x, z;
        final double depth;
        /** Position along the ring in bays, and blocks from the middle of the nearest arch. */
        private final double bay, off;
        /** From 0 where the wall stands to 1 where it fell. */
        private final double ruin;
        /** Highest block still standing. */
        final int top;
        private final Direction outward;

        private Column(int x, int z) {
            this.x = x;
            this.z = z;
            depth = depth(x, z);
            double angle = Mth.atan2(z / (double) (SHORT + 14), x / (double) (LONG + 14));
            bay = Mth.positiveModulo(angle * BAYS / Mth.TWO_PI, BAYS);
            off = (bay - Math.round(bay)) * BAY_WIDTH;
            ruin = Mth.smoothstep(Mth.clamp((Math.cos(angle - FALLEN) - .05) / .8, 0, 1));
            double dx = x / (double) (LONG * LONG), dz = z / (double) (SHORT * SHORT);
            outward = Math.abs(dx) >= Math.abs(dz) ? x >= 0 ? Direction.EAST : Direction.WEST : z >= 0 ? Direction.SOUTH : Direction.NORTH;
            double jag = (patch(x, 0, z, 4, 1) - .5) * 9 + (grain(x, 0, z, 2) - .5) * 1.6;
            double standing = WALL + 3 - 16.5 * ruin + jag + Math.max(0, 13 - depth) * .9;
            int whole = depth <= 0 ? 0 : depth <= 13 ? seat(depth) : depth <= FACE ? WALL : pilaster() ? 14 : 0;
            if (box()) whole = 5;
            // A pediment over each great gate.
            if (portal()) whole = 8 + (6 - Math.abs(z)) / 2;
            top = Math.max(0, Math.min(whole, (int) standing));
        }

        private boolean pilaster() { return depth <= FACE + 1 && Math.abs(off) > 2.2; }
        /** Whether anything but fallen stone belongs here. */
        boolean building() { return depth <= FACE || pilaster() || portal(); }
        /** The front of a great gate, which stands out from the wall. */
        private boolean portal() { return depth > FACE && depth <= FACE + 3 && Math.abs(z) <= 5 && Math.abs(x) > LONG; }
        boolean greatGate() { return Math.abs(z) <= 2 && depth > 0; }
        private boolean lesserGate() { return Math.abs(x) <= 1 && depth > 0; }
        /** The place of honour, over one of the lesser gates. */
        private boolean box() { return z < 0 && Math.abs(x) <= 4 && depth > 1.2 && depth <= 6.8; }
        private boolean corridor() { return depth > 11 && depth <= 13; }

        /** Blocks sideways from the nearest diagonal, where the stairs and the upper doors are. */
        private double diagonal() {
            double from = Mth.positiveModulo(bay, 7) - 3.5;
            return from * BAY_WIDTH * (depth + 14) / 28;
        }

        /** The two flights of steps that join the sand and the seats. */
        private boolean steps() {
            return depth > -4 && depth <= 1.2 && Math.abs(diagonal()) <= 1.3 && (bay < 7 || bay > 14 && bay < 21);
        }

        private boolean open(int y) {
            if (y < 1) return false;
            if (greatGate() && (y <= 4 || y == 5 && Math.abs(z) <= 1)) return true;
            if (lesserGate() && y <= 4) return true;
            // A cell beside each lesser gate, on opposite hands.
            int hand = z > 0 ? x : -x, row = Math.abs(z);
            if (hand >= 3 && hand <= 5 && row >= 18 && row <= 21 && y <= 3 || hand == 2 && row == 19 && y <= 2) return true;
            if (corridor()) return y <= 4 || y == 5 && depth > 11.5 && depth <= 12.5 || y >= 9 && y <= 11;
            if (depth > 13) {
                double side = Math.abs(off);
                return side <= 1.7 && y <= 4 || side <= .9 && y == 5 || side <= 1.5 && y >= 9 && y <= 12 || side <= .8 && y == 13
                        || side <= .6 && (y == 16 || y == 17);
            }
            return depth > 8.2 && y >= 9 && y <= 11 && Math.abs(diagonal()) <= 1.2;
        }

        /** The block at this height, air included, or null to leave the ground as it was. */
        BlockState at(int y) {
            if (!building()) return fallen(y);
            if (y <= 0) return y == 0 ? floor() : of(Blocks.SANDSTONE);
            if (depth <= 0) return sand(y);
            if (steps()) {
                int height = Mth.clamp((int) Math.floor(depth + 5), 1, 4);
                return y < height ? stone(y) : y == height ? stairs() : Blocks.AIR.defaultBlockState();
            }
            if (open(y)) return inside(y);
            if (y <= top) return standing(y);
            return above(y);
        }

        private BlockState floor() {
            double grain = grain(x, 0, z, 3), wide = patch(x, 0, z, 5, 4);
            if (depth > 0) return of(grain < .5 ? Blocks.SMOOTH_SANDSTONE : grain < .8 ? Blocks.CUT_SANDSTONE : grain < .92 || dry ? Blocks.SANDSTONE : Blocks.MOSSY_COBBLESTONE);
            int ring = Math.max(Math.abs(x), Math.abs(z));
            if (ring <= 2) return of(ring == 2 ? Blocks.CHISELED_SANDSTONE : Blocks.SMOOTH_SANDSTONE);
            if (wide > .7) return of(grain < .45 ? Blocks.PACKED_MUD : Blocks.SANDSTONE);
            return of(wide < .14 && grain < .5 ? Blocks.RED_SAND : grain > .93 ? Blocks.SANDSTONE : Blocks.SAND);
        }

        /** Four broken columns stand on the sand, to hide behind. */
        private BlockState sand(int y) {
            if (steps()) {
                int height = (int) Math.floor(depth + 5);
                return y < height ? stone(y) : y == height ? stairs() : Blocks.AIR.defaultBlockState();
            }
            int cx = Math.abs(x) - 8, cz = Math.abs(z) - 5;
            if (cx >= 0 && cx <= 1 && cz >= 0 && cz <= 1) {
                int height = new int[]{5, 2, 3, 6}[(x > 0 ? 1 : 0) + (z > 0 ? 2 : 0)] - (cx + cz == 2 ? 1 : 0);
                if (y == 1) return of(Blocks.CHISELED_SANDSTONE);
                if (y < height) return of(Blocks.CUT_SANDSTONE);
                if (y == height) return grain(x, y, z, 5) < .5 ? of(Blocks.CUT_SANDSTONE) : of(Blocks.CUT_SANDSTONE_SLAB);
            }
            int bx = Math.abs(x);
            if (y == 3 && (bx == 4 && Math.abs(z) == 12 || bx == 7 && Math.abs(z) == 11))
                return of(Blocks.RED_WALL_BANNER).setValue(WallBannerBlock.FACING, z > 0 ? Direction.NORTH : Direction.SOUTH);
            return Blocks.AIR.defaultBlockState();
        }

        private BlockState inside(int y) {
            // Both great gates keep their portcullis half raised.
            if (greatGate() && depth > 2 && depth <= 3 && y >= 4) return of(Blocks.IRON_BARS).setValue(IronBarsBlock.NORTH, true).setValue(IronBarsBlock.SOUTH, true);
            if (depth > 14 && y == 9 && !lesserGate() && !greatGate()) return y <= top ? of(Blocks.SANDSTONE_WALL) : Blocks.AIR.defaultBlockState();
            if (corridor() && !greatGate() && !lesserGate()) {
                double grain = grain(x, y, z, 6);
                if (y == 1 && ruin > .35 && grain < ruin * .6) return stone(y);
                if (y == 4 && grain < .05) return of(Blocks.COBWEB);
            }
            return Blocks.AIR.defaultBlockState();
        }

        private BlockState standing(int y) {
            if (depth <= 1.2) return y == 2 ? of(grain(x, y, z, 7) < .8 ? Blocks.RED_TERRACOTTA : Blocks.TERRACOTTA) : of(y == 3 ? Blocks.SMOOTH_SANDSTONE : Blocks.CUT_SANDSTONE);
            if (box()) return y == 5 ? of((x + z & 1) == 0 ? Blocks.SMOOTH_QUARTZ : Blocks.RED_TERRACOTTA) : stone(y);
            // The gallery is dark, so the arches stand out against it.
            if (depth > 9.6 && depth <= 11 && y < top) return of(grain(x, y, z, 9) < .7 ? Blocks.MUD_BRICKS : Blocks.BROWN_TERRACOTTA);
            if (depth <= 13) {
                boolean seat = y == top && top == seat(depth) && (depth <= 6.2 || depth > 8.2);
                return seat && grain(x, y, z, 8) > .12 ? stairs() : stone(y);
            }
            if (portal()) {
                if (y == 7) return of(Math.abs(z) == 5 ? Blocks.CHISELED_SANDSTONE : Blocks.RED_TERRACOTTA);
                return of(y == 6 || y >= 8 ? Blocks.SMOOTH_SANDSTONE : Math.abs(z) == 4 ? Blocks.QUARTZ_PILLAR : Blocks.CUT_SANDSTONE);
            }
            if (depth > FACE) return y == 7 || y == 14 ? of(Blocks.CHISELED_SANDSTONE) : of(Blocks.CUT_SANDSTONE);
            if (y == 7 || y == 14 || y == WALL) return of(Blocks.SMOOTH_SANDSTONE);
            // The arches are lined with dressed stone.
            double side = Math.abs(off);
            if (y <= 6 && side <= 2.4 && side > .8 || y > 8 && y <= 13 && side <= 2.2 && side > .7) return of(grain(x, y, z, 9) < .85 ? Blocks.SMOOTH_SANDSTONE : Blocks.PACKED_MUD);
            return stone(y);
        }

        private BlockState above(int y) {
            if (depth <= 1.2) {
                if (brazier()) return y == 4 ? of(Blocks.CHISELED_SANDSTONE) : y == 5 ? of(Blocks.CAMPFIRE).setValue(CampfireBlock.SIGNAL_FIRE, false) : Blocks.AIR.defaultBlockState();
                if (y == 4 && grain(x, y, z, 10) > .2) return of(Blocks.SANDSTONE_WALL);
            } else if (box()) {
                return honour(y);
            } else if (depth > 7.2 && depth <= 8.2 && y == 9 && Math.round(bay) % 7 == 2 && Math.abs(off) <= 1.5) {
                return stairs();
            } else if (y == top + 1 && top > 0 && ruin > .2 && depth > 8.2 && !open(top)) {
                // Loose stones along the broken edge.
                double grain = grain(x, y, z, 11);
                if (grain < .16) return of(Blocks.SANDSTONE_SLAB);
                if (grain < .24) return of(Blocks.SANDSTONE_WALL);
            }
            return Blocks.AIR.defaultBlockState();
        }

        private boolean brazier() {
            for (int angle : new int[]{20, 66, 114, 160, 200, 246, 294, 340}) {
                double turn = Math.toRadians(angle);
                if (x == Math.round((LONG + .8) * Math.cos(turn)) && z == Math.round((SHORT + .8) * Math.sin(turn))) return true;
            }
            return false;
        }

        /** Marble columns, a torn red canopy and an empty throne. */
        private BlockState honour(int y) {
            boolean front = depth <= 2.2, back = depth > 5.4 && depth <= 6.4;
            if (Math.abs(x) == 4 && (front || back) && y <= 9) return of(Blocks.QUARTZ_PILLAR);
            if (y == 10 && depth <= 6.4) return Math.abs(x) == 4 || front || back ? of(Blocks.SMOOTH_QUARTZ_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM)
                    : patch(x, y, z, 3, 12) < .62 ? of(Blocks.RED_WOOL) : Blocks.AIR.defaultBlockState();
            if (y == 6 && x == 0) {
                if (depth > 4.4 && depth <= 5.4) return of(Blocks.QUARTZ_STAIRS).setValue(StairBlock.FACING, Direction.NORTH);
                if (depth <= 4.4) return of(Blocks.RED_CARPET);
            }
            return Blocks.AIR.defaultBlockState();
        }

        private BlockState stairs() {
            return of(grain(x, 0, z, 13) < .6 ? Blocks.SANDSTONE_STAIRS : Blocks.SMOOTH_SANDSTONE_STAIRS)
                    .setValue(StairBlock.FACING, outward).setValue(StairBlock.HALF, Half.BOTTOM);
        }

        private BlockState stone(int y) {
            double grain = grain(x, y, z, 14), age = patch(x, y, z, 5, 15);
            if (!dry && y < 7 && age > .6 && grain < .55) return of(grain < .3 ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSSY_STONE_BRICKS);
            if (age < .3 && grain < .4) return of(grain < .22 ? Blocks.MUD_BRICKS : Blocks.PACKED_MUD);
            return of(grain < .45 ? Blocks.SANDSTONE : grain < .72 ? Blocks.SMOOTH_SANDSTONE : grain < .95 ? Blocks.CUT_SANDSTONE : Blocks.CHISELED_SANDSTONE);
        }

        /** Outside the walls: heaps of stone under the fallen side, and vines on what still stands. */
        private BlockState fallen(int y) {
            if (y < 1 || depth > RUBBLE || greatGate() || lesserGate()) return null;
            double heap = ruin * 4.2 * (1 - (depth - FACE) / (RUBBLE - FACE)) + (patch(x, 0, z, 3, 16) - .55) * 3;
            if (ruin > .15 && y <= heap) return stone(y);
            if (dry || depth > FACE + 2 || y < 2 || y > 18 || patch(x, y / 3, z, 4, 17) < .56) return null;
            var wall = new Column(x - outward.getStepX(), z - outward.getStepZ());
            if (!wall.building() || wall.open(y) || y > wall.top) return null;
            return of(Blocks.VINE).setValue(VineBlock.getPropertyForFace(outward.getOpposite()), true);
        }
    }
}
