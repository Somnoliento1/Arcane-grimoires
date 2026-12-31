package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.duel.Beast;
import com.arcanegrimoires.dungeon.Blueprint.Role;
import com.arcanegrimoires.worldgen.RuinNoise;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Everything that changes from one dungeon to another: each boss has its own, and the common ones have none. A new boss or a new common dungeon starts here, always at the end of the list. */
public enum DungeonKind implements StringRepresentable {
    YETI(0x9FDCFF), GLADIATOR(0xF2B544), HERALD(0xC79BFF),
    SALAMANDER(Beast.SALAMANDER, new Theme(Shape.CAVE, new Block[]{Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.MAGMA_BLOCK, Blocks.BLACKSTONE},
            new Block[]{Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS}, new Block[]{Blocks.BLACKSTONE, Blocks.NETHERRACK},
            Blocks.ORANGE_STAINED_GLASS, Blocks.CRACKED_NETHER_BRICKS, Blocks.POLISHED_BASALT, Blocks.SHROOMLIGHT, Blocks.WAXED_COPPER_BULB, Blocks.BLACKSTONE_STAIRS, Blocks.BLACKSTONE_SLAB, Blocks.ORANGE_CANDLE, false,
            new Block[]{Blocks.BONE_BLOCK, Blocks.DECORATED_POT, Blocks.SKELETON_SKULL, Blocks.COAL_BLOCK}, ParticleTypes.FLAME)),
    ROC(Beast.ROC, new Theme(Shape.HALL, new Block[]{Blocks.CALCITE, Blocks.POLISHED_DIORITE, Blocks.WAXED_OXIDIZED_CUT_COPPER, Blocks.SMOOTH_QUARTZ},
            new Block[]{Blocks.SMOOTH_QUARTZ, Blocks.CALCITE, Blocks.POLISHED_DIORITE}, new Block[]{Blocks.CALCITE, Blocks.WAXED_OXIDIZED_CUT_COPPER},
            Blocks.WAXED_OXIDIZED_COPPER_GRATE, Blocks.CRACKED_STONE_BRICKS, Blocks.QUARTZ_PILLAR, Blocks.WAXED_OXIDIZED_COPPER, Blocks.WAXED_OXIDIZED_COPPER_BULB, Blocks.QUARTZ_STAIRS, Blocks.QUARTZ_SLAB, Blocks.CYAN_CANDLE, false,
            new Block[]{Blocks.HAY_BLOCK, Blocks.DECORATED_POT, Blocks.HAY_BLOCK, Blocks.SKELETON_SKULL}, ParticleTypes.CLOUD)),
    TITAN(Beast.TITAN, new Theme(Shape.CAVE, new Block[]{Blocks.TUFF, Blocks.PACKED_MUD, Blocks.HONEYCOMB_BLOCK, Blocks.TUFF},
            new Block[]{Blocks.TUFF_BRICKS, Blocks.PACKED_MUD, Blocks.TUFF}, new Block[]{Blocks.TUFF, Blocks.DRIPSTONE_BLOCK},
            Blocks.YELLOW_STAINED_GLASS, Blocks.CRACKED_STONE_BRICKS, Blocks.DRIPSTONE_BLOCK, Blocks.HONEYCOMB_BLOCK, Blocks.WAXED_COPPER_BULB, Blocks.TUFF_BRICK_STAIRS, Blocks.TUFF_BRICK_SLAB, Blocks.YELLOW_CANDLE, false,
            new Block[]{Blocks.BONE_BLOCK, Blocks.DECORATED_POT, Blocks.HONEYCOMB_BLOCK, Blocks.SKELETON_SKULL}, ParticleTypes.WAX_ON)),
    LEVIATHAN(Beast.LEVIATHAN, new Theme(Shape.TEMPLE, new Block[]{Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE, Blocks.SEA_LANTERN, Blocks.DARK_PRISMARINE},
            new Block[]{Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE}, new Block[]{Blocks.DARK_PRISMARINE, Blocks.PRISMARINE},
            Blocks.BLUE_STAINED_GLASS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.SEA_LANTERN, Blocks.WAXED_OXIDIZED_COPPER_BULB, Blocks.PRISMARINE_BRICK_STAIRS, Blocks.PRISMARINE_BRICK_SLAB, Blocks.BLUE_CANDLE, true,
            new Block[]{Blocks.DEAD_BRAIN_CORAL_BLOCK, Blocks.DECORATED_POT, Blocks.DRIED_KELP_BLOCK, Blocks.BARREL}, ParticleTypes.SPLASH)),
    BEHEMOTH(Beast.BEHEMOTH, new Theme(Shape.HALL, new Block[]{Blocks.DEEPSLATE_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.WAXED_CUT_COPPER, Blocks.POLISHED_DEEPSLATE},
            new Block[]{Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS}, new Block[]{Blocks.DEEPSLATE_BRICKS, Blocks.WAXED_COPPER_BLOCK},
            Blocks.WAXED_COPPER_GRATE, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.WAXED_CHISELED_COPPER, Blocks.RED_CONCRETE, Blocks.WAXED_COPPER_BULB, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.RED_CANDLE, false,
            new Block[]{Blocks.WAXED_CUT_COPPER, Blocks.DECORATED_POT, Blocks.BARREL, Blocks.SKELETON_SKULL}, ParticleTypes.ELECTRIC_SPARK)),
    HYDRA(Beast.HYDRA, new Theme(Shape.CAVE, new Block[]{Blocks.MOSSY_STONE_BRICKS, Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT, Blocks.MOSSY_COBBLESTONE},
            new Block[]{Blocks.MOSS_BLOCK, Blocks.MUD_BRICKS, Blocks.MOSSY_COBBLESTONE}, new Block[]{Blocks.MOSS_BLOCK, Blocks.ROOTED_DIRT},
            Blocks.LIME_STAINED_GLASS, Blocks.CRACKED_STONE_BRICKS, Blocks.MANGROVE_WOOD, Blocks.VERDANT_FROGLIGHT, Blocks.WAXED_OXIDIZED_COPPER_BULB, Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICK_SLAB, Blocks.GREEN_CANDLE, false,
            new Block[]{Blocks.AZALEA, Blocks.DECORATED_POT, Blocks.FLOWERING_AZALEA, Blocks.SKELETON_SKULL}, ParticleTypes.ITEM_SLIME)),
    DRAGON(Beast.DRAGON, new Theme(Shape.CAVE, new Block[]{Blocks.DEEPSLATE_TILES, Blocks.POLISHED_DEEPSLATE, Blocks.BLUE_ICE, Blocks.DEEPSLATE_TILES},
            new Block[]{Blocks.DEEPSLATE_TILES, Blocks.SNOW_BLOCK, Blocks.POLISHED_DIORITE}, new Block[]{Blocks.DEEPSLATE_TILES, Blocks.PACKED_ICE},
            Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.PACKED_ICE, Blocks.BLUE_ICE, Blocks.WAXED_OXIDIZED_COPPER_BULB, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_SLAB, Blocks.LIGHT_BLUE_CANDLE, true,
            new Block[]{Blocks.BONE_BLOCK, Blocks.DECORATED_POT, Blocks.WITHER_SKELETON_SKULL, Blocks.BONE_BLOCK}, ParticleTypes.SNOWFLAKE)),
    WOLF(Beast.WOLF, new Theme(Shape.TEMPLE, new Block[]{Blocks.DEEPSLATE_BRICKS, Blocks.COAL_BLOCK, Blocks.AMETHYST_BLOCK, Blocks.POLISHED_BLACKSTONE},
            new Block[]{Blocks.POLISHED_DEEPSLATE, Blocks.COAL_BLOCK, Blocks.CRACKED_DEEPSLATE_TILES}, new Block[]{Blocks.COAL_BLOCK, Blocks.DEEPSLATE_BRICKS},
            Blocks.PURPLE_STAINED_GLASS, Blocks.CRACKED_NETHER_BRICKS, Blocks.POLISHED_BASALT, Blocks.AMETHYST_BLOCK, Blocks.WAXED_EXPOSED_COPPER_BULB, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.PURPLE_CANDLE, true,
            new Block[]{Blocks.BONE_BLOCK, Blocks.DECORATED_POT, Blocks.SKELETON_SKULL, Blocks.PURPLE_CANDLE}, ParticleTypes.PORTAL)),
    SPHINX(Beast.SPHINX, new Theme(Shape.HALL, new Block[]{Blocks.END_STONE_BRICKS, Blocks.SMOOTH_SANDSTONE, Blocks.OCHRE_FROGLIGHT, Blocks.CHISELED_QUARTZ_BLOCK},
            new Block[]{Blocks.END_STONE_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_SANDSTONE}, new Block[]{Blocks.LAPIS_BLOCK, Blocks.BLUE_TERRACOTTA},
            Blocks.YELLOW_STAINED_GLASS, Blocks.CRACKED_STONE_BRICKS, Blocks.QUARTZ_PILLAR, Blocks.OCHRE_FROGLIGHT, Blocks.WAXED_COPPER_BULB, Blocks.END_STONE_BRICK_STAIRS, Blocks.END_STONE_BRICK_SLAB, Blocks.YELLOW_CANDLE, false,
            new Block[]{Blocks.CHISELED_BOOKSHELF, Blocks.DECORATED_POT, Blocks.DECORATED_POT, Blocks.LECTERN}, ParticleTypes.END_ROD)),
    SOVEREIGN(Beast.SOVEREIGN, new Theme(Shape.TEMPLE, new Block[]{Blocks.PURPUR_BLOCK, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.PEARLESCENT_FROGLIGHT, Blocks.OBSIDIAN},
            new Block[]{Blocks.POLISHED_BLACKSTONE, Blocks.PURPUR_BLOCK, Blocks.POLISHED_BLACKSTONE_BRICKS}, new Block[]{Blocks.OBSIDIAN, Blocks.PURPUR_BLOCK},
            Blocks.MAGENTA_STAINED_GLASS, Blocks.CRACKED_NETHER_BRICKS, Blocks.PURPUR_PILLAR, Blocks.PEARLESCENT_FROGLIGHT, Blocks.WAXED_EXPOSED_COPPER_BULB, Blocks.PURPUR_STAIRS, Blocks.PURPUR_SLAB, Blocks.MAGENTA_CANDLE, true,
            new Block[]{Blocks.END_ROD, Blocks.DECORATED_POT, Blocks.WITHER_SKELETON_SKULL, Blocks.OBSIDIAN}, ParticleTypes.REVERSE_PORTAL)),
    // The common ones, without a boss. Whoever fights in them is in the tag entity_type/dungeon/<name>.
    CATACOMBS(0xB9C6A2, new Theme(Shape.HALL, new Block[]{Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.POLISHED_ANDESITE},
            new Block[]{Blocks.STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.CRACKED_STONE_BRICKS}, new Block[]{Blocks.STONE_BRICKS, Blocks.COBBLESTONE},
            Blocks.GRAY_STAINED_GLASS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.CHISELED_STONE_BRICKS, Blocks.WAXED_COPPER_BULB, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.WHITE_CANDLE, false,
            new Block[]{Blocks.SKELETON_SKULL, Blocks.BONE_BLOCK, Blocks.DECORATED_POT, Blocks.CANDLE}, ParticleTypes.ASH),
            Role.START, Role.COMBAT, Role.HALL, Role.COMBAT, Role.ANTE),
    MINE(0xE0AE6C, new Theme(Shape.HALL, new Block[]{Blocks.STONE, Blocks.COBBLESTONE, Blocks.TUFF, Blocks.ANDESITE},
            new Block[]{Blocks.COBBLESTONE, Blocks.PACKED_MUD, Blocks.STONE}, new Block[]{Blocks.STONE, Blocks.SPRUCE_PLANKS},
            Blocks.WAXED_COPPER_GRATE, Blocks.CRACKED_STONE_BRICKS, Blocks.OAK_LOG, Blocks.OAK_PLANKS, Blocks.WAXED_COPPER_BULB, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_SLAB, Blocks.YELLOW_CANDLE, false,
            new Block[]{Blocks.BARREL, Blocks.RAIL, Blocks.DECORATED_POT, Blocks.CRAFTING_TABLE}, ParticleTypes.WHITE_ASH),
            Role.START, Role.COMBAT, Role.GAP, Role.COMBAT, Role.HALL, Role.ANTE),
    WARREN(0x9BCB62, new Theme(Shape.CAVE, new Block[]{Blocks.PACKED_MUD, Blocks.ROOTED_DIRT, Blocks.MUD_BRICKS, Blocks.MOSS_BLOCK},
            new Block[]{Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.MUD_BRICKS}, new Block[]{Blocks.ROOTED_DIRT, Blocks.PACKED_MUD},
            Blocks.BROWN_STAINED_GLASS, Blocks.CRACKED_STONE_BRICKS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_WOOD, Blocks.WAXED_COPPER_BULB, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_SLAB, Blocks.ORANGE_CANDLE, false,
            new Block[]{Blocks.HAY_BLOCK, Blocks.BARREL, Blocks.DECORATED_POT, Blocks.BONE_BLOCK}, ParticleTypes.MYCELIUM),
            Role.START, Role.COMBAT, Role.COMBAT, Role.HALL, Role.ANTE);

    /** How its rooms are cut. */
    public enum Shape { CAVE, HALL, TEMPLE }

    /**
     * What the dungeon of a beast, and its entrance, are made of.
     *
     * @param wall    the common one, the one that comes in patches, the one that shines here and there, and the one of the borders
     * @param floor   the common one, the one that comes in patches, and the worn one
     * @param ceiling the common one and the rare one
     */
    public record Theme(Shape shape, Block[] wall, Block[] floor, Block[] ceiling, Block bars, Block plug, Block pillar, Block accent, Block lamp,
                        Block stairs, Block slab, Block candle, boolean soul, Block[] clutter, ParticleOptions breath) {}

    public static final Codec<DungeonKind> CODEC = StringRepresentable.fromEnum(DungeonKind::values);
    /** Colour of its texts. */
    public final int color;
    /** Null for the bosses that are not one of the ten beasts. */
    public final Beast beast;
    public final Theme theme;
    /** The rooms between the way in and the gate, in order, and those that hang from them. */
    final Role[] road, branches;
    private static final Role[] FIRST_ROAD = {Role.START, Role.COMBAT, Role.GAP, Role.COMBAT, Role.HALL, Role.ANTE};

    DungeonKind(int color) {
        this.color = color;
        beast = null;
        theme = null;
        road = null;
        branches = null;
    }

    DungeonKind(int color, Theme theme, Role... road) {
        this.color = color;
        beast = null;
        this.theme = theme;
        this.road = road;
        branches = new Role[]{Role.TREASURE, Role.SECRET};
    }

    DungeonKind(Beast beast, Theme theme) {
        color = beast.color;
        this.beast = beast;
        this.theme = theme;
        road = switch (beast) {
            case SALAMANDER -> new Role[]{Role.START, Role.COMBAT, Role.LANDMARK, Role.COMBAT, Role.HALL, Role.ANTE};
            case ROC -> new Role[]{Role.START, Role.GAP, Role.COMBAT, Role.LANDMARK, Role.COMBAT, Role.GAP, Role.HALL, Role.ANTE};
            case TITAN -> new Role[]{Role.START, Role.COMBAT, Role.HALL, Role.LANDMARK, Role.COMBAT, Role.ANTE};
            case LEVIATHAN -> new Role[]{Role.START, Role.COMBAT, Role.LANDMARK, Role.HALL, Role.COMBAT, Role.GAP, Role.ANTE};
            case BEHEMOTH -> new Role[]{Role.START, Role.COMBAT, Role.COMBAT, Role.LANDMARK, Role.HALL, Role.COMBAT, Role.ANTE};
            case HYDRA -> new Role[]{Role.START, Role.COMBAT, Role.LANDMARK, Role.GAP, Role.COMBAT, Role.HALL, Role.ANTE};
            case DRAGON -> new Role[]{Role.START, Role.GAP, Role.COMBAT, Role.LANDMARK, Role.COMBAT, Role.HALL, Role.COMBAT, Role.ANTE};
            case WOLF -> new Role[]{Role.START, Role.COMBAT, Role.LANDMARK, Role.COMBAT, Role.HALL, Role.COMBAT, Role.ANTE};
            case SPHINX -> new Role[]{Role.START, Role.COMBAT, Role.LANDMARK, Role.COMBAT, Role.GAP, Role.COMBAT, Role.HALL, Role.ANTE};
            case SOVEREIGN -> new Role[]{Role.START, Role.GAP, Role.COMBAT, Role.LANDMARK, Role.COMBAT, Role.GAP, Role.COMBAT, Role.HALL, Role.ANTE};
        };
        branches = switch (beast) {
            // The hydra and the sphinx keep two treasures, and the wolf hides one more.
            case HYDRA, SPHINX -> new Role[]{Role.ELITE, Role.TREASURE, Role.TREASURE, Role.SECRET};
            case WOLF -> new Role[]{Role.ELITE, Role.TREASURE, Role.SECRET, Role.SECRET};
            default -> new Role[]{Role.ELITE, Role.TREASURE, Role.SECRET};
        };
    }

    /** One without a boss: normal creatures, and a last horde instead. */
    public boolean common() { return beast == null && theme != null; }

    Role[] road() { return road == null ? FIRST_ROAD : road; }
    Role[] branches() { return branches == null ? new Role[]{Role.ELITE, Role.TREASURE, Role.SECRET} : branches; }

    Shape shape() {
        return switch (this) {
            case YETI -> Shape.CAVE;
            case GLADIATOR -> Shape.HALL;
            case HERALD -> Shape.TEMPLE;
            default -> theme.shape;
        };
    }

    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

    private static BlockState of(Block block) { return block.defaultBlockState(); }

    BlockState wall(RuinNoise noise, int x, int y, int z, int height) {
        double grain = noise.grain(x, y, z, 21), wide = noise.patch(x, y, z, 5, 22);
        return of(switch (this) {
            case YETI -> wide > .68 ? Blocks.BLUE_ICE : wide < .27 ? grain < .6 ? Blocks.SNOW_BLOCK : Blocks.CALCITE : grain < .12 ? Blocks.DIORITE : Blocks.PACKED_ICE;
            case GLADIATOR -> height == 0 ? Blocks.CHISELED_SANDSTONE : height == 3 ? Blocks.RED_TERRACOTTA
                    : wide > .66 ? grain < .6 ? Blocks.MUD_BRICKS : Blocks.PACKED_MUD : grain < .45 ? Blocks.CUT_SANDSTONE : grain < .8 ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE;
            case HERALD -> height == 0 || height == 4 ? Blocks.POLISHED_BLACKSTONE : wide > .72 ? grain < .35 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN
                    : grain < .2 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS : grain < .27 ? Blocks.AMETHYST_BLOCK : Blocks.POLISHED_BLACKSTONE_BRICKS;
            default -> theme.wall[height == 0 || height == 4 ? 3 : grain < .05 ? 2 : wide > .62 ? 1 : 0];
        });
    }

    BlockState floor(RuinNoise noise, int x, int y, int z) {
        double grain = noise.grain(x, y, z, 23), wide = noise.patch(x, y, z, 4, 24);
        return of(switch (this) {
            case YETI -> wide > .72 ? Blocks.PACKED_ICE : wide < .25 ? Blocks.CALCITE : grain < .1 ? Blocks.DIORITE : Blocks.SNOW_BLOCK;
            case GLADIATOR -> wide > .7 ? Blocks.PACKED_MUD : grain < .5 ? Blocks.SMOOTH_SANDSTONE : grain < .85 ? Blocks.CUT_SANDSTONE : Blocks.MUD_BRICKS;
            case HERALD -> wide > .76 ? Blocks.OBSIDIAN : (x + z & 3) == 0 && (x - z & 3) == 0 ? Blocks.PURPUR_BLOCK : grain < .15 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.DEEPSLATE_TILES;
            default -> theme.floor[wide > .66 ? 1 : grain < .15 ? 2 : 0];
        });
    }

    BlockState ceiling(RuinNoise noise, int x, int y, int z) {
        double grain = noise.grain(x, y, z, 25);
        return of(switch (this) {
            case YETI -> grain < .3 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            case GLADIATOR -> Math.floorMod(x, 5) == 0 || Math.floorMod(z, 5) == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD : grain < .7 ? Blocks.MUD_BRICKS : Blocks.PACKED_MUD;
            case HERALD -> grain < .08 ? Blocks.CRYING_OBSIDIAN : grain < .3 ? Blocks.BLACKSTONE : Blocks.OBSIDIAN;
            default -> theme.ceiling[grain < .22 ? 1 : 0];
        });
    }

    /** What closes a room while its fight lasts. */
    BlockState bars() {
        return of(switch (this) {
            case YETI -> Blocks.LIGHT_BLUE_STAINED_GLASS;
            case GLADIATOR -> Blocks.WAXED_OXIDIZED_COPPER_GRATE;
            case HERALD -> Blocks.PURPLE_STAINED_GLASS;
            default -> theme.bars;
        });
    }

    BlockState plug() {
        return of(switch (this) {
            case YETI -> Blocks.CRACKED_DEEPSLATE_BRICKS;
            case GLADIATOR -> Blocks.CRACKED_STONE_BRICKS;
            case HERALD -> Blocks.CRACKED_NETHER_BRICKS;
            default -> theme.plug;
        });
    }

    BlockState pillar() {
        return of(switch (this) {
            case YETI -> Blocks.PACKED_ICE;
            case GLADIATOR -> Blocks.QUARTZ_PILLAR;
            case HERALD -> Blocks.OBSIDIAN;
            default -> theme.pillar;
        });
    }

    BlockState accent() {
        return of(switch (this) {
            case YETI -> Blocks.BLUE_ICE;
            case GLADIATOR -> Blocks.RED_TERRACOTTA;
            case HERALD -> Blocks.CRYING_OBSIDIAN;
            default -> theme.accent;
        });
    }

    BlockState lantern() { return of(this == GLADIATOR || theme != null && !theme.soul ? Blocks.LANTERN : Blocks.SOUL_LANTERN); }

    BlockState lamp() {
        return of(switch (this) {
            case YETI -> Blocks.WAXED_OXIDIZED_COPPER_BULB;
            case GLADIATOR -> Blocks.WAXED_COPPER_BULB;
            case HERALD -> Blocks.WAXED_EXPOSED_COPPER_BULB;
            default -> theme.lamp;
        });
    }

    BlockState plate() {
        return of(switch (this) {
            case YETI -> Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE;
            case GLADIATOR -> Blocks.STONE_PRESSURE_PLATE;
            case HERALD -> Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE;
            default -> theme.soul ? Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE : Blocks.STONE_PRESSURE_PLATE;
        });
    }

    ParticleOptions breath() {
        return switch (this) {
            case YETI -> ParticleTypes.SNOWFLAKE;
            case GLADIATOR -> ParticleTypes.FLAME;
            case HERALD -> ParticleTypes.REVERSE_PORTAL;
            default -> theme.breath;
        };
    }

    /** The common fighters of its rooms, in the order in which they come. */
    List<EntityType<? extends Mob>> fighters() {
        return switch (this) {
            case YETI -> List.of(EntityType.STRAY, ArcaneEntities.GOBLIN, ArcaneEntities.GOBLIN, EntityType.STRAY);
            case GLADIATOR -> List.of(ArcaneEntities.SKELETON_GLADIATOR, EntityType.HUSK, ArcaneEntities.SKELETON_GLADIATOR, EntityType.SKELETON);
            case HERALD -> List.of(EntityType.WITHER_SKELETON, ArcaneEntities.CORRUPTED_MAGE, EntityType.WITHER_SKELETON, EntityType.WITHER_SKELETON);
            case SALAMANDER -> List.of(EntityType.HUSK, ArcaneEntities.GOBLIN, EntityType.BLAZE, EntityType.HUSK);
            case ROC -> List.of(EntityType.SKELETON, ArcaneEntities.GOBLIN, ArcaneEntities.GOBLIN, EntityType.SKELETON);
            case TITAN -> List.of(EntityType.ZOMBIE, ArcaneEntities.GOBLIN, EntityType.HUSK, EntityType.ZOMBIE);
            case LEVIATHAN -> List.of(EntityType.DROWNED, EntityType.BOGGED, EntityType.DROWNED, EntityType.DROWNED);
            case BEHEMOTH -> List.of(EntityType.VINDICATOR, EntityType.PILLAGER, ArcaneEntities.SKELETON_GLADIATOR, EntityType.PILLAGER);
            case HYDRA -> List.of(EntityType.BOGGED, EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.BOGGED);
            case DRAGON -> List.of(EntityType.STRAY, EntityType.VINDICATOR, EntityType.STRAY, ArcaneEntities.SKELETON_GLADIATOR);
            case WOLF -> List.of(EntityType.WITHER_SKELETON, EntityType.VINDICATOR, ArcaneEntities.CORRUPTED_MAGE, EntityType.WITHER_SKELETON);
            case SPHINX -> List.of(ArcaneEntities.SKELETON_GLADIATOR, EntityType.WITHER_SKELETON, ArcaneEntities.CORRUPTED_MAGE, ArcaneEntities.SKELETON_GLADIATOR);
            case SOVEREIGN -> List.of(EntityType.WITHER_SKELETON, ArcaneEntities.CORRUPTED_MAGE, EntityType.VINDICATOR, EntityType.WITHER_SKELETON);
            case CATACOMBS, MINE, WARREN -> List.of();
        };
    }

    /** The one that comes in this place of a wave. In a common dungeon, any of its tag: to add a creature is to add a line there. */
    EntityType<?> fighter(int place, RandomSource random) {
        if (!common()) return fighters().get(place % 4);
        var tag = BuiltInRegistries.ENTITY_TYPE.getTag(TagKey.create(Registries.ENTITY_TYPE, ArcaneGrimoires.id("dungeon/" + getSerializedName())));
        if (tag.isEmpty() || tag.get().size() == 0) return EntityType.ZOMBIE;
        return tag.get().get(random.nextInt(tag.get().size())).value();
    }

    /** Who leads the last wave of a common dungeon. A creeper would leave before its fight began. */
    EntityType<?> captain(RandomSource random) {
        for (int i = 0; i < 20; i++) {
            var type = fighter(0, random);
            if (type != EntityType.CREEPER) return type;
        }
        return EntityType.ZOMBIE;
    }

    /** The one that keeps the third seal. */
    EntityType<? extends Mob> elite() {
        return switch (this) {
            case YETI, DRAGON -> ArcaneEntities.FROST_MAGE;
            // The one of the abyssal tides.
            case LEVIATHAN -> ArcaneEntities.CORRUPTED_MAGE;
            case GLADIATOR -> ArcaneEntities.STEEL_MAGE;
            case HERALD, WOLF, SOVEREIGN -> ArcaneEntities.SHADOW_MAGE;
            case SALAMANDER -> ArcaneEntities.ASH_MAGE;
            case ROC -> ArcaneEntities.GALE_MAGE;
            case TITAN -> ArcaneEntities.STONE_MAGE;
            case BEHEMOTH -> ArcaneEntities.THUNDER_MAGE;
            case HYDRA -> ArcaneEntities.THORN_MAGE;
            case SPHINX -> ArcaneEntities.STEEL_MAGE;
            case CATACOMBS, MINE, WARREN -> throw new IllegalStateException("No keeper in " + this);
        };
    }

    /** Whose death ends the dungeon, or null if it ends with a horde. */
    EntityType<?> bossType() {
        return switch (this) {
            case YETI -> ArcaneEntities.HORNED_YETI;
            case GLADIATOR -> ArcaneEntities.COLOSSUS;
            case HERALD -> ArcaneEntities.RUPTURE_HERALD;
            case CATACOMBS, MINE, WARREN -> null;
            default -> ArcaneEntities.BEASTS.get(beast);
        };
    }

    /** The horn wakes its door, and it sleeps again after each victory. */
    public boolean dormant() { return this == HERALD; }
}