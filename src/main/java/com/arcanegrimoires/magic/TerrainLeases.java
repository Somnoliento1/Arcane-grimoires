package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

final class TerrainLeases extends SavedData {
    private record Lease(BlockState original, BlockState spell, long end) {}
    private static final TicketType<BlockPos> TICKET = TicketType.create("arcane_grimoires", BlockPos::compareTo);
    private static final Factory<TerrainLeases> FACTORY = new Factory<>(TerrainLeases::new, TerrainLeases::load, null);
    private final Map<BlockPos, Lease> leases = new HashMap<>();

    static TerrainLeases of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, ArcaneGrimoires.ID + "_terrain");
    }

    boolean contains(BlockPos pos, BlockState state) {
        Lease lease = leases.get(pos);
        return lease != null && lease.spell.equals(state);
    }

    void discard(ServerLevel level, BlockPos pos) {
        if (leases.remove(pos) != null) {
            level.getChunkSource().removeRegionTicket(TICKET, new ChunkPos(pos), 1, pos);
            setDirty();
        }
    }

    boolean breakThawingWall(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.is(net.minecraft.world.level.block.Blocks.LIGHT_BLUE_STAINED_GLASS) || !contains(pos, state)) {
            return false;
        }
        Lease lease = leases.remove(pos);
        restore(level, pos, lease);
        setDirty();
        return true;
    }

    void replace(ServerLevel level, BlockPos pos, BlockState spell, int duration, boolean replaceSolid) {
        if (leases.containsKey(pos) || !level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.hasChunkAt(pos)) {
            return;
        }
        BlockState original = level.getBlockState(pos);
        if (original.hasBlockEntity() || original.equals(spell)
                || (!replaceSolid && !original.isAir() && !original.canBeReplaced())) {
            return;
        }
        place(level, pos, original, spell, duration);
    }

    /** A visual flowing layer, strictly on vacant ground and never a water source. */
    void surfWater(ServerLevel level, BlockPos pos, int duration) {
        if (leases.containsKey(pos) || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos)
                || !level.getWorldBorder().isWithinBounds(pos)) return;
        var original = level.getBlockState(pos);
        if (!original.isAir() || !level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),net.minecraft.core.Direction.UP)) return;
        for (var direction : net.minecraft.core.Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            var state = level.getBlockState(neighbor);
            // Contiguous temporary water is allowed; natural fluids are not touched.
            if (!state.getFluidState().isEmpty() && !(state.is(Blocks.WATER) && contains(neighbor,state))) return;
        }
        var water = Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 2);
        BlockPos key = pos.immutable();
        if (level.setBlock(key,water,net.minecraft.world.level.block.Block.UPDATE_CLIENTS)) {
            leases.put(key,new Lease(original,water,level.getGameTime()+duration));
            level.getChunkSource().addRegionTicket(TICKET,new ChunkPos(key),1,key);
            setDirty();
        }
    }
    void magmaGround(ServerLevel level, BlockPos pos, int duration) {
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.hasChunkAt(pos)) {
            return;
        }
        BlockState current = level.getBlockState(pos);
        BlockState magma = Blocks.MAGMA_BLOCK.defaultBlockState();
        Lease lease = leases.get(pos);
        if (lease != null) {
            if (current.equals(magma) && lease.spell.equals(magma)) {
                long end = Math.max(lease.end, level.getGameTime() + duration);
                leases.put(pos.immutable(), new Lease(lease.original, magma, end));
                setDirty();
            }
            return;
        }
        if (!current.equals(magma) && !current.hasBlockEntity() && current.getDestroySpeed(level, pos) >= 0
                && current.getFluidState().isEmpty() && current.isCollisionShapeFullBlock(level, pos)) {
            place(level, pos, current, magma, duration);
        }
    }

    private void place(ServerLevel level, BlockPos pos, BlockState original, BlockState spell, int duration) {
        BlockPos key = pos.immutable();
        if (level.setBlock(key, spell, 3)) {
            leases.put(key, new Lease(original, spell, level.getGameTime() + duration));
            level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(key), 1, key);
            setDirty();
        }
    }

    void restoreDue(ServerLevel level, boolean stopping) {
        long time = level.getGameTime();
        var iterator = leases.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            var pos = entry.getKey();
            var lease = entry.getValue();
            if ((!stopping && time < lease.end) || !level.hasChunkAt(pos)) { continue; }
            restore(level, pos, lease);
            iterator.remove();
            setDirty();
        }
    }

    private void restore(ServerLevel level, BlockPos pos, Lease lease) {
        if (level.getBlockState(pos).equals(lease.spell)) {
            level.setBlock(pos, lease.original, 3);
        }
        level.getChunkSource().removeRegionTicket(TICKET, new ChunkPos(pos), 1, pos);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        leases.forEach((pos, lease) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", pos.asLong());
            entry.putLong("end", lease.end);
            entry.put("original", NbtUtils.writeBlockState(lease.original));
            entry.put("spell", NbtUtils.writeBlockState(lease.spell));
            list.add(entry);
        });
        tag.put("leases", list);
        return tag;
    }

    static TerrainLeases load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new TerrainLeases();
        var lookup = registries.lookupOrThrow(Registries.BLOCK);
        for (Tag item : tag.getList("leases", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) item;
            if (!entry.contains("pos", Tag.TAG_LONG) || !entry.contains("original", Tag.TAG_COMPOUND)
                    || !entry.contains("spell", Tag.TAG_COMPOUND)) { continue; }
            data.leases.put(BlockPos.of(entry.getLong("pos")),
                    new Lease(NbtUtils.readBlockState(lookup, entry.getCompound("original")),
                            NbtUtils.readBlockState(lookup, entry.getCompound("spell")), entry.getLong("end")));
        }
        return data;
    }
}


