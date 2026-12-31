package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.dungeon.Blueprint.Role;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;

public final class DungeonChecks {
    private static final int SEEDS = Integer.getInteger("dungeon.seeds", 12);

    private DungeonChecks() {}

    public static void verify() {
        // No two dungeons of a beast share their way, their hall and their drawing.
        var shapes = new HashSet<String>();
        for (var kind : DungeonKind.values()) if (kind.beast != null) check(shapes.add(Landmarks.hall(kind.beast).toString()), kind + " hall of another");
        long slowest = 0;
        for (var kind : DungeonKind.values()) for (int i = 0; i < SEEDS; i++) {
            long seed = i * 7919L + 13, start = System.nanoTime();
            var plan = Architect.draw(kind, seed, BuiltInRegistries.BLOCK.asLookup());
            slowest = Math.max(slowest, System.nanoTime() - start);
            verify(plan, kind + " " + seed);
        }
        var first = Architect.draw(DungeonKind.HERALD, 5, BuiltInRegistries.BLOCK.asLookup());
        var again = Architect.draw(DungeonKind.HERALD, 5, BuiltInRegistries.BLOCK.asLookup());
        check(first.low().equals(again.low()) && first.high().equals(again.high()), "same size");
        for (var pos : BlockPos.betweenClosed(first.low(), first.high())) check(first.at(pos) == again.at(pos), "same seed, same dungeon " + pos);
        System.out.println("Verificadas " + SEEDS * DungeonKind.values().length + " dungeons: cerradas, con camino hasta el jefe y todas las salas alcanzables (" + slowest / 1_000_000 + " ms la mas lenta).");
    }

    private static void verify(Blueprint plan, String name) {
        for (var entry : plan.sections().long2ObjectEntrySet()) {
            var section = SectionPos.of(entry.getLongKey());
            for (int i = 0; i < 4096; i++) {
                var state = entry.getValue()[i];
                if (state == null) continue;
                int x = section.minBlockX() + (i & 15), y = section.minBlockY() + (i >> 8), z = section.minBlockZ() + (i >> 4 & 15);
                check(y > 1 && y < 254, name + " height " + y);
                if (!state.blocksMotion()) for (var side : Direction.values())
                    check(plan.at(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ()) != null, name + " open wall at " + x + " " + y + " " + z);
                else if (state.getBlock() instanceof FallingBlock) check(plan.at(x, y - 1, z) != null, name + " loose " + state);
                check(!state.is(Blocks.ICE) && state.getFluidState().isEmpty(), name + " melting or fluid " + state);
            }
        }
        var kind = plan.kind;
        check(plan.rooms.size() == kind.road().length + kind.branches().length + 1 && plan.rooms.size() < 31, name + " rooms");
        long seals = plan.rooms.stream().filter(Blueprint.Room::sealed).count();
        check(seals == plan.lamps.size() && seals >= (kind.common() ? 2 : 3) && seals <= 4, name + " seals " + seals);
        for (var lamp : plan.lamps) check(plan.at(lamp) == kind.lamp() && plan.open(lamp.getX() - 1, lamp.getY(), lamp.getZ()), name + " hidden lamp");
        int chests = plan.rooms.stream().mapToInt(room -> switch (room.role()) { case HALL, LANDMARK, SECRET -> 1; case TREASURE -> 2; default -> 0; }).sum();
        check(!plan.traps.isEmpty() && plan.chests.size() == chests, name + " treasures " + plan.chests.size());
        // Only a beast has a room that no other dungeon has.
        check((plan.room(Role.LANDMARK) != null) == (kind.beast != null) && (plan.room(Role.ELITE) == null) == kind.common(), name + " own rooms");
        check(fits(plan, plan.arrival), name + " arrival");
        var reached = walk(plan, plan.arrival);
        for (var room : plan.rooms) if (room.role() != Role.BOSS)
            check(reached.stream().anyMatch(pos -> Math.abs(pos.getX() - room.x()) <= 2 && Math.abs(pos.getZ() - room.z()) <= 2 && Math.abs(pos.getY() - room.floor()) <= 1), name + " no way to " + room.role());
        for (var chest : plan.chests) check(reached.stream().anyMatch(pos -> pos.closerThan(chest.pos(), 2)), name + " chest");
        for (var mimic : plan.mimics) check(fits(plan, mimic), name + " mimic");
        check(reached.contains(plan.hallEntry), name + " no way to the hall");
        check(reached.stream().anyMatch(pos -> pos.closerThan(plan.boss, 3.5)), name + " no way to the boss " + plan.boss);
        check(reached.stream().anyMatch(pos -> pos.closerThan(plan.exit, 2)), name + " no way to the exit");
        // The boss needs as much room as its body.
        if (plan.kind != DungeonKind.GLADIATOR) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y < (plan.kind.beast == null ? 5 : 9); y++) check(open(plan, plan.boss.offset(x, y, z)), name + " boss room");
        for (var cell : plan.gate.cells()) check(plan.at(cell) != null, name + " gate");
    }

    private static boolean open(Blueprint plan, BlockPos pos) { return plan.plugs.contains(pos.asLong()) || plan.open(pos.getX(), pos.getY(), pos.getZ()); }

    private static boolean fits(Blueprint plan, BlockPos feet) { return open(plan, feet) && open(plan, feet.above()) && !open(plan, feet.below()); }

    /** Everywhere that someone can walk, climb one block, drop three or jump over two. */
    private static Set<BlockPos> walk(Blueprint plan, BlockPos from) {
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        seen.add(from);
        queue.add(from);
        while (!queue.isEmpty()) {
            var pos = queue.remove();
            for (var way : Direction.Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -3; dy--) {
                    var next = pos.relative(way).above(dy);
                    if (fits(plan, next) && (dy <= 0 || open(plan, pos.above(2))) && seen.add(next)) queue.add(next);
                }
                for (int far = 2; far <= 3 && open(plan, pos.relative(way, far - 1)) && open(plan, pos.relative(way, far - 1).above()) && open(plan, pos.relative(way, far - 1).above(2)); far++)
                    for (int side = -1; side <= 1; side++) {
                        var next = pos.relative(way, far).relative(way.getClockWise(), side);
                        if (fits(plan, next) && seen.add(next)) queue.add(next);
                    }
            }
        }
        return seen;
    }

    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}