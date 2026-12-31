package com.arcanegrimoires.dungeon;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.worldgen.RuinNoise;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The boss that waits at the end of a dungeon, and everything that changes with it. A new boss starts here. */
public enum DungeonKind implements StringRepresentable {
    YETI(0x9FDCFF), GLADIATOR(0xF2B544), HERALD(0xC79BFF);

    public static final Codec<DungeonKind> CODEC = StringRepresentable.fromEnum(DungeonKind::values);
    /** Colour of its texts. */
    public final int color;

    DungeonKind(int color) { this.color = color; }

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
        });
    }

    BlockState floor(RuinNoise noise, int x, int y, int z) {
        double grain = noise.grain(x, y, z, 23), wide = noise.patch(x, y, z, 4, 24);
        return of(switch (this) {
            case YETI -> wide > .72 ? Blocks.PACKED_ICE : wide < .25 ? Blocks.CALCITE : grain < .1 ? Blocks.DIORITE : Blocks.SNOW_BLOCK;
            case GLADIATOR -> wide > .7 ? Blocks.PACKED_MUD : grain < .5 ? Blocks.SMOOTH_SANDSTONE : grain < .85 ? Blocks.CUT_SANDSTONE : Blocks.MUD_BRICKS;
            case HERALD -> wide > .76 ? Blocks.OBSIDIAN : (x + z & 3) == 0 && (x - z & 3) == 0 ? Blocks.PURPUR_BLOCK : grain < .15 ? Blocks.CRACKED_DEEPSLATE_TILES : Blocks.DEEPSLATE_TILES;
        });
    }

    BlockState ceiling(RuinNoise noise, int x, int y, int z) {
        double grain = noise.grain(x, y, z, 25);
        return of(switch (this) {
            case YETI -> grain < .3 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            case GLADIATOR -> Math.floorMod(x, 5) == 0 || Math.floorMod(z, 5) == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD : grain < .7 ? Blocks.MUD_BRICKS : Blocks.PACKED_MUD;
            case HERALD -> grain < .08 ? Blocks.CRYING_OBSIDIAN : grain < .3 ? Blocks.BLACKSTONE : Blocks.OBSIDIAN;
        });
    }

    /** What closes a room while its fight lasts. */
    BlockState bars() {
        return of(switch (this) {
            case YETI -> Blocks.LIGHT_BLUE_STAINED_GLASS;
            case GLADIATOR -> Blocks.WAXED_OXIDIZED_COPPER_GRATE;
            case HERALD -> Blocks.PURPLE_STAINED_GLASS;
        });
    }

    BlockState plug() {
        return of(switch (this) {
            case YETI -> Blocks.CRACKED_DEEPSLATE_BRICKS;
            case GLADIATOR -> Blocks.CRACKED_STONE_BRICKS;
            case HERALD -> Blocks.CRACKED_NETHER_BRICKS;
        });
    }

    BlockState pillar() {
        return of(switch (this) {
            case YETI -> Blocks.PACKED_ICE;
            case GLADIATOR -> Blocks.QUARTZ_PILLAR;
            case HERALD -> Blocks.OBSIDIAN;
        });
    }

    BlockState accent() {
        return of(switch (this) {
            case YETI -> Blocks.BLUE_ICE;
            case GLADIATOR -> Blocks.RED_TERRACOTTA;
            case HERALD -> Blocks.CRYING_OBSIDIAN;
        });
    }

    BlockState lantern() { return of(this == GLADIATOR ? Blocks.LANTERN : Blocks.SOUL_LANTERN); }

    BlockState lamp() {
        return of(switch (this) {
            case YETI -> Blocks.WAXED_OXIDIZED_COPPER_BULB;
            case GLADIATOR -> Blocks.WAXED_COPPER_BULB;
            case HERALD -> Blocks.WAXED_EXPOSED_COPPER_BULB;
        });
    }

    BlockState plate() {
        return of(switch (this) {
            case YETI -> Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE;
            case GLADIATOR -> Blocks.STONE_PRESSURE_PLATE;
            case HERALD -> Blocks.POLISHED_BLACKSTONE_PRESSURE_PLATE;
        });
    }

    ParticleOptions breath() {
        return switch (this) {
            case YETI -> ParticleTypes.SNOWFLAKE;
            case GLADIATOR -> ParticleTypes.FLAME;
            case HERALD -> ParticleTypes.REVERSE_PORTAL;
        };
    }

    /** The common fighters of its rooms, in the order in which they come. */
    List<EntityType<? extends Mob>> fighters() {
        return switch (this) {
            case YETI -> List.of(EntityType.STRAY, ArcaneEntities.GOBLIN, ArcaneEntities.GOBLIN, EntityType.STRAY);
            case GLADIATOR -> List.of(ArcaneEntities.SKELETON_GLADIATOR, EntityType.HUSK, ArcaneEntities.SKELETON_GLADIATOR, EntityType.SKELETON);
            case HERALD -> List.of(EntityType.WITHER_SKELETON, ArcaneEntities.CORRUPTED_MAGE, EntityType.WITHER_SKELETON, EntityType.WITHER_SKELETON);
        };
    }

    /** The one that keeps the third seal. */
    EntityType<? extends Mob> elite() {
        return switch (this) {
            case YETI -> ArcaneEntities.FROST_MAGE;
            case GLADIATOR -> ArcaneEntities.STEEL_MAGE;
            case HERALD -> ArcaneEntities.SHADOW_MAGE;
        };
    }

    /** Whose death ends the dungeon. */
    EntityType<?> bossType() {
        return switch (this) {
            case YETI -> ArcaneEntities.HORNED_YETI;
            case GLADIATOR -> ArcaneEntities.COLOSSUS;
            case HERALD -> ArcaneEntities.RUPTURE_HERALD;
        };
    }

    /** The horn wakes its door, and it sleeps again after each victory. */
    public boolean dormant() { return this == HERALD; }
}