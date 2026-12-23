package com.arcanegrimoires.experimental;

import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** A rigid nest on a broad shoulder of a mountain. All site queries use the active generator. */
public final class WyvernNestStructure extends Structure {
    private static final ResourceLocation ID = ArcaneGrimoires.id("wyvern_nest");
    static final TagKey<Biome> MOUNTAINS = TagKey.create(Registries.BIOME, ArcaneGrimoires.id("has_structure/wyvern_nest"));
    static final int MIN_Y = 120;
    private static final BlockPos PIVOT = new BlockPos(29, 0, 29);
    private static final MapCodec<WyvernNestStructure> CODEC = simpleCodec(WyvernNestStructure::new);
    private static final StructureType<WyvernNestStructure> TYPE = () -> CODEC;
    private static final StructurePieceType.StructureTemplateType PIECE = NestPiece::new;

    static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ID, TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, ID, PIECE);
    }

    private WyvernNestStructure(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE; }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var level = context.heightAccessor();
        if (level instanceof Level world && world.dimension() != Level.OVERWORLD) return Optional.empty();
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        IntBinaryOperator terrain = (dx, dz) -> context.chunkGenerator().getFirstOccupiedHeight(x + dx, z + dz,
                Heightmap.Types.OCEAN_FLOOR_WG, level, context.randomState());
        int y = terrain.applyAsInt(0, 0);
        if (y < MIN_Y || y <= context.chunkGenerator().getSeaLevel()) return Optional.empty();
        var biome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y),
                QuartPos.fromBlock(z), context.randomState().sampler());
        if (!context.validBiome().test(biome)) return Optional.empty();
        int floor = chooseFloor(y, level.getMaxBuildHeight(), terrain);
        if (floor < MIN_Y || floor <= context.chunkGenerator().getSeaLevel()) return Optional.empty();
        var center = new BlockPos(x, floor, z);
        var rotation = Rotation.getRandom(context.random());
        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(
                new NestPiece(context.structureTemplateManager(), center.subtract(PIVOT), rotation))));
    }

    // Check two rings before committing a start (including /locate). No neighbor chunk loads.
    static int chooseFloor(int center, int ceiling, IntBinaryOperator terrain) {
        if (center < MIN_Y || center + 19 >= ceiling) return -1;
        int[] samples = new int[25];
        samples[0] = center;
        int min = center, max = center;
        for (int i = 0; i < 24; i++) {
            int radius = i < 16 ? 21 : 11;
            double a = Math.PI * i / (i < 16 ? 8 : 4);
            int height = terrain.applyAsInt((int) Math.round(radius * Math.cos(a)), (int) Math.round(radius * Math.sin(a)));
            min = Math.min(min, height);
            max = Math.max(max, height);
            if (min < MIN_Y - 10 || max - min > 17) return -1;
            samples[i + 1] = height;
        }
        Arrays.sort(samples);
        int floor = samples[12];
        if (floor < MIN_Y || floor + 19 >= ceiling || floor - min > 10 || max - floor > 10) return -1;
        return floor;
    }

    private static final class NestPiece extends TemplateStructurePiece {
        NestPiece(StructureTemplateManager manager, BlockPos origin, Rotation rotation) {
            super(PIECE, 0, manager, ID, ID.toString(), settings(rotation), origin);
        }

        NestPiece(StructureTemplateManager manager, CompoundTag tag) {
            super(PIECE, tag, manager, ignored -> settings(Rotation.valueOf(tag.getString("Rot"))));
        }

        private static StructurePlaceSettings settings(Rotation rotation) {
            return new StructurePlaceSettings().setRotationPivot(PIVOT).setRotation(rotation)
                    .setIgnoreEntities(false).setKnownShape(true);
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            super.addAdditionalSaveData(context, tag);
            tag.putString("Rot", getRotation().name());
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos pivot) {
            super.postProcess(level, manager, generator, random, clip, chunk, pivot);
            // Follow the actual footprint first, including outlying spurs beyond the woven wall.
            BlockPos center = templatePosition.offset(PIVOT);
            for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
                for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                    double r = Math.hypot(x - center.getX(), z - center.getZ());
                    if (r > 29) continue;
                    var pos = new BlockPos.MutableBlockPos(x, center.getY(), z);
                    // Start below the template, never stop at the stone base itself.
                    int drop = r <= 21 || level.getBlockState(pos).is(Blocks.STONE)
                            ? 1 : (int) Math.ceil((r - 21) * 1.45);
                    pos.move(0, -drop, 0);
                    for (int depth = drop; depth <= 32 && clip.isInside(pos); depth++, pos.move(0, -1, 0)) {
                        var state = level.getBlockState(pos);
                        if (state.blocksMotion() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) break;
                        level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
                    }
                }
            }
        }

        @Override protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level,
                                                   RandomSource random, BoundingBox clip) {}
    }
}
