package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.HashMap;
import java.util.UUID;

/** A single permanent board per owner, including boards in unloaded chunks. */
final class SurfBoardRegistry extends SavedData {
    private static final Factory<SurfBoardRegistry> FACTORY = new Factory<>(SurfBoardRegistry::new, SurfBoardRegistry::load, null);
    private final HashMap<UUID, UUID> boards = new HashMap<>();
    static SurfBoardRegistry of(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, ArcaneGrimoires.ID + "_surf_boards");
    }
    UUID get(UUID owner) { return boards.get(owner); }
    void bind(UUID owner, UUID board) { boards.put(owner, board); setDirty(); }
    UUID remove(UUID owner) { UUID result = boards.remove(owner); if (result != null) setDirty(); return result; }
    void remove(UUID owner, UUID board) { if (boards.remove(owner, board)) setDirty(); }
    private static SurfBoardRegistry load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new SurfBoardRegistry();
        for (String key : tag.getAllKeys()) {
            try { if (tag.hasUUID(key)) data.boards.put(UUID.fromString(key), tag.getUUID(key)); }
            catch (IllegalArgumentException ignored) {}
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        boards.forEach((owner, board) -> tag.putUUID(owner.toString(), board)); return tag;
    }
}
