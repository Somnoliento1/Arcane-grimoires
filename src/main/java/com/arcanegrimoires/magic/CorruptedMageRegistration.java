package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

public final class CorruptedMageRegistration {
    private CorruptedMageRegistration() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.CORRUPTED_MAGE,CorruptedMageEntity.createAttributes());
        var egg=Registry.register(BuiltInRegistries.ITEM,ArcaneGrimoires.id("corrupted_mage_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.CORRUPTED_MAGE,0x273153,0x23BCD5,new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries->entries.accept(egg));
        SpawnPlacements.register(ArcaneEntities.CORRUPTED_MAGE,SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,CorruptedMageEntity::spawnAtNight);
        BiomeModifications.addSpawn(BiomeSelectors.tag(TagKey.create(Registries.BIOME,ArcaneGrimoires.id("has_corrupted_mage"))),
                MobCategory.MONSTER,ArcaneEntities.CORRUPTED_MAGE,6,1,1);
    }
}
