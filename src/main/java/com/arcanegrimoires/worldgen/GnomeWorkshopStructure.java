package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.serialization.MapCodec;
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
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;

/** The gnome engineer's workshop, in the clearings of the woods. */
public final class GnomeWorkshopStructure extends Structure {
    private static final int SLOPE = 5;
    private static final int FOUNDATION = 12;
    private static final int NEIGHBOUR_CHUNKS = 4;
    private static final int[][] SITES = {{0, 0}, {16, 0}, {-16, 0}, {0, 16}, {0, -16}, {16, 16}, {-16, -16}, {16, -16}, {-16, 16}};
    private static final ResourceKey<LootTable> CHEST = ResourceKey.create(Registries.LOOT_TABLE, ArcaneGrimoires.id("chests/gnome_workshop"));
    private static final MapCodec<GnomeWorkshopStructure> CODEC = simpleCodec(GnomeWorkshopStructure::new);
    private static final StructureType<GnomeWorkshopStructure> TYPE = () -> CODEC;
    private static final StructurePieceType.ContextlessType PIECE = Piece::new;

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ArcaneGrimoires.id("gnome_workshop"), TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, ArcaneGrimoires.id("gnome_workshop"), PIECE);
    }

    private GnomeWorkshopStructure(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE; }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        for (int[] shift : SITES) {
            var center = site(context, x + shift[0], z + shift[1]);
            if (center == null) continue;
            if (ColiseumStructure.crowded(context, new ChunkPos(center), NEIGHBOUR_CHUNKS, ColiseumStructure.OUTPOSTS,
                    ArcaneGrimoires.id("goblin_camps"), ArcaneGrimoires.id("coliseums"))) return Optional.empty();
            var turn = Rotation.getRandom(context.random());
            long seed = context.random().nextLong();
            return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new Piece(center, turn, seed))));
        }
        return Optional.empty();
    }

    private static BlockPos site(GenerationContext context, int x, int z) {
        var generator = context.chunkGenerator();
        int sea = generator.getSeaLevel(), lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE, sum = 0;
        var biome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(sea + 8), QuartPos.fromBlock(z), context.randomState().sampler());
        if (!context.validBiome().test(biome)) return null;
        for (int dx = -8; dx <= 8; dx += 8) for (int dz = -10; dz <= 10; dz += 10) {
            int height = generator.getFirstOccupiedHeight(x + dx, z + dz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            lowest = Math.min(lowest, height);
            highest = Math.max(highest, height);
            if (height < sea || highest - lowest > SLOPE) return null;
            sum += height;
        }
        return new BlockPos(x, Math.round(sum / 9F), z);
    }

    private static final class Piece extends StructurePiece {
        private final BlockPos center;
        private final Rotation turn;
        private final long seed;

        Piece(BlockPos center, Rotation turn, long seed) {
            super(PIECE, 0, bounds(center, turn));
            this.center = center;
            this.turn = turn;
            this.seed = seed;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            center = BlockPos.of(tag.getLong("Center"));
            turn = Rotation.valueOf(tag.getString("Turn"));
            seed = tag.getLong("Seed");
        }

        /** Starts one above the floor: the terrain adaptation levels the ground right under the box. */
        private static BoundingBox bounds(BlockPos center, Rotation turn) {
            return BoundingBox.fromCorners(center.offset(new BlockPos(GnomeWorkshopShape.WEST, 1, GnomeWorkshopShape.NORTH).rotate(turn)),
                    center.offset(new BlockPos(GnomeWorkshopShape.EAST, GnomeWorkshopShape.TOP, GnomeWorkshopShape.SOUTH).rotate(turn)));
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("Center", center.asLong());
            tag.putString("Turn", turn.name());
            tag.putLong("Seed", seed);
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos ignored) {
            var shape = new GnomeWorkshopShape(seed);
            shape.blocks().forEach((local, state) -> {
                var pos = center.offset(local.rotate(turn));
                // The clip box is a whole column, so the floor under the piece's box is inside it too.
                if (clip.isInside(pos)) place(level, shape, local, pos, state);
            });
            createChest(level, clip, random, center.offset(GnomeWorkshopShape.CHEST.rotate(turn)), CHEST,
                    Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, turn.rotate(Direction.EAST)));
            var home = center.offset(GnomeWorkshopShape.GNOME.rotate(turn));
            if (clip.isInside(home)) spawnGnome(level, home);
        }

        private void place(WorldGenLevel level, GnomeWorkshopShape shape, BlockPos local, BlockPos pos, BlockState state) {
            if (state.isAir() && level.isEmptyBlock(pos)) return;
            boolean founded = GnomeWorkshopShape.founded(local.getX(), local.getZ());
            if (local.getY() == 0 || local.getY() == 1 && !state.isAir() && shape.at(local.getX(), 0, local.getZ()) == null) {
                var fill = (founded ? Blocks.COBBLESTONE : Blocks.DIRT).defaultBlockState();
                for (int down = 1; down <= FOUNDATION && loose(level, pos.below(down)); down++) level.setBlock(pos.below(down), fill, Block.UPDATE_CLIENTS);
            }
            level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS);
            var block = state.getBlock();
            if (block instanceof StairBlock || block instanceof FenceBlock || block instanceof IronBarsBlock) level.getChunk(pos).markPosForPostprocessing(pos);
        }

        private static boolean loose(WorldGenLevel level, BlockPos pos) {
            var state = level.getBlockState(pos);
            return !state.blocksMotion() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
        }

        private static void spawnGnome(WorldGenLevel level, BlockPos home) {
            var gnome = ArcaneEntities.GNOME_ENGINEER.create(level.getLevel());
            if (gnome == null) return;
            gnome.moveTo(home, level.getRandom().nextFloat() * 360, 0);
            gnome.finalizeSpawn(level, level.getCurrentDifficultyAt(home), MobSpawnType.STRUCTURE, null);
            gnome.setPersistenceRequired();
            gnome.settle(home);
            level.addFreshEntity(gnome);
        }
    }
}
