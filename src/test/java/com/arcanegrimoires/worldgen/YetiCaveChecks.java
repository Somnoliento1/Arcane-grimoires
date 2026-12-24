package com.arcanegrimoires.worldgen;

import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

public final class YetiCaveChecks {
    private YetiCaveChecks() {}

    public static void verify() {
        var shape = YetiCaveShape.get(BuiltInRegistries.BLOCK.asLookup());
        for (var state : shape.palette) check(!state.is(Blocks.FROSTED_ICE) && !state.is(Blocks.ICE), "melting ice");
        verifySealed(shape);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            check(solid(shape, shape.yeti.offset(x, -1, z)), "yeti floor");
            for (int y = 0; y < 5; y++) check(!solid(shape, shape.yeti.offset(x, y, z)), "yeti headroom");
        }
        for (Rotation rotation : Rotation.values()) {
            var turned = new BlockPos(5, 0, -9).rotate(rotation);
            check(YetiCaveShape.unrotate(turned.getX(), turned.getZ(), rotation).equals(new BlockPos(5, 0, -9)), "rotation");
        }
        check(YetiCaveStructure.buried(shape.roof, 70, (x, z) -> 70), "plain");
        check(YetiCaveStructure.buried(shape.roof, 70, (x, z) -> 70 - (int) Math.hypot(x, z) / 5), "gentle hill");
        check(!YetiCaveStructure.buried(shape.roof, 70, (x, z) -> x > 5 ? 60 : 70), "ledge at the hole");
        check(!YetiCaveStructure.buried(shape.roof, 150, (x, z) -> x > 17 ? 80 : 150), "cliff");
        System.out.println("Verificada la cueva del yeti: cápsula cerrada, piso del yeti, rotaciones y terreno.");
    }

    /** Walks the open space from the yeti: it must meet the hole and never the untouched ground outside the casing. */
    private static void verifySealed(YetiCaveShape shape) {
        var open = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        open.add(shape.yeti);
        seen.add(shape.yeti);
        boolean exit = false;
        while (!open.isEmpty()) {
            var pos = open.remove();
            for (Direction side : Direction.values()) {
                var next = pos.relative(side);
                if (next.getY() > 0) {
                    check(shape.hole(pos.getX(), pos.getZ()), "roof open outside the hole " + pos);
                    exit = true;
                    continue;
                }
                int cell = shape.cell(next.getX(), next.getY(), next.getZ());
                check(cell != YetiCaveShape.OUTSIDE, "open wall " + next);
                if (cell != YetiCaveShape.CASING && !solid(shape, next) && seen.add(next)) open.add(next);
            }
        }
        check(exit, "no way in");
    }

    private static boolean solid(YetiCaveShape shape, BlockPos pos) {
        int cell = shape.cell(pos.getX(), pos.getY(), pos.getZ());
        return cell == YetiCaveShape.CASING || shape.palette[cell].blocksMotion();
    }

    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
