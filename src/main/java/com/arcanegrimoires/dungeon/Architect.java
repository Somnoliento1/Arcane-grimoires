package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.dungeon.Blueprint.Chest;
import com.arcanegrimoires.dungeon.Blueprint.Door;
import com.arcanegrimoires.dungeon.Blueprint.Role;
import com.arcanegrimoires.dungeon.Blueprint.Room;
import com.arcanegrimoires.dungeon.Blueprint.Trap;
import com.arcanegrimoires.worldgen.BossHalls;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws a dungeon: rooms on a grid whose way only goes east, north or south, so the hall of the boss always fits past the last one.
 * First the empty space, then a wall around all of it, then the furniture.
 */
final class Architect {
    static final int PITCH = 30;
    /** Height of the feet in the first room. */
    private static final int GROUND = 66, LOWEST = 58, HIGHEST = 74;
    /** From the wall of the last room to the hall of the boss. */
    private static final int APPROACH = 13;
    private static final int PIT = 10;
    private static final int CORRIDOR = 5;

    private final Blueprint plan;
    private final DungeonKind kind;
    private final HolderGetter<Block> blocks;
    private RandomSource random;

    private record Cell(int x, int z) { Cell to(Direction way) { return new Cell(x + way.getStepX(), z + way.getStepZ()); } }
    private record Link(Room from, Room to, Direction way, boolean hidden) {}
    private final List<Link> links = new ArrayList<>();

    private Architect(DungeonKind kind, long seed, HolderGetter<Block> blocks) {
        plan = new Blueprint(kind, seed);
        this.kind = kind;
        this.blocks = blocks;
    }

    static Blueprint draw(DungeonKind kind, long seed, HolderGetter<Block> blocks) {
        var architect = new Architect(kind, seed, blocks);
        for (int attempt = 0; ; attempt++) {
            architect.random = RandomSource.create(seed + attempt * 0x9E3779B97F4A7C15L);
            if (architect.layOut()) break;
            if (attempt > 500) throw new IllegalStateException("No room for a dungeon " + kind + " " + seed);
        }
        architect.build();
        return architect.plan;
    }

    // ---------- where the rooms go ----------

    private boolean layOut() {
        plan.rooms.clear();
        links.clear();
        Set<Cell> taken = new HashSet<>();
        var cells = new ArrayList<Cell>();
        var at = new Cell(0, 0);
        Direction last = null;
        var road = kind.road();
        for (int i = 0; i < road.length; i++) {
            if (i > 0) {
                var way = random.nextInt(5) < 2 ? Direction.EAST : random.nextBoolean() ? Direction.NORTH : Direction.SOUTH;
                if (last != null && way == last.getOpposite()) way = Direction.EAST;
                at = at.to(way);
                last = way;
            }
            if (!taken.add(at)) return false;
            cells.add(at);
            var room = room(road[i], at, i == 0 ? GROUND : next(plan.rooms.get(i - 1).floor()));
            if (i > 0) links.add(new Link(plan.rooms.get(i - 1), room, last, false));
            plan.rooms.add(room);
        }
        // Too straight or too folded a way is dull.
        int east = at.x();
        if (east < 1 || east > road.length - 2) return false;
        // A secret may also hang from the last room.
        var parents = java.util.stream.IntStream.range(0, road.length).filter(i -> road[i] == Role.COMBAT || road[i] == Role.HALL).toArray();
        var hidden = java.util.stream.IntStream.range(0, road.length).filter(i -> road[i] == Role.COMBAT || road[i] == Role.HALL || road[i] == Role.ANTE).toArray();
        for (var role : kind.branches()) if (!branch(role, role == Role.SECRET ? hidden : parents, cells, taken, east)) return false;
        return true;
    }

    private boolean branch(Role role, int[] parents, List<Cell> cells, Set<Cell> taken, int east) {
        for (int i = 0; i < 12; i++) {
            int parent = parents[random.nextInt(parents.length)];
            var way = Direction.from2DDataValue(random.nextInt(4));
            var at = cells.get(parent).to(way);
            if (at.x() > east || taken.contains(at)) continue;
            taken.add(at);
            var from = plan.rooms.get(parent);
            var room = room(role, at, next(from.floor()));
            links.add(new Link(from, room, way, role == Role.SECRET));
            plan.rooms.add(room);
            return true;
        }
        return false;
    }

    private int next(int floor) {
        int step = new int[]{-4, -3, 0, 0, 3, 4}[random.nextInt(6)];
        return Mth.clamp(floor + step, LOWEST, HIGHEST);
    }

    private Room room(Role role, Cell cell, int floor) {
        int half = switch (role) {
            case START -> 7;
            case COMBAT -> 9 + random.nextInt(2);
            // Any wider, and a trap would fall on the last step of its stairs.
            case GAP, LANDMARK -> 10;
            case HALL, ANTE -> 8;
            case ELITE -> 9;
            case TREASURE -> 7;
            default -> 4;
        };
        int height = switch (role) {
            case COMBAT -> 9 + random.nextInt(3);
            case GAP, ELITE -> 10;
            case LANDMARK -> 14;
            case ANTE -> 9;
            case SECRET -> 5;
            default -> 8;
        };
        return new Room(plan.rooms.size(), role, cell.x() * PITCH, floor, cell.z() * PITCH, half, height, new ArrayList<>());
    }

    // ---------- the empty space and its walls ----------

    private void build() {
        for (var room : plan.rooms) hollow(room);
        for (var link : links) corridor(link);
        var ante = plan.room(Role.ANTE);
        approach(ante);
        switch (kind) {
            case YETI -> cave(ante);
            case GLADIATOR -> coliseum(ante);
            case HERALD -> circle(ante);
            default -> { if (kind.common()) den(ante); else lair(ante); }
        }
        enclose();
        for (var room : List.copyOf(plan.rooms)) furnish(room);
        for (var link : links) lightCorridor(link);
        lampsOf(ante);
        findExit();
    }

    private boolean within(Room room, int dx, int y, int dz) {
        int half = room.half(), wide = Math.max(Math.abs(dx), Math.abs(dz));
        if (wide > half) return false;
        if (room.role() == Role.START && dx < 0 && Math.abs(dz) <= 3) return y <= 6;
        if (room.role() == Role.ANTE && dx > 0 && Math.abs(dz) <= 3 && y <= 7) return true;
        return switch (kind.shape()) {
            case HALL -> y < room.height() - (wide == half ? 1 : 0);
            case TEMPLE -> Math.abs(dx) + Math.abs(dz) <= half * 1.45 && y < room.height() + (half - wide) / 3 - 1;
            case CAVE -> {
                double reach = Math.pow(Math.abs(dx) / (half + .5), 2.6) + Math.pow(Math.abs(dz) / (half + .5), 2.6);
                double wobble = plan.noise.patch(room.x() + dx, y, room.z() + dz, 4, 31);
                yield reach <= 1 - .22 * wobble && y < room.height() * (1 - .45 * reach * reach) + 2 * wobble - .5;
            }
        };
    }

    private void hollow(Room room) {
        for (int dx = -room.half(); dx <= room.half(); dx++) for (int dz = -room.half(); dz <= room.half(); dz++) {
            for (int y = 0; y <= room.height() + 4; y++) if (within(room, dx, y, dz)) plan.set(room.x() + dx, room.floor() + y, room.z() + dz, Blueprint.AIR);
            if (room.role() == Role.GAP && within(room, dx, 0, dz)) for (int y = -PIT; y < 0; y++) plan.set(room.x() + dx, room.floor() + y, room.z() + dz, Blueprint.AIR);
        }
    }

    /** One slice of a corridor across its way. */
    private void slice(BlockPos feet, Direction way, int half, int height) {
        var side = way.getClockWise();
        for (int w = -half; w <= half; w++) for (int y = 0; y < height; y++) {
            if (y == height - 1 && Math.abs(w) == half) continue;
            var pos = feet.relative(side, w).above(y);
            if (plan.at(pos) == null) plan.set(pos, Blueprint.AIR);
        }
    }

    private void corridor(Link link) {
        var from = link.from();
        var to = link.to();
        var way = link.way();
        int half = link.hidden() ? 1 : 2, height = link.hidden() ? 3 : CORRIDOR;
        int change = to.floor() - from.floor(), first = from.half() + 3;
        var middle = from.middle();
        for (int s = from.half() - 3; s <= PITCH - to.half() + 3; s++) {
            int step = Mth.clamp(s - first + 1, 0, Math.abs(change));
            boolean stair = s >= first && s < first + Math.abs(change);
            // Going up, the step still stands on the lower floor; going down, it already does.
            int feet = change > 0 ? stair ? step - 1 : step : -step;
            var pos = middle.relative(way, s).above(feet);
            slice(pos, way, half, stair ? height + 1 : height);
            if (stair) for (int w = -half; w <= half; w++) plan.set(pos.relative(way.getClockWise(), w), stairs(change > 0 ? way : way.getOpposite()));
        }
        var out = new Door(middle.relative(way, from.half() + 1), way, half, height);
        from.doors().add(out);
        to.doors().add(new Door(to.middle().relative(way, -to.half() - 1), way.getOpposite(), half, height));
        if (link.hidden()) for (var cell : out.cells()) {
            if (plan.at(cell) == null) continue;
            plan.set(cell, kind.plug());
            plan.plugs.add(cell.asLong());
        }
        boolean trapped = !link.hidden() && from.role() == Role.COMBAT && (to.role() != Role.TREASURE || random.nextBoolean());
        if (trapped) {
            var at = middle.relative(way, PITCH - to.half() - 3).atY(to.floor());
            plan.traps.add(new Trap(at, way.getAxis()));
        }
    }

    private BlockState stairs(Direction up) {
        var block = switch (kind) {
            case YETI -> Blocks.DIORITE_STAIRS;
            case GLADIATOR -> Blocks.SMOOTH_SANDSTONE_STAIRS;
            case HERALD -> Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS;
            default -> kind.theme.stairs();
        };
        return block.defaultBlockState().setValue(StairBlock.FACING, up);
    }

    /** Puts a wall around everything that is open. */
    private void enclose() {
        record Wall(int x, int y, int z, int height) {}
        var walls = new ArrayList<Wall>();
        for (var entry : plan.sections().long2ObjectEntrySet()) {
            var section = SectionPos.of(entry.getLongKey());
            var cells = entry.getValue();
            for (int i = 0; i < 4096; i++) {
                if (cells[i] == null || cells[i].blocksMotion()) continue;
                int x = section.minBlockX() + (i & 15), y = section.minBlockY() + (i >> 8), z = section.minBlockZ() + (i >> 4 & 15), height = -1;
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    if (plan.at(x + dx, y + dy, z + dz) != null) continue;
                    if (height < 0) for (height = 0; height < 12 && plan.open(x, y - height - 1, z); ) height++;
                    walls.add(new Wall(x + dx, y + dy, z + dz, height + dy));
                }
            }
        }
        var states = new ArrayList<BlockState>(walls.size());
        for (var wall : walls) states.add(plan.open(wall.x, wall.y + 1, wall.z) ? kind.floor(plan.noise, wall.x, wall.y, wall.z)
                : plan.open(wall.x, wall.y - 1, wall.z) ? kind.ceiling(plan.noise, wall.x, wall.y, wall.z) : kind.wall(plan.noise, wall.x, wall.y, wall.z, wall.height));
        for (int i = 0; i < walls.size(); i++) {
            var wall = walls.get(i);
            if (plan.at(wall.x, wall.y, wall.z) == null) plan.set(wall.x, wall.y, wall.z, states.get(i));
        }
    }

    // ---------- the halls of the bosses ----------

    /** Leaves the way open from the last room to a hall that starts {@link #APPROACH} blocks past its wall. */
    private void approach(Room ante) {
        for (int s = ante.half() - 3; s <= ante.half() + APPROACH; s++) slice(ante.middle().relative(Direction.EAST, s), Direction.EAST, 2, CORRIDOR);
        plan.gate = new Door(ante.middle().relative(Direction.EAST, ante.half() + 1), Direction.EAST, 2, CORRIDOR);
    }

    private void hall(int x, int floor, int z, int half, int height, BlockPos entry) {
        plan.rooms.add(new Room(plan.rooms.size(), Role.BOSS, x, floor, z, half, height, new ArrayList<>()));
        plan.hallEntry = entry;
    }

    /** The iceberg of the horned yeti. A tunnel opens its western wall, and a bridge of ice crosses the moat to the plateau. */
    private void cave(Room ante) {
        int west = BossHalls.YETI_WEST, cx = ante.x() + ante.half() + APPROACH + west, cy = ante.floor() + 53, cz = ante.z();
        var yeti = BossHalls.yeti(blocks, (x, y, z, state) -> plan.set(cx + x, cy + y, cz + z, state));
        int feet = ante.floor();
        for (int x = -west; x <= -12; x++) {
            boolean tunnel = !plan.open(cx + x, feet + 2, cz) && x < -20;
            for (int z = -2; z <= 2; z++) {
                boolean floor = Math.abs(z) < 2 || tunnel;
                if (x < -18 && floor && !plan.solid(new BlockPos(cx + x, feet - 1, cz + z))) {
                    plan.set(cx + x, feet - 1, cz + z, (z == 0 ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE).defaultBlockState());
                    if (z != 0 && !tunnel && Math.floorMod(x, 3) != 0) plan.set(cx + x, feet - 2, cz + z, Blocks.PACKED_ICE.defaultBlockState());
                }
                for (int y = 0; y < CORRIDOR; y++) {
                    if (tunnel && y == CORRIDOR - 1 && Math.abs(z) == 2) continue;
                    var state = plan.at(cx + x, feet + y, cz + z);
                    if (state == null || state.blocksMotion()) plan.set(cx + x, feet + y, cz + z, Blueprint.AIR);
                }
            }
        }
        plan.boss = new BlockPos(cx, cy, cz).offset(yeti);
        hall(cx, cy - 55, cz, 44, 50, new BlockPos(cx - 30, feet, cz));
    }

    /** The coliseum of the champion, whole, in a cavern of its own. */
    private void coliseum(Room ante) {
        int rx = 48, rz = 44, top = 33, cx = ante.x() + ante.half() + APPROACH + rx - 3, ground = ante.floor() - 1, cz = ante.z();
        for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
            double flat = x * x / (double) (rx * rx) + z * z / (double) (rz * rz) + .08 * (plan.noise.patch(x, 0, z, 6, 41) - .5);
            if (flat > 1) continue;
            double height = top * Math.sqrt(1 - flat) + 3 * (plan.noise.patch(x, 3, z, 5, 42) - .5);
            for (int y = 1; y <= height; y++) plan.set(cx + x, ground + y, cz + z, Blueprint.AIR);
            plan.set(cx + x, ground, cz + z, (plan.noise.patch(x, 0, z, 5, 43) > .6 ? Blocks.PACKED_MUD : plan.noise.grain(x, 0, z, 44) < .6 ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE).defaultBlockState());
            // Loose sand would fall out of the world.
            plan.set(cx + x, ground - 1, cz + z, Blocks.SANDSTONE.defaultBlockState());
        }
        BossHalls.coliseum(plan.seed, (x, y, z, state) -> {
            plan.set(cx + x, ground + y, cz + z, state);
            if (joint(state)) plan.joints.add(new BlockPos(cx + x, ground + y, cz + z));
        });
        for (int x = -44; x <= 44; x += 8) for (int z = -40; z <= 40; z += 8) for (int y : new int[]{4, 16, 26}) glow(cx + x, ground + y, cz + z, y == 16 ? 13 : 10);
        plan.boss = new BlockPos(cx, ground + 1, cz);
        // The altar goes here once the rest stands.
        plan.set(plan.boss, Blueprint.AIR);
        hall(cx, ground + 1, cz, 48, 33, new BlockPos(cx - rx + 5, ground + 1, cz));
    }

    /** The circle of the herald, under a dome of obsidian. */
    private void circle(Room ante) {
        int r = 31, cx = ante.x() + ante.half() + APPROACH + r - 2, feet = ante.floor(), cz = ante.z();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double flat = Math.hypot(x, z);
            if (flat > r + .3) continue;
            double height = 13 + 13 * Math.sqrt(Math.max(0, 1 - flat * flat / (r * r)));
            for (int y = 0; y < height; y++) plan.set(cx + x, feet + y, cz + z, Blueprint.AIR);
            plan.set(cx + x, feet - 1, cz + z, sigil(x, z, flat));
        }
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI / 12 + Math.PI * i / 6;
            int px = cx + (int) Math.round(28 * Math.cos(angle)), pz = cz + (int) Math.round(28 * Math.sin(angle)), high = 9 + 3 * (i % 3);
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                boolean core = dx == 0 && dz == 0;
                int tall = core ? high : dx == 0 || dz == 0 ? high - 3 : 2;
                for (int y = 0; y < tall; y++) plan.furnish(px + dx, feet + y, pz + dz,
                        (y == 0 ? Blocks.POLISHED_BLACKSTONE : plan.noise.grain(px + dx, y, pz + dz, 45) < .22 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN).defaultBlockState());
            }
            plan.furnish(px, feet + high, pz, Blocks.AMETHYST_CLUSTER.defaultBlockState());
            glow(cx + (int) Math.round(20 * Math.cos(angle)), feet + 5, cz + (int) Math.round(20 * Math.sin(angle)), 9);
        }
        glow(cx, feet + 14, cz, 12);
        plan.boss = new BlockPos(cx, feet, cz);
        hall(cx, feet, cz, r, 27, new BlockPos(cx - r + 4, feet, cz));
    }

    /** Where a beast waits: a round hall under a dome, made of whatever its grimoire is made of. */
    private void lair(Room ante) {
        int r = 31, cx = ante.x() + ante.half() + APPROACH + r - 2, feet = ante.floor(), cz = ante.z();
        boolean cave = kind.shape() == DungeonKind.Shape.CAVE;
        var shape = Landmarks.hall(kind.beast);
        var landmarks = new Landmarks(plan);
        int low = shape.wall(), dome = shape.dome();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double flat = Math.hypot(x, z), rough = cave ? 5 * (plan.noise.patch(x, 0, z, 5, 51) - .5) : 0;
            double edge = Math.pow(Math.pow(Math.abs(x), shape.corners()) + Math.pow(Math.abs(z), shape.corners()), 1 / shape.corners());
            if (edge > r + .3) continue;
            double height = low + rough + dome * Math.sqrt(Math.max(0, 1 - edge * edge / (r * r)));
            for (int y = 0; y < height; y++) plan.set(cx + x, feet + y, cz + z, Blueprint.AIR);
            // The ring where the fight ends, and the drawing of its beast.
            boolean mark = Math.abs(flat - 24) < .7 || flat > 2 && Landmarks.drawn(kind.beast, x, z);
            plan.set(cx + x, feet - 1, cz + z, mark ? kind.accent() : flat <= 2 ? kind.pillar() : kind.floor(plan.noise, cx + x, feet - 1, cz + z));
        }
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI / 12 + Math.PI * i / 6;
            int px = cx + (int) Math.round(28 * Math.cos(angle)), pz = cz + (int) Math.round(28 * Math.sin(angle));
            // Two of them would stand in the way in.
            if (Math.abs(pz - cz) > 5 || px > cx) landmarks.monument(px, feet, pz, 7 + (int) (6 * plan.noise.grain(i, 0, 0, 52)));
            glow(cx + (int) Math.round(20 * Math.cos(angle)), feet + 5, cz + (int) Math.round(20 * Math.sin(angle)), 11);
            glow(cx + (int) Math.round(29 * Math.cos(angle + .26)), feet + 9, cz + (int) Math.round(29 * Math.sin(angle + .26)), 10);
        }
        // Teeth, roots or lamps from the ceiling, far above any head.
        for (int i = 0; i < 26; i++) {
            double angle = i * 2.4, far = 5 + 22 * Math.sqrt(plan.noise.grain(i, 1, 0, 54));
            int x = cx + (int) Math.round(far * Math.cos(angle)), z = cz + (int) Math.round(far * Math.sin(angle)), top = feet + low;
            while (plan.empty(x, top, z)) top++;
            if (cave) spike(x, top - 1, z, 3 + (int) (4 * plan.noise.grain(i, 2, 0, 54)), -1);
            else if (i % 2 == 0) {
                int links = 2 + (int) (4 * plan.noise.grain(i, 2, 0, 54));
                for (int k = 1; k <= links; k++) plan.furnish(x, top - k, z, Blocks.CHAIN.defaultBlockState());
                plan.furnish(x, top - links - 1, z, kind.lantern().setValue(LanternBlock.HANGING, true));
            }
        }
        glow(cx, feet + 14, cz, 13);
        plan.boss = new BlockPos(cx, feet, cz);
        hall(cx, feet, cz, r, low + dome + 3, new BlockPos(cx - r + 4, feet, cz));
    }

    /** Where a common dungeon ends: a hall of its own blocks, with room for a horde. */
    private void den(Room ante) {
        int r = 16, cx = ante.x() + ante.half() + APPROACH + r - 1, feet = ante.floor(), cz = ante.z(), low = 9;
        boolean cave = kind.shape() == DungeonKind.Shape.CAVE;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double flat = Math.hypot(x, z), edge = cave ? flat + 3 * plan.noise.patch(x, 0, z, 5, 55) : Math.max(Math.max(Math.abs(x), Math.abs(z)), (Math.abs(x) + Math.abs(z)) * .72);
            // The way in is never narrower than its door.
            if (edge > r + .3 && !(x < 0 && Math.abs(z) <= 2)) continue;
            double height = low + (cave ? 4 * (1 - flat / (r + 6)) : Math.abs(z) < 5 ? 4 : 0);
            for (int y = 0; y < height; y++) plan.set(cx + x, feet + y, cz + z, Blueprint.AIR);
            plan.set(cx + x, feet - 1, cz + z, Math.abs(flat - 10) < .6 || Math.abs(flat - 3) < .5 ? kind.accent() : kind.floor(plan.noise, cx + x, feet - 1, cz + z));
        }
        var landmarks = new Landmarks(plan);
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            for (int[] at : new int[][]{{11, 6}, {5, 11}}) {
                int px = cx + dx * at[0], pz = cz + dz * at[1];
                for (int y = 0; y < 20 && plan.empty(px, feet + y, pz); y++) plan.set(px, feet + y, pz, y == 0 ? kind.accent() : kind.pillar());
            }
            int lx = cx + dx * 6, lz = cz + dz * 3, top = feet + 4;
            while (plan.empty(lx, top, lz)) top++;
            landmarks.lanterns(lx, top, lz, 2);
            glow(cx + dx * 9, feet + 4, cz + dz * 9, 11);
            glow(cx + dx * 5, feet + 5, cz + dz * 5, 11);
        }
        plan.boss = new BlockPos(cx, feet, cz);
        hall(cx, feet, cz, r, low + 6, new BlockPos(cx - r + 4, feet, cz));
    }

    private BlockState sigil(int x, int z, double flat) {
        if (Math.abs(flat - 24) < .7 || Math.abs(flat - 9) < .6) return Blocks.CRYING_OBSIDIAN.defaultBlockState();
        double angle = Math.atan2(z, x), spoke = Math.abs(Math.sin(angle * 3)) * flat;
        if (flat > 9 && flat < 24 && spoke < 1.6) return Blocks.PURPUR_BLOCK.defaultBlockState();
        if (flat < 2.5) return Blocks.AMETHYST_BLOCK.defaultBlockState();
        double grain = plan.noise.grain(x, 0, z, 46);
        return (flat > 24 ? grain < .5 ? Blocks.OBSIDIAN : Blocks.BLACKSTONE : grain < .15 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.DEEPSLATE_TILES).defaultBlockState();
    }

    // ---------- furniture ----------

    private static boolean joint(BlockState state) {
        var block = state.getBlock();
        return block instanceof StairBlock || block instanceof net.minecraft.world.level.block.WallBlock || block instanceof net.minecraft.world.level.block.IronBarsBlock;
    }

    private void glow(int x, int y, int z, int level) { plan.furnish(x, y, z, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level)); }

    /** Hangs from the ceiling of this column, if it is high enough to walk under. */
    private void hang(int x, int floor, int z, int chain) {
        int y = floor + 3;
        while (y < floor + 20 && plan.empty(x, y, z)) y++;
        if (y - floor < 5 || plan.at(x, y, z) == null || !plan.at(x, y, z).blocksMotion()) return;
        int links = Math.min(chain, y - floor - 5);
        for (int i = 0; i < links; i++) plan.furnish(x, --y, z, Blocks.CHAIN.defaultBlockState());
        plan.furnish(x, y - 1, z, kind.lantern().setValue(LanternBlock.HANGING, true));
    }

    private void repaint(int x, int y, int z, BlockState state) { if (plan.at(x, y, z) != null && plan.at(x, y, z).blocksMotion()) plan.set(x, y, z, state); }

    private void ring(Room room, double radius) {
        for (int dx = -room.half(); dx <= room.half(); dx++) for (int dz = -room.half(); dz <= room.half(); dz++)
            if (Math.abs(Math.hypot(dx, dz) - radius) < .55) repaint(room.x() + dx, room.floor() - 1, room.z() + dz, kind.accent());
    }

    private void furnish(Room room) {
        if (room.role() == Role.BOSS) return;
        int x = room.x(), y = room.floor(), z = room.z(), half = room.half();
        if (room.role() == Role.GAP) { gap(room); return; }
        int out = Math.max(3, half / 2);
        if (room.role() == Role.SECRET) hang(x, y, z, 0);
        else for (var way : Direction.Plane.HORIZONTAL) hang(x + way.getStepX() * out, y, z + way.getStepZ() * out, 2);
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            if (room.role() != Role.SECRET && room.role() != Role.LANDMARK) pillar(room, x + dx * (half - 3), z + dz * (half - 3));
            glow(x + dx * (half - 2) / 2, y + 3, z + dz * (half - 2) / 2, 8);
            if (room.role() != Role.SECRET && room.role() != Role.LANDMARK) clutter(room, dx, dz);
        }
        switch (room.role()) {
            case START -> entrance(room);
            case COMBAT -> ring(room, 5);
            case ELITE -> {
                ring(room, 3);
                ring(room, 6);
                for (int i = 0; i < 6; i++) plan.furnish(x + (int) Math.round(6 * Math.cos(i * Math.PI / 3 + .5)), y, z + (int) Math.round(6 * Math.sin(i * Math.PI / 3 + .5)), candles(1 + i % 3));
            }
            case HALL -> camp(room);
            case LANDMARK -> {
                new Landmarks(plan).room(room);
                chest(new BlockPos(x + 4, y, z + 4), Direction.WEST, false);
            }
            case ANTE -> {
                for (int dx = -half + 2; dx <= half + APPROACH; dx++) for (int dz = -1; dz <= 1; dz++) if (dz == 0 || dx > 2) repaint(x + dx, y - 1, z + dz, dz == 0 ? kind.accent() : plan.at(x + dx, y - 1, z + dz));
            }
            case TREASURE -> hoard(room);
            case SECRET -> {
                var back = room.doors().getFirst().out().getOpposite();
                chest(room.middle().relative(back, half - 2), back.getOpposite(), true);
                for (int side = -1; side <= 1; side += 2) plan.furnish(room.middle().relative(back, half - 2).relative(back.getClockWise(), side).getX(), y,
                        room.middle().relative(back, half - 2).relative(back.getClockWise(), side).getZ(), candles(3));
            }
            default -> {}
        }
    }

    private BlockState candles(int count) {
        var block = switch (kind) { case YETI -> Blocks.LIGHT_BLUE_CANDLE; case GLADIATOR -> Blocks.RED_CANDLE; case HERALD -> Blocks.PURPLE_CANDLE; default -> kind.theme.candle(); };
        return block.defaultBlockState().setValue(CandleBlock.CANDLES, count).setValue(CandleBlock.LIT, true);
    }

    private void chest(BlockPos pos, Direction facing, boolean rich) {
        plan.set(pos, Blueprint.AIR);
        plan.chests.add(new Chest(pos, facing, rich));
    }

    private void pillar(Room room, int x, int z) {
        int floor = room.floor();
        switch (kind.shape()) {
            case CAVE -> {
                int high = 2 + random.nextInt(4), low = 2 + random.nextInt(3);
                spike(x, floor, z, high, 1);
                int top = floor + 3;
                while (top < floor + 20 && plan.empty(x, top, z)) top++;
                if (top - floor > high + low + 1) spike(x, top - 1, z, low, -1);
            }
            case HALL -> {
                for (int y = 0; y < 16 && plan.empty(x, floor + y, z); y++)
                    plan.set(x, floor + y, z, (y == 0 || !plan.empty(x, floor + y + 1, z) ? kind.theme == null ? Blocks.CHISELED_SANDSTONE : kind.theme.accent() : kind.pillar().getBlock()).defaultBlockState());
            }
            case TEMPLE -> {
                int high = room.role() == Role.START ? 3 : 4 + random.nextInt(3);
                for (int y = 0; y < high; y++) plan.furnish(x, floor + y, z, y == high - 1 ? kind.accent() : kind.pillar());
                if (kind.theme != null) { plan.furnish(x, floor + high, z, candles(4)); return; }
                plan.furnish(x, floor + high, z, Blocks.AMETHYST_CLUSTER.defaultBlockState());
                for (var side : Direction.Plane.HORIZONTAL) plan.furnish(x + side.getStepX(), floor, z + side.getStepZ(),
                        random.nextInt(3) == 0 ? Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.UP) : Blocks.POLISHED_BLACKSTONE_SLAB.defaultBlockState());
            }
        }
    }

    private void spike(int x, int y, int z, int length, int up) {
        for (int i = 0; i < length; i++) plan.furnish(x, y + i * up, z, i == length - 1 ? kind.accent() : kind.pillar());
        for (var side : Direction.Plane.HORIZONTAL) for (int i = 0; i < Math.max(1, length - 2 - random.nextInt(2)); i++)
            plan.furnish(x + side.getStepX(), y + i * up, z + side.getStepZ(), kind.pillar());
    }

    /** Small things in the corners. */
    private void clutter(Room room, int dx, int dz) {
        for (int i = 0; i < 4; i++) {
            int x = room.x() + dx * (room.half() - random.nextInt(3)), z = room.z() + dz * (room.half() - random.nextInt(3));
            // On the floor, and out of the way of the doors.
            if (Math.abs(x - room.x()) <= 3 || Math.abs(z - room.z()) <= 3 || plan.open(x, room.floor() - 1, z)) continue;
            var block = switch (kind) {
                case YETI -> new Block[]{Blocks.BONE_BLOCK, Blocks.SNOW, Blocks.SKELETON_SKULL, Blocks.SNOW, Blocks.DECORATED_POT};
                case GLADIATOR -> new Block[]{Blocks.DECORATED_POT, Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.DECORATED_POT, Blocks.SKELETON_SKULL};
                case HERALD -> new Block[]{Blocks.CHISELED_BOOKSHELF, Blocks.DECORATED_POT, Blocks.AMETHYST_CLUSTER, Blocks.PURPLE_CANDLE, Blocks.WITHER_SKELETON_SKULL};
                default -> kind.theme.clutter();
            };
            plan.furnish(x, room.floor(), z, block[random.nextInt(block.length)].defaultBlockState());
        }
        int x = room.x() + dx * room.half(), z = room.z() + dz * room.half();
        for (int y = room.height(); y > 3; y--) if (random.nextBoolean() && plan.empty(x, room.floor() + y, z)) { plan.set(x, room.floor() + y, z, Blocks.COBWEB.defaultBlockState()); break; }
        if (kind == DungeonKind.GLADIATOR && room.role() != Role.TREASURE) plan.furnish(room.x() + dx * 4, room.floor() + 5, room.z() + dz * room.half(),
                Blocks.RED_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, dz > 0 ? Direction.NORTH : Direction.SOUTH));
    }

    /** The door through which everyone came, against the western wall. */
    private void entrance(Room room) {
        int x = room.x() - room.half() + 1, y = room.floor(), z = room.z();
        for (int dz = -3; dz <= 3; dz++) for (int dy = 0; dy <= 6; dy++) {
            boolean hole = Math.abs(dz) <= 1 && dy < 4;
            if (hole) plan.set(x, y + dy, z + dz, Blueprint.AIR);
            else if (Math.abs(dz) <= 2 && dy <= 5 && !(Math.abs(dz) == 2 && dy == 5)) plan.set(x, y + dy, z + dz, dy == 4 && dz == 0 || dy == 0 ? kind.accent() : kind.pillar());
        }
        plan.wayOut = new BlockPos(x, y, z);
        plan.arrival = new BlockPos(x + 3, y, z);
        for (int dz = -2; dz <= 2; dz++) for (int dx = 1; dx <= 3; dx++) repaint(x + dx, y - 1, z + dz, Math.abs(dz) == 2 || dx == 3 ? kind.accent() : plan.at(x + dx, y - 1, z + dz));
    }

    /** Somewhere to breathe: a fire, tools and a few supplies. */
    private void camp(Room room) {
        int x = room.x(), y = room.floor(), z = room.z();
        plan.furnish(x + 4, y, z + 3, (kind == DungeonKind.GLADIATOR || kind.theme != null && !kind.theme.soul() ? Blocks.CAMPFIRE : Blocks.SOUL_CAMPFIRE).defaultBlockState().setValue(CampfireBlock.SIGNAL_FIRE, false));
        plan.furnish(x - 4, y, z - 3, Blocks.CRAFTING_TABLE.defaultBlockState());
        plan.furnish(x - 4, y, z + 3, Blocks.FURNACE.defaultBlockState());
        plan.furnish(x - 3, y, z + 4, Blocks.ENDER_CHEST.defaultBlockState());
        chest(new BlockPos(x + 4, y, z - 3), Direction.WEST, false);
    }

    private void hoard(Room room) {
        var back = room.doors().getFirst().out().getOpposite();
        var side = back.getClockWise();
        var wall = room.middle().relative(back, room.half() - 2);
        chest(wall.relative(side, 1), back.getOpposite(), true);
        chest(wall.relative(side, -2), back.getOpposite(), false);
        plan.mimics.add(room.middle().relative(side, random.nextBoolean() ? 3 : -3));
        for (int i = -1; i <= 1; i++) for (int s = -room.half() + 2; s <= room.half() - 3; s++) {
            var pos = room.middle().relative(back, s).relative(side, i).below();
            repaint(pos.getX(), pos.getY(), pos.getZ(), i == 0 ? kind.accent() : plan.at(pos));
        }
    }

    /** A pit crossed over broken pillars. The doors open on ledges, and an island waits in the middle. */
    private void gap(Room room) {
        int y = room.floor();
        island(room, room.middle(), 1);
        for (var door : room.doors()) {
            var way = door.out();
            var side = way.getClockWise();
            for (int s = 8; s <= room.half() + 1; s++) for (int w = -3; w <= 3; w++) column(room.middle().relative(way, s).relative(side, w));
            int drift = random.nextInt(3) - 1;
            for (int s = 4; s <= 5; s++) for (int w = 0; w <= 1; w++) column(room.middle().relative(way, s).relative(side, w + drift));
        }
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            hang(room.x() + dx * 5, y, room.z() + dz * 5, 2);
            glow(room.x() + dx * 5, y + 2, room.z() + dz * 5, 10);
            glow(room.x() + dx * 5, y - 5, room.z() + dz * 5, 7);
            var foot = room.middle().offset(dx * 6, -PIT, dz * 5);
            if (kind.shape() == DungeonKind.Shape.CAVE) spike(foot.getX(), foot.getY(), foot.getZ(), 5, 1);
        }
    }

    private void island(Room room, BlockPos middle, int half) {
        for (int dx = -half; dx <= half; dx++) for (int dz = -half; dz <= half; dz++) column(middle.offset(dx, 0, dz));
    }

    /** A pillar from the bottom of the pit up to the feet of this position. */
    private void column(BlockPos feet) {
        for (int y = 1; y <= PIT; y++) {
            var pos = feet.below(y);
            if (plan.empty(pos.getX(), pos.getY(), pos.getZ())) plan.set(pos, y == 1 ? kind.floor(plan.noise, pos.getX(), pos.getY(), pos.getZ()) : kind.wall(plan.noise, pos.getX(), pos.getY(), pos.getZ(), 1));
        }
    }

    private void lightCorridor(Link link) {
        if (link.hidden()) return;
        var middle = link.from().middle().relative(link.way(), PITCH / 2 + (link.from().half() - link.to().half()) / 2);
        int feet = Math.max(link.from().floor(), link.to().floor());
        for (int y = feet + 6; y > Math.min(link.from().floor(), link.to().floor()) + 2; y--) if (plan.empty(middle.getX(), y, middle.getZ())) {
            plan.set(middle.atY(y), kind.lantern().setValue(LanternBlock.HANGING, true));
            break;
        }
        for (var trap : plan.traps) for (int w = -2; w <= 2; w++) {
            var pos = trap.along() == Direction.Axis.X ? trap.pos().offset(0, 0, w) : trap.pos().offset(w, 0, 0);
            plan.furnish(pos.getX(), pos.getY(), pos.getZ(), kind.plate());
        }
    }

    private void lampsOf(Room ante) {
        var above = plan.gate.pos().above(6);
        // One for each seal.
        int seals = (int) plan.rooms.stream().filter(Room::sealed).count();
        for (int z = 1 - seals; z < seals; z += 2) {
            plan.set(above.offset(0, 0, z), kind.lamp());
            plan.lamps.add(above.offset(0, 0, z));
        }
        for (int s = 4; s < APPROACH; s += 5) {
            var pos = plan.gate.pos().relative(Direction.EAST, s).above(CORRIDOR - 1);
            plan.furnish(pos.getX(), pos.getY(), pos.getZ(), kind.lantern().setValue(LanternBlock.HANGING, true));
        }
        for (var room : plan.rooms) for (var door : room.doors()) for (var cell : door.cells()) if (plan.at(cell) != null && joint(plan.at(cell))) plan.joints.add(cell);
    }

    /** The closest place to the boss where a door of three by three can stand with room on both sides. */
    private void findExit() {
        for (int reach = 5; reach < 26; reach++) for (int i = 0; i < 24; i++) {
            double angle = Math.PI + Math.PI * i / 12;
            for (int dy = 4; dy >= -4; dy--) {
                var pos = plan.boss.offset((int) Math.round(reach * Math.cos(angle)), dy, (int) Math.round(reach * Math.sin(angle)));
                if (roomy(pos)) { plan.exit = pos; return; }
            }
        }
        throw new IllegalStateException("No way out of " + kind + " " + plan.seed);
    }

    private boolean roomy(BlockPos pos) {
        for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++) {
            if (plan.open(pos.getX() + x, pos.getY() - 1, pos.getZ() + z)) return false;
            for (int y = 0; y < 4; y++) if (!plan.open(pos.getX() + x, pos.getY() + y, pos.getZ() + z)) return false;
        }
        return true;
    }
}