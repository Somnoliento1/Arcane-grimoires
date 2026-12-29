package com.arcanegrimoires.mob;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;

/** Leaves a mimic next to the shelves of some libraries as their chunks are generated. */
final class MimicLibraries {
    private static final TagKey<Structure> LIBRARIES = TagKey.create(Registries.STRUCTURE, ArcaneGrimoires.id("mimic_libraries"));
    private static final float CHANCE_PER_CHUNK = .2F;

    private MimicLibraries() {}

    static void register() { ServerChunkEvents.CHUNK_GENERATE.register(MimicLibraries::stock); }

    /** Reads only this chunk: its neighbours may not be ready yet, and asking the level for them would wait forever. */
    private static void stock(ServerLevel level, LevelChunk chunk) {
        var references = chunk.getAllReferences();
        if (references.isEmpty()) return;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        if (references.entrySet().stream().noneMatch(entry -> !entry.getValue().isEmpty() && structures.wrapAsHolder(entry.getKey()).is(LIBRARIES))) return;
        var spots = spots(chunk);
        if (spots.isEmpty() || level.random.nextFloat() >= CHANCE_PER_CHUNK) return;
        var mimic = ArcaneEntities.GRIMOIRE_MIMIC.create(level);
        if (mimic == null) return;
        mimic.moveTo(spots.get(level.random.nextInt(spots.size())), level.random.nextInt(4) * 90 + level.random.nextInt(31) - 15, 0);
        mimic.yBodyRot = mimic.yHeadRot = mimic.getYRot();
        mimic.setPersistenceRequired();
        level.addFreshEntity(mimic);
    }

    private static List<BlockPos> spots(LevelChunk chunk) {
        var spots = new ArrayList<BlockPos>();
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            if (!sections[i].maybeHas(state -> state.is(Blocks.BOOKSHELF))) continue;
            int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                if (!sections[i].getBlockState(x, y, z).is(Blocks.BOOKSHELF)) continue;
                for (var side : Direction.Plane.HORIZONTAL) {
                    int nx = x + side.getStepX(), nz = z + side.getStepZ();
                    if (nx < 0 || nz < 0 || nx > 15 || nz > 15) continue;
                    var spot = new BlockPos(chunk.getPos().getBlockX(nx), bottom + y, chunk.getPos().getBlockZ(nz));
                    var floor = chunk.getBlockState(spot.below());
                    if (chunk.getBlockState(spot).isAir() && chunk.getBlockState(spot.above()).isAir()
                            && floor.isFaceSturdy(chunk, spot.below(), Direction.UP) && !floor.is(Blocks.BOOKSHELF)) spots.add(spot);
                }
            }
        }
        return spots;
    }
}
