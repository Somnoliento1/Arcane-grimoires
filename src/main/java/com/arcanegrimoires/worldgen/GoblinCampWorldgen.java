package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

import java.util.ArrayList;
import java.util.List;

/** Adds retaining soil beneath the rigid, level pieces on uneven terrain. */
public final class GoblinCampWorldgen extends StructureProcessor {
    private static final GoblinCampWorldgen INSTANCE = new GoblinCampWorldgen();
    private static final MapCodec<GoblinCampWorldgen> CODEC = MapCodec.unit(INSTANCE);
    private static final StructureProcessorType<GoblinCampWorldgen> TYPE = () -> CODEC;

    private GoblinCampWorldgen() {}

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_PROCESSOR, ArcaneGrimoires.id("goblin_foundation"), TYPE);
    }

    @Override
    protected StructureProcessorType<?> getType() { return TYPE; }

    @Override
    public List<StructureBlockInfo> finalizeProcessing(ServerLevelAccessor level, BlockPos origin, BlockPos pivot,
                                                        List<StructureBlockInfo> original, List<StructureBlockInfo> result,
                                                        StructurePlaceSettings settings) {
        var supported = new ArrayList<>(result);
        var clip = settings.getBoundingBox();
        for (var floor : result) {
            if (floor.pos().getY() != origin.getY() || !floor.state().blocksMotion()) continue;
            if (clip != null && !clip.isInside(floor.pos())) continue;
            // Inspect only this generation chunk; never force neighboring chunks to load.
            for (int depth = 1; depth <= 32; depth++) {
                BlockPos point = floor.pos().below(depth);
                if (level.isOutsideBuildHeight(point) || (clip != null && !clip.isInside(point))) break;
                var below = level.getBlockState(point);
                if (below.blocksMotion() && !below.is(BlockTags.LEAVES)) break;
                supported.add(new StructureBlockInfo(point,
                        (depth <= 3 ? Blocks.DIRT : Blocks.COBBLESTONE).defaultBlockState(), null));
            }
        }
        return supported;
    }
}
