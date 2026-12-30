package com.arcanegrimoires.worldgen;

import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class CastleChecks {
    private CastleChecks() {}

    public static void verify() {
        for (long seed = 0; seed < 8; seed++) verify(new CastleShape(seed * 7919), "castle " + seed);
        System.out.println("Verificado el castillo en ruinas: Grial, nave despejada, columnas, cofres alcanzables y salida.");
    }

    private static void verify(CastleShape shape, String name) {
        check(at(shape, CastleShape.GRAIL).isAir() && at(shape, CastleShape.GRAIL.above()).isAir() && solid(at(shape, CastleShape.GRAIL.below())), name + " grail");
        check(CastleShape.GRAIL.getZ() == -CastleShape.GRAIL_TO_CENTER && CastleShape.GRAIL.getY() == 4, name + " the Grail faces the middle of the hall");
        // The nave is where they fight: level and empty between the gate and the dais.
        for (int x = -4; x <= 4; x++) for (int z = -12; z <= CastleShape.HALL_Z; z++) {
            check(solid(shape.column(x, z).at(0)), name + " nave floor");
            for (int y = 1; y <= 4; y++) check(!solid(shape.column(x, z).at(y)), name + " nave blocked " + x + " " + y + " " + z);
        }
        for (int x : new int[]{-6, 6}) for (int z = -12; z <= 12; z += 6) for (int y = 1; y <= 3; y++)
            check(solid(shape.column(x, z).at(y)), name + " a pillar too low to hide behind");
        // Excalibur leaves whole what everybody stands on and what holds the Grail, and nothing else.
        for (int x = -CastleShape.HALL_X; x <= CastleShape.HALL_X; x++) for (int z = -CastleShape.HALL_Z; z <= CastleShape.HALL_Z; z++) {
            var column = shape.column(x, z);
            check(column.floor(0) && column.floor(-3), name + " floor that breaks");
            check(z <= -13 || column.floor(1) == column.at(1).getBlock() instanceof net.minecraft.world.level.block.CarpetBlock, name + " unbreakable over the floor");
        }
        for (int y = 0; y < 4; y++) check(shape.column(0, -17).floor(y), name + " the Grail loses what holds it");
        check(!shape.column(0, -17).floor(4) && !shape.column(6, 0).floor(1) && !shape.column(12, 0).floor(1), name + " unbreakable pillars or walls");
        check(!shape.column(CastleShape.HALF_X, 0).floor(0), name + " the field around it is no floor");
        // From the middle of the hall, both chests, the dais and the open country must be within reach.
        var open = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var start = new BlockPos(0, 1, 0);
        open.add(start);
        seen.add(start);
        boolean outside = false, dais = false;
        while (!open.isEmpty()) {
            var feet = open.remove();
            if (Math.abs(feet.getX()) >= CastleShape.HALF_X || Math.abs(feet.getZ()) >= CastleShape.HALF_Z) { outside = true; continue; }
            dais |= feet.equals(CastleShape.GRAIL.below().south());
            for (Direction side : Direction.Plane.HORIZONTAL) for (int dy = 1; dy >= -3; dy--) {
                var next = feet.relative(side).above(dy);
                if (!stands(shape, next) || dy > 0 && solid(at(shape, feet.above(2)))) continue;
                if (seen.add(next)) open.add(next);
                break;
            }
        }
        check(outside, name + " no way out");
        check(dais, name + " dais out of reach");
        for (var chest : CastleShape.CHESTS) check(seen.contains(chest), name + " chest out of reach " + chest);
    }

    private static BlockState at(CastleShape shape, BlockPos pos) { return shape.column(pos.getX(), pos.getZ()).at(pos.getY()); }

    private static boolean stands(CastleShape shape, BlockPos feet) {
        if (feet.getY() < 1 || solid(at(shape, feet)) || solid(at(shape, feet.above()))) return false;
        // Outside, the natural ground is the floor.
        return solid(at(shape, feet.below())) || feet.getY() == 1 && at(shape, feet.below()) == null;
    }

    private static boolean solid(BlockState state) { return state != null && (state.blocksMotion() || state.getBlock() instanceof StairBlock); }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
