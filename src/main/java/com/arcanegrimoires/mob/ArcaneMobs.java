package com.arcanegrimoires.mob;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

public final class ArcaneMobs {
    private ArcaneMobs() {}

    public static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.SKELETON_GLADIATOR, SkeletonGladiatorEntity.createAttributes());
        Item egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("skeleton_gladiator_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.SKELETON_GLADIATOR, 0xCDBB92, 0xA11F25, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(egg));

        FabricDefaultAttributeRegistry.register(ArcaneEntities.GNOME_ENGINEER, GnomeEngineerEntity.createAttributes());
        Item gnomeEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("gnome_engineer_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.GNOME_ENGINEER, 0x217680, 0xD86F28, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(gnomeEgg));

        FabricDefaultAttributeRegistry.register(ArcaneEntities.HORNED_YETI, HornedYetiEntity.createAttributes());
        Item yetiEgg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("horned_yeti_spawn_egg"),
                new SpawnEggItem(ArcaneEntities.HORNED_YETI, 0xDCECF8, 0x1C2030, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(yetiEgg));
        YetiLoot.register();
    }
}
