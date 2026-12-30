package com.arcanegrimoires.mob;

import com.arcanegrimoires.ArcaneGrimoires;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;

/** What the horned yeti leaves behind, and what it is made into. */
final class YetiLoot {
    private YetiLoot() {}

    static void register() {
        Item hide = item("yeti_hide", new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
        Item horn = item("runic_horn", new Item(new Item.Properties().rarity(Rarity.RARE).fireResistant()));
        var id = ArcaneGrimoires.id("yeti_hide");
        var pelt = Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, id,
                new ArmorMaterial(Map.of(ArmorItem.Type.CHESTPLATE, 8), 15, SoundEvents.ARMOR_EQUIP_LEATHER,
                        () -> Ingredient.of(hide), List.of(new ArmorMaterial.Layer(id)), 2, .2F));
        Item mantle = item("yeti_mantle", new YetiMantle(pelt));
        Item breaker = item("glacier_breaker", new GlacierBreaker());
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> {
            entries.accept(hide);
            entries.accept(horn);
        });
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> {
            entries.accept(breaker);
            entries.accept(mantle);
        });
    }

    private static Item item(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(name), item);
    }
}
