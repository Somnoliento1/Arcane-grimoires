package com.arcanegrimoires.mob;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

public final class ArcaneMobs {
    private ArcaneMobs() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.SKELETON_GLADIATOR, SkeletonGladiatorEntity.createAttributes());
        Item egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("skeleton_gladiator_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.SKELETON_GLADIATOR, 0xCDBB92, 0xA11F25, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(egg));

        FabricDefaultAttributeRegistry.register(ArcaneEntities.GLADIATOR_CHAMPION, GladiatorChampionEntity.createAttributes());
        Item championEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("gladiator_champion_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.GLADIATOR_CHAMPION, 0xD9A83A, 0x4A2466, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(championEgg));

        FabricDefaultAttributeRegistry.register(ArcaneEntities.COLOSSUS, com.arcanegrimoires.coliseum.ColossusEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ArcaneEntities.COLOSSUS_PART, net.minecraft.world.entity.LivingEntity.createLivingAttributes()
                .add(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE, 1));
        Item colossusEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("colossus_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.COLOSSUS, 0xE3D3A4, 0xFF7A1C, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(colossusEgg));

        FabricDefaultAttributeRegistry.register(ArcaneEntities.GNOME_ENGINEER, GnomeEngineerEntity.createAttributes());
        Item gnomeEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("gnome_engineer_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.GNOME_ENGINEER, 0x217680, 0xD86F28, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(gnomeEgg));

        FabricDefaultAttributeRegistry.register(ArcaneEntities.HORNED_YETI, HornedYetiEntity.createAttributes());
        Item yetiEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("horned_yeti_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.HORNED_YETI, 0xDCECF8, 0x1C2030, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(yetiEgg));
        YetiLoot.register();

        FabricDefaultAttributeRegistry.register(ArcaneEntities.GRIMOIRE_MIMIC, GrimoireMimicEntity.createAttributes());
        Item mimicEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("grimoire_mimic_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.GRIMOIRE_MIMIC, 0x2B1B3A, 0xC23A68, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(mimicEgg));
        SpawnPlacements.register(ArcaneEntities.GRIMOIRE_MIMIC, SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, GrimoireMimicEntity::canSpawn);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld().and(biome -> !biome.getBiome().getMobSettings()
                .getMobs(MobCategory.MONSTER).isEmpty()), MobCategory.MONSTER, ArcaneEntities.GRIMOIRE_MIMIC, 5, 1, 1);
        MimicLibraries.register();
    }
}
