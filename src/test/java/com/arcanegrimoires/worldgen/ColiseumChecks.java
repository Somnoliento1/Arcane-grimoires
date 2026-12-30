package com.arcanegrimoires.worldgen;

import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class ColiseumChecks {
    private ColiseumChecks() {}

    public static void verify() {
        for (long seed = 0; seed < 6; seed++) verify(new ColiseumShape(seed * 7919, seed % 2 == 0), "seed " + seed);
        check(ColiseumStructure.level(62, (x, z) -> 70) == 70, "plain");
        check(ColiseumStructure.level(62, (x, z) -> 70 + x / 16) == 70, "gentle slope");
        check(ColiseumStructure.level(62, (x, z) -> 70 + x / 4) == Integer.MIN_VALUE, "steep slope");
        check(ColiseumStructure.level(62, (x, z) -> x > 20 ? 55 : 64) == Integer.MIN_VALUE, "shore");
        System.out.println("Verificado el Coliseo: arena, portones, gradas alcanzables, altar y terreno.");
    }

    private static void verify(ColiseumShape shape, String name) {
        check(shape.column(0, 0).at(1).isAir() && solid(shape.column(0, 0).at(0)), name + " altar");
        // The champion needs 3 blocks of height and 3 of width through both great gates.
        for (int x = ColiseumShape.LONG - 3; x <= ColiseumShape.LONG + ColiseumShape.FACE + 3; x++) for (int side = -1; side <= 1; side += 2)
            for (int z = -1; z <= 1; z++) {
                if (!shape.column(x * side, z).building()) continue;
                check(solid(shape.column(x * side, z).at(0)), name + " gate floor " + x);
                for (int y = 1; y <= 3; y++) check(!solid(shape.column(x * side, z).at(y)), name + " gate blocked " + x * side + " " + y + " " + z);
            }
        // Walk from the sand: outside and the highest seats must both be within reach.
        var open = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var start = new BlockPos(3, 1, 0);
        open.add(start);
        seen.add(start);
        boolean outside = false, seats = false, honour = false, chest = false;
        while (!open.isEmpty()) {
            var feet = open.remove();
            double depth = ColiseumShape.depth(feet.getX(), feet.getZ());
            if (depth > ColiseumShape.FACE + 1) {
                outside = true;
                continue;
            }
            seats |= depth > 9 && feet.getY() >= 12;
            honour |= Math.abs(feet.getX()) < 4 && feet.getZ() < 0 && depth > 3 && depth < 6 && feet.getY() == 6;
            chest |= feet.equals(new BlockPos(4, 1, 20));
            for (Direction side : Direction.Plane.HORIZONTAL) for (int dy = 1; dy >= -3; dy--) {
                var next = feet.relative(side).above(dy);
                if (!stands(shape, next) || dy > 0 && solid(at(shape, feet.above(2)))) continue;
                if (seen.add(next)) open.add(next);
                break;
            }
        }
        check(outside, name + " no way out");
        check(seats, name + " upper seats out of reach");
        check(honour, name + " place of honour out of reach");
        check(chest, name + " cell out of reach");
        for (var pos : new BlockPos[]{new BlockPos(5, 1, 20), new BlockPos(-5, 1, -20)})
            check(at(shape, pos).isAir() && solid(at(shape, pos.below())), name + " chest spot");
    }

    private static BlockState at(ColiseumShape shape, BlockPos pos) { return shape.column(pos.getX(), pos.getZ()).at(pos.getY()); }

    private static boolean stands(ColiseumShape shape, BlockPos feet) {
        return feet.getY() >= 1 && solid(at(shape, feet.below())) && !solid(at(shape, feet)) && !solid(at(shape, feet.above()));
    }

    /** Natural ground outside counts as floor at height 0 only. */
    private static boolean solid(BlockState state) {
        return state != null && !state.is(Blocks.VINE) && (state.blocksMotion() || state.getBlock() instanceof StairBlock);
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
