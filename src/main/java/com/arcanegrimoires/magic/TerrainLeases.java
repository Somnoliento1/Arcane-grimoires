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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

final class TerrainLeases extends SavedData {
    // Boss arenas live until explicit release. On reload no encounter survives, so restore immediately.
    static final long DOMAIN = Long.MAX_VALUE - 1;
    private record Lease(BlockState original, BlockState spell, long end, boolean crown, boolean glacier) {
        Lease(BlockState original, BlockState spell, long end) { this(original,spell,end,false,false); }
    }

    // Snapshot terrain without cascading shape updates into neighbouring plants or builds.
    private static final int ICE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final TicketType<ChunkPos> ICE_TICKET = TicketType.create("arcane_ice_age",
            java.util.Comparator.comparingLong((ChunkPos p) -> p.toLong()), IceAge.DURATION + 10);

    boolean glacier(ServerLevel level, BlockPos pos, BlockState spell, long end) {
        if (leases.containsKey(pos) || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos)
                || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var original = level.getBlockState(pos);
        if (original.hasBlockEntity() || original.equals(spell) || original.getDestroySpeed(level,pos)<0
                || !level.setBlock(pos,spell,ICE_FLAGS)) return false;
        remember(pos.immutable(), new Lease(original,spell,end,false,true));
        setDirty();
        return true;
    }

    void holdIceChunk(ServerLevel level, ChunkPos chunk) {
        level.getChunkSource().addRegionTicket(ICE_TICKET,chunk,1,chunk);
    }

    void thawGlacier(ServerLevel level, BlockPos pos, long end) {
        Lease lease = leases.get(pos);
        if (lease!=null && lease.glacier && lease.end==end && level.hasChunkAt(pos)) {
            restore(level,pos,lease);
            leases.remove(pos);
            setDirty();
        }
    }

    void crownSnow(ServerLevel level, BlockPos pos) {
        Lease lease = leases.get(pos);
        if (lease==null && level.getBlockState(pos).isAir()) {
            replace(level,pos,Blocks.SNOW.defaultBlockState(),50,false);
            lease = leases.get(pos);
        } else if (lease==null || !lease.crown) return;
        if (lease!=null && (!lease.crown || lease.end-level.getGameTime()<40)) {
            remember(pos.immutable(),new Lease(lease.original,lease.spell,level.getGameTime()+50,true,false));
            setDirty();
        }
    }
    private static final TicketType<BlockPos> TICKET = TicketType.create("arcane_grimoires", BlockPos::compareTo);
    private static final Factory<TerrainLeases> FACTORY = new Factory<>(TerrainLeases::new, TerrainLeases::load, null);
    private final Map<BlockPos, Lease> leases = new HashMap<>();

    // A single Ice Age can own tens of thousands of entries sharing one deadline.
    // Don't walk that entire map every tick while no terrain is due to thaw.
    private long nextExpiry = Long.MAX_VALUE;

    private void remember(BlockPos pos, Lease lease) {
        leases.put(pos,lease);
        nextExpiry = Math.min(nextExpiry,lease.end);
    }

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

    /** Gives a block back before its time, unless something else has replaced it. */
    void release(ServerLevel level, BlockPos pos, BlockState spell) {
        Lease lease = leases.get(pos);
        if (lease == null || !lease.spell.equals(spell)) { return; }
        leases.remove(pos);
        restore(level, pos, lease);
        setDirty();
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
            remember(key,new Lease(original,water,level.getGameTime()+duration));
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
                remember(pos.immutable(), new Lease(lease.original, magma, end));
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
            remember(key, new Lease(original, spell, level.getGameTime() + duration));
            level.getChunkSource().addRegionTicket(TICKET, new ChunkPos(key), 1, key);
            setDirty();
        }
    }

    void restoreDue(ServerLevel level, boolean stopping) {
        long time = level.getGameTime();
        if (!stopping && time<nextExpiry) return;
        nextExpiry = Long.MAX_VALUE;
        var iterator = leases.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            var pos = entry.getKey();
            var lease = entry.getValue();
            if ((!stopping && time < lease.end) || !level.hasChunkAt(pos)) {
                nextExpiry = Math.min(nextExpiry,lease.end);
                continue;
            }
            restore(level, pos, lease);
            iterator.remove();
            setDirty();
        }
    }

    private void restore(ServerLevel level, BlockPos pos, Lease lease) {
        if (lease.glacier) {
            BlockState current = level.getBlockState(pos);
            // Snow can melt or be picked up with a bucket. Never overwrite a new build.
            if (current.equals(lease.spell) || current.isAir() || current.is(Blocks.SNOW) && lease.spell.is(Blocks.SNOW))
                level.setBlock(pos,lease.original,ICE_FLAGS);
            return;
        }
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
            entry.putLong("end", lease.end == DOMAIN ? 0 : lease.end);
            if (lease.glacier) entry.putBoolean("glacier", true);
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
            data.remember(BlockPos.of(entry.getLong("pos")),
                    new Lease(NbtUtils.readBlockState(lookup, entry.getCompound("original")),
                            NbtUtils.readBlockState(lookup, entry.getCompound("spell")), entry.getLong("end"), false, entry.getBoolean("glacier")));
        }
        return data;
    }
}


