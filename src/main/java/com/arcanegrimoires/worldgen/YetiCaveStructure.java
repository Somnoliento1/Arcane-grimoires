package com.arcanegrimoires.worldgen;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.Rotation;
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

/** The yeti's lair: an iceberg hall sealed in stone, entered only by falling through powder snow at ground level. */
public final class YetiCaveStructure extends Structure {
    /** Blocks of shaft between the hall's neck and the surface. */
    static final int DEPTH = 8;
    /** Ground that must remain above the capsule. */
    static final int COVER = 5;
    private static final int PLUG = 3;
    /** How far the hole's rim may rise or sink from its middle. */
    static final int SLOPE = 3;
    private static final int NEST_CHUNKS = 5;
    private static final MapCodec<YetiCaveStructure> CODEC = simpleCodec(YetiCaveStructure::new);
    private static final StructureType<YetiCaveStructure> TYPE = () -> CODEC;
    private static final StructurePieceType.ContextlessType PIECE = CavePiece::new;

    public static void register() {
        Registry.register(BuiltInRegistries.STRUCTURE_TYPE, ArcaneGrimoires.id("yeti_cave"), TYPE);
        Registry.register(BuiltInRegistries.STRUCTURE_PIECE, ArcaneGrimoires.id("yeti_cave"), PIECE);
    }

    private YetiCaveStructure(StructureSettings settings) { super(settings); }
    @Override public StructureType<?> type() { return TYPE; }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        var level = context.heightAccessor();
        var generator = context.chunkGenerator();
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ();
        IntBinaryOperator ground = (dx, dz) -> generator.getFirstOccupiedHeight(x + dx, z + dz,
                Heightmap.Types.OCEAN_FLOOR_WG, level, context.randomState());
        int surface = ground.applyAsInt(0, 0);
        if (surface < generator.getSeaLevel()) return Optional.empty();
        for (int dx = -8; dx <= 8; dx += 8) for (int dz = -8; dz <= 8; dz += 8) {
            var biome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x + dx), QuartPos.fromBlock(surface),
                    QuartPos.fromBlock(z + dz), context.randomState().sampler());
            if (!context.validBiome().test(biome)) return Optional.empty();
        }
        var shape = YetiCaveShape.get(context.registryAccess().lookupOrThrow(Registries.BLOCK));
        if (surface - DEPTH - shape.pivot.getY() < level.getMinBuildHeight() + 6) return Optional.empty();
        if (!buried(shape.roof, surface, ground) || nearNest(context)) return Optional.empty();
        var center = new BlockPos(x, surface, z);
        var rotation = Rotation.getRandom(context.random());
        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new CavePiece(shape, center, rotation))));
    }

    /** Checks rings around the hole: level ground at the rim, and enough of it over the hall further out. */
    static boolean buried(int[] roof, int surface, IntBinaryOperator ground) {
        for (int radius : new int[]{4, 8, 14, 20, 27, 35, 43}) {
            int highest = Integer.MIN_VALUE;
            for (int r = Math.max(0, radius - 4); r <= Math.min(roof.length - 1, radius + 4); r++) highest = Math.max(highest, roof[r]);
            for (int i = 0; i < 12; i++) {
                double angle = Mth.TWO_PI * i / 12;
                int height = ground.applyAsInt((int) Math.round(radius * Math.cos(angle)), (int) Math.round(radius * Math.sin(angle)));
                if (radius <= 8 && Math.abs(height - surface) > SLOPE) return false;
                if (radius > 8 && height < surface - DEPTH + highest + COVER) return false;
            }
        }
        return true;
    }

    /** Wyvern nests share the snowy slopes and would sit on top of the hole. */
    private static boolean nearNest(GenerationContext context) {
        var nests = context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(ArcaneGrimoires.id("wyvern_nests"));
        if (nests == null || !(nests.placement() instanceof RandomSpreadStructurePlacement spread)) return false;
        var chunk = context.chunkPos();
        for (int dx = -NEST_CHUNKS; dx <= NEST_CHUNKS; dx += NEST_CHUNKS) for (int dz = -NEST_CHUNKS; dz <= NEST_CHUNKS; dz += NEST_CHUNKS) {
            var nest = spread.getPotentialStructureChunk(context.seed(), chunk.x + dx, chunk.z + dz);
            if (nest.getChessboardDistance(chunk) > NEST_CHUNKS) continue;
            int height = context.chunkGenerator().getFirstOccupiedHeight(nest.getMiddleBlockX(), nest.getMiddleBlockZ(),
                    Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            if (height >= 110) return true;
        }
        return false;
    }

    private static final class CavePiece extends StructurePiece {
        private final BlockPos center;
        private final Rotation turn;

        CavePiece(YetiCaveShape shape, BlockPos center, Rotation turn) {
            super(PIECE, 0, bounds(shape, center, turn));
            this.center = center;
            this.turn = turn;
        }

        CavePiece(CompoundTag tag) {
            super(PIECE, tag);
            center = BlockPos.of(tag.getLong("Center"));
            turn = Rotation.valueOf(tag.getString("Turn"));
        }

        private static BoundingBox bounds(YetiCaveShape shape, BlockPos center, Rotation turn) {
            var low = BlockPos.ZERO.subtract(shape.pivot);
            var high = low.offset(shape.size).offset(-1, -1, -1);
            return BoundingBox.fromCorners(center.offset(low.rotate(turn)).below(DEPTH),
                    center.offset(high.rotate(turn)).above(SLOPE));
        }

        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("Center", center.asLong());
            tag.putString("Turn", turn.name());
        }

        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                          RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos ignored) {
            var shape = YetiCaveShape.get(level.registryAccess().lookupOrThrow(Registries.BLOCK));
            var states = new BlockState[shape.palette.length];
            for (int i = 0; i < states.length; i++) states[i] = shape.palette[i].rotate(turn);
            int neck = center.getY() - DEPTH;
            var pos = new BlockPos.MutableBlockPos();
            for (int x = Math.max(clip.minX(), boundingBox.minX()); x <= Math.min(clip.maxX(), boundingBox.maxX()); x++) {
                for (int z = Math.max(clip.minZ(), boundingBox.minZ()); z <= Math.min(clip.maxZ(), boundingBox.maxZ()); z++) {
                    var local = YetiCaveShape.unrotate(x - center.getX(), z - center.getZ(), turn);
                    for (int y = boundingBox.minY(); y <= neck; y++) {
                        int cell = shape.cell(local.getX(), y - neck, local.getZ());
                        if (cell == YetiCaveShape.OUTSIDE) continue;
                        pos.set(x, y, z);
                        if (cell == YetiCaveShape.CASING) seal(level, pos, random);
                        else level.setBlock(pos, states[cell], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                    if (shape.nearHole(local.getX(), local.getZ(), 4)) shaft(level, shape, local, pos.set(x, neck, z), random);
                }
            }
            var home = at(shape.yeti);
            if (clip.isInside(home)) spawnYeti(level, home);
            for (BlockPos bat : shape.bats) {
                var roost = at(bat);
                if (clip.isInside(roost)) spawnBat(level, roost);
            }
        }

        private BlockPos at(BlockPos offset) { return center.below(DEPTH).offset(offset.rotate(turn)); }

        /** Continues the hole up to whatever height the ground has in this column. */
        private void shaft(WorldGenLevel level, YetiCaveShape shape, BlockPos local, BlockPos.MutableBlockPos pos, RandomSource random) {
            int neck = pos.getY();
            int top = Mth.clamp(level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, pos.getX(), pos.getZ()) - 1,
                    center.getY() - SLOPE, center.getY() + SLOPE);
            boolean hole = shape.hole(local.getX(), local.getZ()), wall = shape.nearHole(local.getX(), local.getZ(), 1);
            for (int y = neck + 1; y <= top; y++) {
                pos.setY(y);
                if (hole) level.setBlock(pos, (y > top - PLUG ? Blocks.POWDER_SNOW : Blocks.CAVE_AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
                // Deep enough that no ice shows around the snow.
                else if (wall && y < top - PLUG - SLOPE) level.setBlock(pos, Blocks.PACKED_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
                else seal(level, pos, random);
            }
            // Grass and flowers would give the hole away. A tree only hides it better.
            for (int y = top + 1; hole && y <= top + 2; y++) {
                var plant = level.getBlockState(pos.setY(y));
                if (!plant.isAir() && !plant.is(BlockTags.LOGS) && !plant.is(BlockTags.LEAVES))
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }

        /** Leaves natural ground alone and closes everything else: caves, water, lava, gravel and ice. */
        private static void seal(WorldGenLevel level, BlockPos pos, RandomSource random) {
            var state = level.getBlockState(pos);
            if (state.isSolidRender(level, pos) && !(state.getBlock() instanceof FallingBlock)
                    && !state.is(BlockTags.ICE) && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) return;
            boolean deep = pos.getY() < random.nextInt(8);
            level.setBlock(pos, (deep ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
        }

        private static void spawnYeti(WorldGenLevel level, BlockPos home) {
            var yeti = ArcaneEntities.HORNED_YETI.create(level.getLevel());
            if (yeti == null) return;
            yeti.moveTo(home, level.getRandom().nextFloat() * 360, 0);
            yeti.finalizeSpawn(level, level.getCurrentDifficultyAt(home), MobSpawnType.STRUCTURE, null);
            yeti.guardLair(home);
            level.addFreshEntity(yeti);
        }

        private static void spawnBat(WorldGenLevel level, BlockPos roost) {
            var bat = EntityType.BAT.create(level.getLevel());
            if (bat == null) return;
            bat.moveTo(roost, 0, 0);
            bat.setPersistenceRequired();
            level.addFreshEntity(bat);
        }
    }
}
