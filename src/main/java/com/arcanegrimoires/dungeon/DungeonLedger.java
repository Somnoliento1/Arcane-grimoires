package com.arcanegrimoires.dungeon;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** What outlives a restart: the dungeons that stand, the doors that rest, and the way home of everyone inside. */
final class DungeonLedger extends SavedData {
    private static final Factory<DungeonLedger> FACTORY = new Factory<>(DungeonLedger::new, DungeonLedger::load, null);

    /** One portal of the overworld, by the lowest of its blocks. */
    record Gate(ResourceKey<Level> level, BlockPos pos) {
        void save(CompoundTag tag) {
            tag.putString("Level", level.location().toString());
            tag.putLong("Pos", pos.asLong());
        }

        static Gate load(CompoundTag tag) { return new Gate(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("Level"))), BlockPos.of(tag.getLong("Pos"))); }
    }

    record Home(ResourceKey<Level> level, double x, double y, double z, float yaw) {}

    final Map<Integer, DungeonRun> runs = new TreeMap<>();
    /** The game time at which each closed portal opens again. */
    final Map<Gate, Long> resting = new HashMap<>();
    final Map<UUID, Home> homes = new HashMap<>();
    /** The pieces that each player has already been given, five bits for each boss. */
    final Map<UUID, BitSet> gear = new HashMap<>();
    private int next;

    static DungeonLedger of(MinecraftServer server) { return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "arcane_dungeons"); }

    DungeonRun run(Gate gate) {
        for (var run : runs.values()) if (run.door.equals(gate)) return run;
        return null;
    }

    DungeonRun begin(DungeonKind kind, long seed, Gate gate) {
        var run = new DungeonRun(next++, kind, seed, gate);
        runs.put(run.slot, run);
        setDirty();
        return run;
    }

    private static DungeonLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        var ledger = new DungeonLedger();
        ledger.next = tag.getInt("Next");
        for (var each : tag.getList("Runs", Tag.TAG_COMPOUND)) {
            // Its portal leads to a new one.
            if (DungeonRun.stale((CompoundTag) each)) continue;
            var run = DungeonRun.load((CompoundTag) each);
            ledger.runs.put(run.slot, run);
        }
        for (var each : tag.getList("Resting", Tag.TAG_COMPOUND)) ledger.resting.put(Gate.load((CompoundTag) each), ((CompoundTag) each).getLong("Until"));
        for (var each : tag.getList("Homes", Tag.TAG_COMPOUND)) {
            var home = (CompoundTag) each;
            ledger.homes.put(home.getUUID("Player"), new Home(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(home.getString("Level"))),
                    home.getDouble("X"), home.getDouble("Y"), home.getDouble("Z"), home.getFloat("Yaw")));
        }
        for (var each : tag.getList("Gear", Tag.TAG_COMPOUND)) {
            var owned = (CompoundTag) each;
            // Saves from when there were three bosses hold a single number.
            ledger.gear.put(owned.getUUID("Player"), BitSet.valueOf(owned.contains("Owned") ? owned.getLongArray("Owned") : new long[]{owned.getInt("Pieces")}));
        }
        return ledger;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("Next", next);
        var list = new ListTag();
        for (var run : runs.values()) list.add(run.save());
        tag.put("Runs", list);
        var rests = new ListTag();
        resting.forEach((gate, until) -> {
            var each = new CompoundTag();
            gate.save(each);
            each.putLong("Until", until);
            rests.add(each);
        });
        tag.put("Resting", rests);
        var ways = new ListTag();
        homes.forEach((player, home) -> {
            var each = new CompoundTag();
            each.putUUID("Player", player);
            each.putString("Level", home.level.location().toString());
            each.putDouble("X", home.x);
            each.putDouble("Y", home.y);
            each.putDouble("Z", home.z);
            each.putFloat("Yaw", home.yaw);
            ways.add(each);
        });
        tag.put("Homes", ways);
        var pieces = new ListTag();
        gear.forEach((player, mask) -> {
            var each = new CompoundTag();
            each.putUUID("Player", player);
            each.putLongArray("Owned", mask.toLongArray());
            pieces.add(each);
        });
        tag.put("Gear", pieces);
        return tag;
    }
}