package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.boss.HolyGrailBlock;
import com.arcanegrimoires.boss.SaberChallenge;
import com.mojang.serialization.MapCodec;
import java.util.HashSet;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

/** Saber's ruined castle, on the level ground of plains, meadows and open woods. */
public final class CastleStructure extends Structure {
    private static final int FOUNDATION = 24;
    private static final int NEIGHBOUR_CHUNKS = 4;
    private static final int[][] SITES = {{0, 0}, {32, 0}, {-32, 0}, {0, 32}, {0, -32}, {32, 32}, {-32, -32}, {32, -32}, {-32, 32}};
    private static final ResourceKey<LootTable> CHEST = ResourceKey.create(Registries.LOOT_TABLE, ArcaneGrimoires.id("chests/ruined_castle"));
    private static final MapCodec<CastleStructure> CODEC = simpleCodec(CastleStructure::new);
    private static final StructureType<CastleStructure> TYPE = () -> CODEC;
    private static final StructurePieceType.ContextlessType PIECE = Piece::new;

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ArcaneGrimoires.id("ruined_castle"), TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, ArcaneGrimoires.id("ruined_castle"), PIECE);
    }

    /** What is the floor of a castle, or under it, among the blocks of a box. */
    public static Predicate<BlockPos> floors(ServerLevel level, AABB box) {
        var castles = new HashSet<Piece>();
        for (int x = SectionPos.blockToSectionCoord(box.minX); x <= SectionPos.blockToSectionCoord(box.maxX); x++)
            for (int z = SectionPos.blockToSectionCoord(box.minZ); z <= SectionPos.blockToSectionCoord(box.maxZ); z++) {
                if (!level.hasChunk(x, z)) continue;
                for (var start : level.structureManager().startsForStructure(new ChunkPos(x, z), structure -> structure instanceof CastleStructure))
                    for (var piece : start.getPieces()) if (piece instanceof Piece castle) castles.add(castle);
            }
        return pos -> castles.stream().anyMatch(castle -> castle.floor(pos));
    }

    private CastleStructure(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE; }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        for (int[] shift : SITES) {
            var center = ColiseumStructure.site(context, x + shift[0], z + shift[1]);
            if (center == null) continue;
            if (ColiseumStructure.crowded(context, new ChunkPos(center), NEIGHBOUR_CHUNKS, ColiseumStructure.OUTPOSTS, ArcaneGrimoires.id("goblin_camps"),
                    ArcaneGrimoires.id("coliseums"), ArcaneGrimoires.id("gnome_workshops"))) return Optional.empty();
            var turn = Rotation.getRandom(context.random());
            long seed = context.random().nextLong();
            return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new Piece(center, turn, seed))));
        }
        return Optional.empty();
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
            var corner = new BlockPos(CastleShape.HALF_X, 0, CastleShape.HALF_Z).rotate(turn);
            return BoundingBox.fromCorners(center.offset(corner).above(), center.offset(-corner.getX(), CastleShape.TOP, -corner.getZ()));
        }

        private boolean floor(BlockPos pos) {
            if (pos.getY() - center.getY() > CastleShape.GRAIL.getY()) return false;
            var local = YetiCaveShape.unrotate(pos.getX() - center.getX(), pos.getZ() - center.getZ(), turn);
            return new CastleShape(seed).column(local.getX(), local.getZ()).floor(pos.getY() - center.getY());
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("Center", center.asLong());
            tag.putString("Turn", turn.name());
            tag.putLong("Seed", seed);
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos ignored) {
            var shape = new CastleShape(seed);
            for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++)
                for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                    var local = YetiCaveShape.unrotate(x - center.getX(), z - center.getZ(), turn);
                    build(level, shape.column(local.getX(), local.getZ()), x, z);
                }
            var grail = center.offset(CastleShape.GRAIL.rotate(turn));
            if (clip.isInside(grail)) level.setBlock(grail, SaberChallenge.GRAIL.defaultBlockState()
                    .setValue(HolyGrailBlock.FACING, turn.rotate(Direction.SOUTH)), Block.UPDATE_CLIENTS);
            for (var spot : CastleShape.CHESTS) createChest(level, clip, random, center.offset(spot.rotate(turn)), CHEST,
                    Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, turn.rotate(spot.getZ() > 0 ? Direction.NORTH : Direction.SOUTH)));
        }

        private void build(WorldGenLevel level, CastleShape.Column column, int x, int z) {
            var pos = new BlockPos.MutableBlockPos(x, 0, z);
            boolean building = column.building();
            var first = column.at(1);
            // Under the rubble the ground keeps its own surface, unless it is missing.
            if (building || first != null && !first.is(Blocks.VINE)) for (int y = building ? -1 : 0; y > -FOUNDATION && loose(level, pos.setY(center.getY() + y)); y--)
                level.setBlock(pos, Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 0; y <= CastleShape.TOP; y++) {
                var state = column.at(y);
                if (state == null) continue;
                pos.setY(center.getY() + y);
                if (state.isAir() && level.isEmptyBlock(pos)) continue;
                level.setBlock(pos, state.rotate(turn), Block.UPDATE_CLIENTS);
                var block = state.getBlock();
                if (block instanceof StairBlock || block instanceof WallBlock || block instanceof IronBarsBlock || block instanceof VineBlock)
                    level.getChunk(pos).markPosForPostprocessing(pos);
                else if (block instanceof WallBannerBlock && level.getBlockEntity(pos) instanceof BannerBlockEntity banner)
                    banner.applyComponentsFromItemStack(standard(level));
            }
        }

        /** Saber's colours: a golden ring on blue. */
        private static ItemStack standard(WorldGenLevel level) {
            var patterns = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
            var banner = new ItemStack(Items.BLUE_BANNER);
            banner.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers.Builder()
                    .add(patterns.getOrThrow(BannerPatterns.STRAIGHT_CROSS), DyeColor.YELLOW).add(patterns.getOrThrow(BannerPatterns.RHOMBUS_MIDDLE), DyeColor.YELLOW)
                    .add(patterns.getOrThrow(BannerPatterns.CIRCLE_MIDDLE), DyeColor.BLUE).add(patterns.getOrThrow(BannerPatterns.BORDER), DyeColor.YELLOW).build());
            return banner;
        }

        private static boolean loose(WorldGenLevel level, BlockPos pos) {
            var state = level.getBlockState(pos);
            return !state.blocksMotion() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS);
        }
    }
}
