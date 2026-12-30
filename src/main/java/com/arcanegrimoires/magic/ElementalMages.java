package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.MageCue;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

/** The corrupted mages of the other grimoires: where they live and how they are asked for. */
public final class ElementalMages {
    private static final int WEIGHT = 6;

    private ElementalMages() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(MageCue.ID, MageCue.CODEC);
        add(ArcaneEntities.ASH_MAGE, "ash_mage", AshMageEntity.createAttributes(), 0x2B2321, 0xFF7414, ElementalMageEntity::spawnAtNight);
        add(ArcaneEntities.STONE_MAGE, "stone_mage", StoneMageEntity.createAttributes(), 0x69635A, 0xE8A83C, ElementalMageEntity::spawnAtNight);
        add(ArcaneEntities.THUNDER_MAGE, "thunder_mage", ThunderMageEntity.createAttributes(), 0x2A121A, 0xFF2A40, ThunderMageEntity::spawnWithStorm);
        add(ArcaneEntities.GALE_MAGE, "gale_mage", GaleMageEntity.createAttributes(), 0x5E8C80, 0xF2FFF8, ElementalMageEntity::spawnAtNight);
        add(ArcaneEntities.THORN_MAGE, "thorn_mage", ThornMageEntity.createAttributes(), 0x3B2A1E, 0x7FB342, ElementalMageEntity::spawnAtNight);
        add(ArcaneEntities.FROST_MAGE, "frost_mage", FrostMageEntity.createAttributes(), 0x2B3E66, 0xCDEBFF, ElementalMageEntity::spawnAtNight);
        add(ArcaneEntities.SHADOW_MAGE, "shadow_mage", ShadowMageEntity.createAttributes(), 0x15101F, 0xA45CF0, ElementalMageEntity::spawnAtNight);
        add(ArcaneEntities.STEEL_MAGE, "steel_mage", SteelMageEntity.createAttributes(), 0xD5DCEB, 0x39456B, ElementalMageEntity::spawnAtNight);
        // Only during a thunderstorm: spawnWithStorm turns him away the rest of the time.
        BiomeModifications.addSpawn(BiomeSelectors.tag(ElementalMageEntity.biomes("corrupted_mage")), MobCategory.MONSTER, ArcaneEntities.THUNDER_MAGE, WEIGHT, 1, 1);
    }

    private static <T extends ElementalMageEntity> void add(EntityType<T> type, String name, AttributeSupplier.Builder attributes, int robe, int light,
                                                            SpawnPlacements.SpawnPredicate<T> rule) {
        FabricDefaultAttributeRegistry.register(type, attributes);
        var egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(name + "_spawn_egg"), new SpawnEggItem(type, robe, light, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(egg));
        SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, rule);
        BiomeModifications.addSpawn(BiomeSelectors.tag(ElementalMageEntity.biomes(name)), MobCategory.MONSTER, type, WEIGHT, 1, 1);
    }
}
