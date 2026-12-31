package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.dungeon.BossPortalBlock;
import com.arcanegrimoires.dungeon.DungeonKind;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;

/** The places of the overworld where the portal of a dungeon stands. */
public final class BossGateStructure extends Structure {
    private static final int SLOPE = 7, FOUNDATION = 16, NEIGHBOUR_CHUNKS = 4;
    private static final int[][] SITES = {{0, 0}, {24, 0}, {-24, 0}, {0, 24}, {0, -24}, {24, 24}, {-24, -24}, {24, -24}, {-24, 24}};
    private static final MapCodec<BossGateStructure> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(settingsCodec(instance),
            DungeonKind.CODEC.fieldOf("kind").forGetter(structure -> structure.kind)).apply(instance, BossGateStructure::new));
    private static final StructureType<BossGateStructure> TYPE = () -> CODEC;
    private static final StructurePieceType.ContextlessType PIECE = Piece::new;

    private final DungeonKind kind;

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ArcaneGrimoires.id("boss_gate"), TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, ArcaneGrimoires.id("boss_gate"), PIECE);
    }

    private BossGateStructure(StructureSettings settings, DungeonKind kind) {
        super(settings);
        this.kind = kind;
    }

    @Override public StructureType<?> type() { return TYPE; }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        for (int[] shift : SITES) {
            var center = site(context, x + shift[0], z + shift[1]);
            if (center == null) continue;
            if (ColiseumStructure.crowded(context, new ChunkPos(center), NEIGHBOUR_CHUNKS, ColiseumStructure.OUTPOSTS, ArcaneGrimoires.id("goblin_camps"),
                    ArcaneGrimoires.id("coliseums"), ArcaneGrimoires.id("ruined_castles"), ArcaneGrimoires.id("gnome_workshops"))) return Optional.empty();
            if (kind.theme != null && ColiseumStructure.crowded(context, new ChunkPos(center), NEIGHBOUR_CHUNKS, ArcaneGrimoires.id("yeti_dens"), ArcaneGrimoires.id("rupture_sanctuaries"))) return Optional.empty();
            if (kind.common() && ColiseumStructure.crowded(context, new ChunkPos(center), NEIGHBOUR_CHUNKS, ArcaneGrimoires.id("beast_gates"))) return Optional.empty();
            var turn = Rotation.getRandom(context.random());
            long seed = context.random().nextLong();
            return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new Piece(kind, center, turn, seed))));
        }
        return Optional.empty();
    }

    private static BlockPos site(GenerationContext context, int x, int z) {
        var generator = context.chunkGenerator();
        int sea = generator.getSeaLevel(), lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE, sum = 0;
        for (int dx = -10; dx <= 10; dx += 10) for (int dz = -10; dz <= 10; dz += 10) {
            int height = generator.getFirstOccupiedHeight(x + dx, z + dz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            lowest = Math.min(lowest, height);
            highest = Math.max(highest, height);
            if (height < sea || highest - lowest > SLOPE) return null;
            sum += height;
        }
        int middle = Math.round(sum / 9F);
        var biome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(middle), QuartPos.fromBlock(z), context.randomState().sampler());
        return context.validBiome().test(biome) ? new BlockPos(x, middle, z) : null;
    }

    private static final class Piece extends StructurePiece {
        private final DungeonKind kind;
        private final BlockPos center;
        private final Rotation turn;
        private final long seed;

        Piece(DungeonKind kind, BlockPos center, Rotation turn, long seed) {
            super(PIECE, 0, new BoundingBox(center.getX() - GateShape.HALF, center.getY() + 1, center.getZ() - GateShape.HALF,
                    center.getX() + GateShape.HALF, center.getY() + GateShape.TOP, center.getZ() + GateShape.HALF));
            this.kind = kind;
            this.center = center;
            this.turn = turn;
            this.seed = seed;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            kind = Arrays.stream(DungeonKind.values()).filter(each -> each.getSerializedName().equals(tag.getString("Kind"))).findFirst().orElse(DungeonKind.YETI);
            center = BlockPos.of(tag.getLong("Center"));
            turn = Rotation.valueOf(tag.getString("Turn"));
            seed = tag.getLong("Seed");
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putString("Kind", kind.getSerializedName());
            tag.putLong("Center", center.asLong());
            tag.putString("Turn", turn.name());
            tag.putLong("Seed", seed);
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos ignored) {
            var shape = new GateShape(kind, seed);
            var pos = new BlockPos.MutableBlockPos();
            for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++)
                for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                    var local = YetiCaveShape.unrotate(x - center.getX(), z - center.getZ(), turn);
                    pos.set(x, center.getY(), z);
                    if (shape.at(local.getX(), 0, local.getZ()) != null) for (int y = 1; y < FOUNDATION && loose(level, pos.setY(center.getY() - y)); y++)
                        level.setBlock(pos, (kind == DungeonKind.YETI ? Blocks.SNOW_BLOCK : kind.theme != null ? kind.theme.wall()[0] : Blocks.DEEPSLATE_BRICKS).defaultBlockState(), Block.UPDATE_CLIENTS);
                    for (int y = 0; y <= GateShape.TOP; y++) {
                        var state = shape.at(local.getX(), y, local.getZ());
                        if (state == null) continue;
                        pos.setY(center.getY() + y);
                        if (state.isAir() && level.isEmptyBlock(pos)) continue;
                        if (state == GateShape.DOOR) state = BossPortalBlock.of(kind, Direction.Axis.X, !kind.dormant());
                        level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS);
                        if (state.getBlock() instanceof StairBlock) level.getChunk(pos).markPosForPostprocessing(pos);
                    }
                }
            createChest(level, clip, random, center.offset(shape.chest().rotate(turn)),
                    ResourceKey.<LootTable>create(Registries.LOOT_TABLE, ArcaneGrimoires.id("chests/dungeon_" + kind.getSerializedName())),
                    Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, turn.rotate(shape.chestFacing())));
        }

        private static boolean loose(WorldGenLevel level, BlockPos pos) {
            var state = level.getBlockState(pos);
            return !state.blocksMotion() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
        }
    }
}