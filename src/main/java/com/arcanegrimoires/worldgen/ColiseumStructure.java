package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.dungeon.BossPortalBlock;
import com.arcanegrimoires.dungeon.DungeonKind;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.storage.loot.LootTable;

/** The ruined coliseum, set on the flattest open ground of plains, savannas and deserts. */
public final class ColiseumStructure extends Structure {
    /** Largest difference in height over the whole site. The terrain adaptation smooths out the rest. */
    static final int SLOPE = 10;
    private static final int FOUNDATION = 24;
    private static final int NEIGHBOUR_CHUNKS = 5;
    static final ResourceLocation OUTPOSTS = ResourceLocation.withDefaultNamespace("pillager_outposts");
    private static final int[][] SITES = {{0, 0}, {32, 0}, {-32, 0}, {0, 32}, {0, -32}, {32, 32}, {-32, -32}, {32, -32}, {-32, 32}};
    private static final ResourceKey<LootTable> CHEST = ResourceKey.create(Registries.LOOT_TABLE, ArcaneGrimoires.id("chests/coliseum"));
    private static final MapCodec<ColiseumStructure> CODEC = simpleCodec(ColiseumStructure::new);
    private static final StructureType<ColiseumStructure> TYPE = () -> CODEC;
    private static final StructurePieceType.ContextlessType PIECE = Piece::new;

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ArcaneGrimoires.id("coliseum"), TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, ArcaneGrimoires.id("coliseum"), PIECE);
    }

    private ColiseumStructure(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE; }

    /** Looks for level ground around the chunk, because few sites this wide are flat. */
    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        for (int[] shift : SITES) {
            var center = site(context, x + shift[0], z + shift[1]);
            if (center == null) continue;
            boolean dry = biome(context, center.getX(), center.getZ()).is(Biomes.DESERT);
            if (crowded(context, new ChunkPos(center), NEIGHBOUR_CHUNKS, OUTPOSTS,
                    dry ? ResourceLocation.withDefaultNamespace("desert_pyramids") : ArcaneGrimoires.id("goblin_camps"))) return Optional.empty();
            var turn = Rotation.getRandom(context.random());
            long seed = context.random().nextLong();
            return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new Piece(center, turn, seed, dry))));
        }
        return Optional.empty();
    }

    static BlockPos site(GenerationContext context, int x, int z) {
        for (int dx = -24; dx <= 24; dx += 24) for (int dz = -24; dz <= 24; dz += 24)
            if (!context.validBiome().test(biome(context, x + dx, z + dz))) return null;
        var level = context.heightAccessor();
        var generator = context.chunkGenerator();
        int floor = level(generator.getSeaLevel(), (dx, dz) -> generator.getFirstOccupiedHeight(x + dx, z + dz,
                Heightmap.Types.OCEAN_FLOOR_WG, level, context.randomState()));
        return floor == Integer.MIN_VALUE ? null : new BlockPos(x, floor, z);
    }

    /** Just over the sea, where every biome of the surface already shows. */
    private static Holder<Biome> biome(GenerationContext context, int x, int z) {
        return context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(context.chunkGenerator().getSeaLevel() + 8),
                QuartPos.fromBlock(z), context.randomState().sampler());
    }
    /** The height to build at, or MIN_VALUE if the site is under water or too steep. */
    static int level(int sea, IntBinaryOperator ground) {
        int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE, sum = 0, count = 0;
        for (int dx = -32; dx <= 32; dx += 16) for (int dz = -32; dz <= 32; dz += 16) {
            int height = ground.applyAsInt(dx, dz);
            lowest = Math.min(lowest, height);
            highest = Math.max(highest, height);
            if (height < sea || highest - lowest > SLOPE) return Integer.MIN_VALUE;
            sum += height;
            count++;
        }
        return Math.round(sum / (float) count);
    }

    /** Other structures of the same open ground are placed without knowing about this one. */
    static boolean crowded(GenerationContext context, ChunkPos chunk, int reach, ResourceLocation... others) {
        var sets = context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        for (var id : others) {
            var set = sets.get(id);
            if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement spread)) continue;
            for (int dx = -reach; dx <= reach; dx += reach) for (int dz = -reach; dz <= reach; dz += reach)
                if (spread.getPotentialStructureChunk(context.seed(), chunk.x + dx, chunk.z + dz).getChessboardDistance(chunk) <= reach) return true;
        }
        return false;
    }

    private static final class Piece extends StructurePiece {
        private final BlockPos center;
        private final Rotation turn;
        private final long seed;
        private final boolean dry;

        Piece(BlockPos center, Rotation turn, long seed, boolean dry) {
            super(PIECE, 0, bounds(center, turn));
            this.center = center;
            this.turn = turn;
            this.seed = seed;
            this.dry = dry;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            center = BlockPos.of(tag.getLong("Center"));
            turn = Rotation.valueOf(tag.getString("Turn"));
            seed = tag.getLong("Seed");
            dry = tag.getBoolean("Dry");
        }

        /** Starts one above the floor: the terrain adaptation levels the ground right under the box. */
        private static BoundingBox bounds(BlockPos center, Rotation turn) {
            var corner = new BlockPos(ColiseumShape.HALF_X, 0, ColiseumShape.HALF_Z).rotate(turn);
            return BoundingBox.fromCorners(center.offset(corner).above(), center.offset(-corner.getX(), ColiseumShape.TOP, -corner.getZ()));
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("Center", center.asLong());
            tag.putString("Turn", turn.name());
            tag.putLong("Seed", seed);
            tag.putBoolean("Dry", dry);
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos ignored) {
            var shape = new ColiseumShape(seed, dry);
            for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++)
                for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                    var local = YetiCaveShape.unrotate(x - center.getX(), z - center.getZ(), turn);
                    build(level, shape.column(local.getX(), local.getZ()), x, z);
                }
            gate(level, clip);
            chest(level, clip, random, new BlockPos(5, 1, 20), Direction.WEST);
            chest(level, clip, random, new BlockPos(-5, 1, -20), Direction.EAST);
        }

        /** The portal of the Champion stands in the middle of the arena, across the way between the two great gates. */
        private void gate(WorldGenLevel level, BoundingBox clip) {
            for (int z = -3; z <= 3; z++) for (int y = 1; y <= 7; y++) {
                int side = Math.abs(z);
                BlockState state = side <= 1 && y <= 4 ? BossPortalBlock.of(DungeonKind.GLADIATOR, Direction.Axis.Z, true)
                        : side == 2 && y <= 5 ? (y == 1 || y == 5 ? Blocks.CHISELED_SANDSTONE : Blocks.QUARTZ_PILLAR).defaultBlockState()
                        : side <= 1 && y == 5 ? Blocks.RED_TERRACOTTA.defaultBlockState()
                        : side <= 2 && y == 6 ? Blocks.SMOOTH_SANDSTONE.defaultBlockState()
                        : side == 0 && y == 7 ? Blocks.CHISELED_SANDSTONE.defaultBlockState()
                        : side == 3 && y == 1 ? Blocks.CUT_SANDSTONE.defaultBlockState()
                        : side == 3 && y == 2 ? Blocks.LANTERN.defaultBlockState() : null;
                var pos = center.offset(new BlockPos(0, y, z).rotate(turn));
                if (state != null && clip.isInside(pos)) level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS);
            }
        }
        private void build(WorldGenLevel level, ColiseumShape.Column column, int x, int z) {
            var pos = new BlockPos.MutableBlockPos(x, 0, z);
            boolean building = column.building();
            // From the ground up, so the sand always has something under it.
            if (building || column.at(1) != null && !column.at(1).is(Blocks.VINE)) {
                int bottom = 0;
                while (bottom > -FOUNDATION && loose(level, pos.setY(center.getY() + bottom - 1))) bottom--;
                for (int y = bottom; y < 0; y++) level.setBlock(pos.setY(center.getY() + y), Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                // Under the rubble the ground keeps its own surface, unless it is missing.
                if (!building && loose(level, pos.setY(center.getY()))) level.setBlock(pos, Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (int y = 0; y <= ColiseumShape.TOP; y++) {
                var state = column.at(y);
                if (state == null) continue;
                pos.setY(center.getY() + y);
                if (state.isAir() && level.isEmptyBlock(pos)) continue;
                level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS);
                var block = state.getBlock();
                if (block instanceof StairBlock || block instanceof WallBlock || block instanceof IronBarsBlock || block instanceof VineBlock)
                    level.getChunk(pos).markPosForPostprocessing(pos);
            }
        }

        private static boolean loose(WorldGenLevel level, BlockPos pos) {
            var state = level.getBlockState(pos);
            return !state.blocksMotion() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
        }

        private void chest(WorldGenLevel level, BoundingBox clip, RandomSource random, BlockPos local, Direction facing) {
            createChest(level, clip, random, center.offset(local.rotate(turn)), CHEST,
                    Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, turn.rotate(facing)));
        }
    }
}
