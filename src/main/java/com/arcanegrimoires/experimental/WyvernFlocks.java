package com.arcanegrimoires.experimental;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.entity.Marker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Natural pack spawner. Vanilla scatter attempts can leave just one survivor on a cliff. */
final class WyvernFlocks {
    private static final int MIN_HEIGHT = WyvernNestStructure.MIN_Y;
    private static final Set<Marker> NESTS = new HashSet<>();
    // Index loaded nest guardians, including those patrolling far from home.
    private static final Map<ServerLevel, Map<BlockPos, Set<WyvernEntity>>> GUARDS = new HashMap<>();
    private static final int ORBIT = 12;

    private WyvernFlocks() {}

    static void registerNests() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof WyvernEntity guard && guard.nestHome() != null) {
                GUARDS.computeIfAbsent(level, ignored -> new HashMap<>())
                        .computeIfAbsent(guard.nestHome(), ignored -> new HashSet<>()).add(guard);
            }
            if (entity instanceof Marker marker && level.dimension() == Level.OVERWORLD
                    && marker.getTags().contains("arcane_grimoires.wyvern_nest")) NESTS.add(marker);
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof Marker marker) NESTS.remove(marker);
            if (entity instanceof WyvernEntity guard && guard.nestHome() != null) {
                var homes = GUARDS.get(level);
                if (homes == null) return;
                var pack = homes.get(guard.nestHome());
                if (pack != null && pack.remove(guard) && pack.isEmpty()) homes.remove(guard.nestHome());
                if (homes.isEmpty()) GUARDS.remove(level);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            NESTS.clear();
            GUARDS.clear();
        });
    }

    // A template contains one persistent marker, consumed only after the whole family fits.
    private static void populateNest(ServerLevel level, Marker marker) {
        BlockPos home = marker.blockPosition();
        if (!level.isPositionEntityTicking(home) || !level.hasChunksAt(home.offset(-16, 0, -16), home.offset(16, 0, 16))) return;
        var variants = WyvernVariant.flock(level.random);
        var pack = new ArrayList<WyvernEntity>(variants.length);
        // All four roosts and the marker share the center chunk.
        for (int i = 0; i < variants.length; i++) {
            int dx = (i == 0 || i == 2) ? -3 : 3;
            int dz = (i == 0 || i == 3) ? -3 : 3;
            var pos = home.offset(dx, 2, dz);
            var wyvern = WyvernContent.TYPE.create(level);
            if (wyvern == null || !level.getWorldBorder().isWithinBounds(pos)) return;
            wyvern.moveTo(Vec3.atBottomCenterOf(pos), (float) Math.toDegrees(Math.atan2(-dx, dz)), 0);
            wyvern.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null);
            wyvern.setNest(variants[i], home);
            if (!level.noCollision(wyvern) || level.containsAnyLiquid(wyvern.getBoundingBox())) return;
            pack.add(wyvern);
        }
        if (addPack(level, pack)) {
            NESTS.remove(marker);
            marker.discard();
            layEggs(level, home, variants);
        }
    }

    private static void layEggs(ServerLevel level, BlockPos home, WyvernVariant[] variants) {
        // Use a stable clutch roll regardless of chunk load order. Fold the high X bits into the RNG seed.
        long key = home.asLong();
        var clutch = net.minecraft.util.RandomSource.create(level.getSeed() ^ key ^ (key >>> 38));
        int count = WyvernBrood.eggs(variants.length, clutch.nextInt(100));
        if (count == 0) return;
        var bales = new ArrayList<BlockPos>();
        for (var pos : BlockPos.betweenClosed(home.offset(-11, 0, -11), home.offset(11, 0, 11))) {
            if (level.getBlockState(pos).is(Blocks.HAY_BLOCK)) bales.add(pos.immutable());
        }
        // The parent list is already shuffled without replacement.
        for (int i = 0; i < count && !bales.isEmpty(); i++) {
            while (!bales.isEmpty()) {
                var floor = bales.remove(clutch.nextInt(bales.size()));
                if (WyvernEgg.place(level, floor, variants[i], home, null)) {
                    bales.removeIf(other -> other.closerThan(floor, 4));
                    break;
                }
            }
        }
    }

    static void eggDisturbed(ServerLevel level, BlockPos home, ServerPlayer player) {
        if (!player.isAlive() || !player.gameMode.getGameModeForPlayer().isSurvival()) return;
        var pack = GUARDS.getOrDefault(level, Map.of()).get(home);
        if (pack != null) for (var guard : pack) guard.defendNest(player, true);
    }

    private static boolean carriesEgg(ServerPlayer player) {
        return player.containerMenu.getCarried().getItem() instanceof WyvernEgg.Shell
                || player.getInventory().contains(stack -> stack.getItem() instanceof WyvernEgg.Shell);
    }

    private static void watchNest(ServerLevel level, BlockPos home, Set<WyvernEntity> pack) {
        Vec3 center = Vec3.atCenterOf(home);
        ServerPlayer intruder = null;
        double closest = 22 * 22;
        for (var player : level.players()) {
            // Vanilla isSurvival() includes Adventure. No line of sight is required at the nest.
            if (!player.isAlive() || !player.gameMode.getGameModeForPlayer().isSurvival()) continue;
            double distance = player.distanceToSqr(center);
            if (pack.stream().anyMatch(guard -> guard.isDefendingAgainst(player))
                    && (distance <= 40 * 40 || carriesEgg(player))) {
                intruder = player;
                break;
            }
            if (distance < closest) {
                closest = distance;
                intruder = player;
            }
        }
        for (var guard : pack) guard.defendNest(intruder, false);
    }

    static void tick(ServerLevel level) {
        if (level.getGameTime() % 15 == 0) {
            var homes = GUARDS.get(level);
            if (homes != null) homes.forEach((home, pack) -> watchNest(level, home, pack));
        }
        if (level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0
                || level.getDifficulty() == Difficulty.PEACEFUL || !level.getServer().isSpawningMonsters()
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return;

        for (Marker marker : List.copyOf(NESTS)) {
            if (!marker.isRemoved() && marker.level() == level) populateNest(level, marker);
        }
        if (level.getGameTime() % 400 != 0) return;

        var state = level.getChunkSource().getLastSpawnState();
        if (state == null) return;
        int room = MobCategory.MONSTER.getMaxInstancesPerChunk() * state.getSpawnableChunkCount() / 289
                - state.getMobCategoryCounts().getInt(MobCategory.MONSTER);
        if (room < 2) return;
        var random = level.random;
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.getY() < MIN_HEIGHT - 40
                    || random.nextInt(3) != 0) continue;
            for (int attempt = 0; attempt < 5; attempt++) {
                double angle = random.nextDouble() * Math.TAU;
                int distance = 48 + random.nextInt(32);
                int x = player.getBlockX() + (int) (Math.cos(angle) * distance);
                int z = player.getBlockZ() + (int) (Math.sin(angle) * distance);
                var center = summit(level, x, z);
                if (center == null || !level.getEntitiesOfClass(WyvernEntity.class,
                        new AABB(center).inflate(128), w -> !w.isTamed()).isEmpty()) continue;
                var variants = WyvernVariant.flock(random);
                if (variants.length <= room && spawn(level, center, variants, angle)) return;
            }
        }
    }

    private static BlockPos summit(ServerLevel level, int x, int z) {
        var column = new BlockPos(x, MIN_HEIGHT, z);
        if (!level.hasChunksAt(column.offset(-3, 0, -3), column.offset(3, 0, 3))) return null;
        var surface = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, column);
        if (surface.getY() < MIN_HEIGHT || !level.getFluidState(surface.below()).isEmpty()) return null;
        if (!level.getBiome(surface).is(WyvernNestStructure.MOUNTAINS)) return null;
        return surface;
    }

    private static boolean spawn(ServerLevel level, BlockPos center, WyvernVariant[] variants, double angle) {
        var sites = new BlockPos[variants.length];
        int highest = center.getY();
        double step = Math.TAU / sites.length;
        for (int i = 0; i < sites.length; i++) {
            var site = summit(level, center.getX() + (int) Math.round(ORBIT * Math.cos(angle + i * step)),
                    center.getZ() + (int) Math.round(ORBIT * Math.sin(angle + i * step)));
            if (site == null) return false;
            highest = Math.max(highest, site.getY());
            sites[i] = site;
        }

        Vec3 origin = Vec3.atBottomCenterOf(center.atY(highest));
        var pack = new ArrayList<WyvernEntity>(sites.length);
        for (int i = 0; i < sites.length; i++) {
            BlockPos pos = sites[i].atY(highest + 9);
            if (pos.getY() + 5 >= level.getMaxBuildHeight() || !level.canSeeSky(pos)
                    || !level.getWorldBorder().isWithinBounds(pos) || !level.isPositionEntityTicking(pos) || !level.isNaturalSpawningAllowed(pos)
                    || level.getSharedSpawnPos().closerThan(pos, 32)) return false;
            var point = Vec3.atBottomCenterOf(pos);
            if (level.players().stream().anyMatch(p -> !p.isSpectator() && p.distanceToSqr(point) < 32 * 32)
                    || level.players().stream().noneMatch(p -> p.isAlive() && !p.isSpectator()
                    && p.distanceToSqr(point) < 112 * 112)) return false;
            var wyvern = WyvernContent.TYPE.create(level);
            if (wyvern == null) return false;
            double bearing = angle + i * step;
            wyvern.moveTo(point.x, point.y, point.z, (float) Math.toDegrees(bearing), 0);
            wyvern.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
            wyvern.joinFlock(variants[i], origin, bearing);
            if (!wyvern.checkSpawnObstruction(level) || !level.noCollision(wyvern)) return false;
            pack.add(wyvern);
        }
        return addPack(level, pack);
    }

    private static boolean addPack(ServerLevel level, List<WyvernEntity> pack) {
        // Commit only after validating every member. Undo partial insertion if another mod vetoes one.
        for (var wyvern : pack) {
            if (!level.addFreshEntity(wyvern)) {
                for (var added : pack) if (level.getEntity(added.getUUID()) == added) added.discard();
                return false;
            }
        }
        return true;
    }
}
