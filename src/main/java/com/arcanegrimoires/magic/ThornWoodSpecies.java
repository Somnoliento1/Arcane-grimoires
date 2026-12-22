package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;

/** The natural wood palette shared by the thorn beast and the Garden of Eden. */
public enum ThornWoodSpecies {
    OAK("oak_log", "oak_leaves", BlockTags.OAK_LOGS, 0),
    SPRUCE("spruce_log", "spruce_leaves", BlockTags.SPRUCE_LOGS, 0),
    BIRCH("birch_log", "birch_leaves", BlockTags.BIRCH_LOGS, 0),
    JUNGLE("jungle_log", "jungle_leaves", BlockTags.JUNGLE_LOGS, 0),
    ACACIA("acacia_log", "acacia_leaves", BlockTags.ACACIA_LOGS, 0),
    DARK_OAK("dark_oak_log", "dark_oak_leaves", BlockTags.DARK_OAK_LOGS, 0),
    CHERRY("cherry_log", "cherry_leaves", BlockTags.CHERRY_LOGS, 0xF5A9C5),
    MANGROVE("mangrove_log", "mangrove_leaves", BlockTags.MANGROVE_LOGS, 0),
    CRIMSON("crimson_stem", "nether_wart_block", BlockTags.CRIMSON_STEMS, 0xC64750),
    WARPED("warped_stem", "warped_wart_block", BlockTags.WARPED_STEMS, 0x32BDAE);

    private static final ThornWoodSpecies[] SPECIES = values();
    private final String log;
    private final String foliage;
    private final TagKey<Block> tag;
    private final int nativeLeafColor;

    ThornWoodSpecies(String log, String foliage, TagKey<Block> tag, int nativeLeafColor) {
        this.log = log;
        this.foliage = foliage;
        this.tag = tag;
        this.nativeLeafColor = nativeLeafColor;
    }

    public String log() { return log; }
    public String foliage() { return foliage; }

    public record Palette(ThornWoodSpecies species, int foliageTint, ResourceLocation biome) {
        public Palette resolve(Level level) {
            Biome actual = level.registryAccess().registryOrThrow(Registries.BIOME).get(biome);
            return actual == null ? this : new Palette(species, species.foliageTint(actual), biome);
        }
    }

    /** Two equally represented woods at a biome border; identical palettes for a single wood. */
    public record Blend(Palette primary, Palette secondary) {
        public boolean mixed() { return primary.species() != secondary.species(); }
        public Palette at(double x) { return x < 0 ? primary : secondary; }
        public Blend resolve(Level level) { return new Blend(primary.resolve(level), secondary.resolve(level)); }
    }

    private record BiomeSample(int count, BlockPos closest, double distance) {}

    public boolean precoloredFoliage() { return nativeLeafColor != 0; }

    public boolean netherWood() { return this == CRIMSON || this == WARPED; }

    public int fallingColor(int tint) {
        return precoloredFoliage() ? nativeLeafColor : tint;
    }

    public int foliageTint(Level level, Vec3 position) {
        return foliageTint(level.getBiome(BlockPos.containing(position)).value());
    }

    public Palette palette(Level level, Vec3 position) {
        var biome = level.getBiome(BlockPos.containing(position));
        var id = biome.unwrapKey().map(key -> key.location()).orElse(ResourceLocation.withDefaultNamespace("plains"));
        return new Palette(this, foliageTint(biome.value()), id);
    }

    private int foliageTint(Biome biome) {
        return (switch (this) {
            case SPRUCE -> FoliageColor.getEvergreenColor();
            case BIRCH -> FoliageColor.getBirchColor();
            case MANGROVE -> FoliageColor.getMangroveColor();
            case CHERRY, CRIMSON, WARPED -> 0xFFFFFF;
            default -> {
                int natural = biome.getFoliageColor() & 0xFFFFFF;
                if (natural != 0 || biome.getSpecialEffects().getFoliageColorOverride().isPresent()) yield natural;
                // Dedicated servers do not load the vanilla client foliage colormap.
                yield switch (this) {
                    case JUNGLE -> 0x30BB2B;
                    case ACACIA -> 0xADA42D;
                    case DARK_OAK -> 0x517B39;
                    default -> 0x59AE30;
                };
            }
        }) & 0xFFFFFF;
    }

    public static ThornWoodSpecies detect(Level level, Vec3 position) {
        return detectBlend(level, position).primary().species();
    }

    public static Blend detectBlend(Level level, Vec3 position) {
        BlockPos origin = BlockPos.containing(position);
        boolean nether = level.dimension() == Level.NETHER;
        var samples = new EnumMap<ThornWoodSpecies, BiomeSample>(ThornWoodSpecies.class);
        for (int x = -12; x <= 12; x += 12) {
            for (int z = -12; z <= 12; z += 12) {
                sampleBiome(level, origin.offset(x, 0, z), position, samples);
            }
        }
        if (nether) {
            sampleBiome(level, origin.above(12), position, samples);
            sampleBiome(level, origin.below(12), position, samples);
        }

        var ranked = samples.entrySet().stream().sorted(Comparator
                .<Map.Entry<ThornWoodSpecies, BiomeSample>>comparingInt(entry -> -entry.getValue().count())
                .thenComparingDouble(entry -> entry.getValue().distance()).thenComparing(Map.Entry::getKey)).toList();
        ThornWoodSpecies nearest = nearestWood(level, position, nether);
        if (ranked.size() >= 2) {
            var first = ranked.get(0);
            var second = ranked.get(1);
            if (nearest == second.getKey()) {
                var swap = first;
                first = second;
                second = swap;
            }
            return new Blend(first.getKey().palette(level, Vec3.atCenterOf(first.getValue().closest())),
                    second.getKey().palette(level, Vec3.atCenterOf(second.getValue().closest())));
        }
        if (nearest == null) {
            nearest = ranked.isEmpty() ? (nether ? CRIMSON : OAK) : ranked.getFirst().getKey();
        }
        var sample = samples.get(nearest);
        Palette palette = nearest.palette(level, sample == null ? position : Vec3.atCenterOf(sample.closest()));
        return new Blend(palette, palette);
    }

    private static void sampleBiome(Level level, BlockPos pos, Vec3 origin, Map<ThornWoodSpecies, BiomeSample> samples) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return;
        ThornWoodSpecies wood = biomeWood(level, pos);
        if (wood == null) return;
        double distance = Vec3.atCenterOf(pos).distanceToSqr(origin);
        var prior = samples.get(wood);
        if (prior == null) samples.put(wood, new BiomeSample(1, pos, distance));
        else if (distance < prior.distance()) samples.put(wood, new BiomeSample(prior.count() + 1, pos, distance));
        else samples.put(wood, new BiomeSample(prior.count() + 1, prior.closest(), prior.distance()));
    }

    private static ThornWoodSpecies nearestWood(Level level, Vec3 position, boolean nether) {
        BlockPos origin = BlockPos.containing(position);
        int radius = nether ? 16 : 8;
        double best = radius * radius + .0001;
        ThornWoodSpecies chosen = null;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius))) {
            double distance = pos.distToCenterSqr(position.x, position.y, position.z);
            if (distance >= best || level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.isAir() || !state.is(BlockTags.LOGS)) continue;
            for (ThornWoodSpecies wood : SPECIES) {
                if (nether && !wood.netherWood()) continue;
                if (state.is(wood.tag)) {
                    best = distance;
                    chosen = wood;
                    break;
                }
            }
        }
        return chosen;
    }

    private static ThornWoodSpecies biomeWood(Level level, BlockPos pos) {
        String biome = level.getBiome(pos).unwrapKey().map(key -> key.location().getPath()).orElse("");
        if (biome.contains("warped")) return WARPED;
        if (biome.contains("crimson")) return CRIMSON;
        if (level.dimension() == Level.NETHER) return null;
        if (biome.contains("cherry")) return CHERRY;
        if (biome.contains("dark_forest")) return DARK_OAK;
        if (biome.contains("birch")) return BIRCH;
        if (biome.contains("jungle")) return JUNGLE;
        if (biome.contains("swamp")) return MANGROVE;
        if (biome.contains("savanna")) return ACACIA;
        if (biome.contains("taiga") || biome.contains("snow") || biome.contains("frozen")
                || biome.contains("ice") || biome.equals("grove") || biome.equals("jagged_peaks")) return SPRUCE;
        return OAK;
    }
}
