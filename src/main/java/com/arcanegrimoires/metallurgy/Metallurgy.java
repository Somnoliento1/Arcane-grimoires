package com.arcanegrimoires.metallurgy;

import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

import java.util.List;
import java.util.Map;

public final class Metallurgy {
    private Metallurgy() {}

    private static Item material(String name) {
        return Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(name), new Item(new Item.Properties()));
    }

    public static final Item COKE = material("coal_coke");
    public static final Item STEEL = material("steel_ingot");
    public static final Item STRIP = material("steel_strip");
    public static final Item WAXED = material("waxed_leather");

    private static final ResourceLocation ID = ArcaneGrimoires.id("industrial_blast_furnace");
    public static final IndustrialFurnaceBlock BLOCK = Registry.register(BuiltInRegistries.BLOCK, ID,
            new IndustrialFurnaceBlock(BlockBehaviour.Properties.of().strength(3.5F).requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0)));
    public static final BlockEntityType<IndustrialFurnaceEntity> ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(IndustrialFurnaceEntity::new, BLOCK).build());
    public static final MenuType<IndustrialFurnaceMenu> MENU = Registry.register(BuiltInRegistries.MENU, ID,
            new MenuType<>(IndustrialFurnaceMenu::new, FeatureFlags.VANILLA_SET));

    private static Item armor(Holder<ArmorMaterial> material, ArmorItem.Type type) {
        return Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("waxed_" + type.getName()),
                new ArmorItem(material, type, new Item.Properties().durability(type.getDurability(10))));
    }

    public static final List<Item> ARMOR = registerArmor();

    public static void register() {
        Draconic.register();
        FuelRegistry.INSTANCE.add(COKE, 3200);
        var recipe = ArcaneGrimoires.id("steel_blasting");
        Registry.register(BuiltInRegistries.RECIPE_TYPE, recipe, SteelBlastingRecipe.TYPE);
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, recipe, SteelBlastingRecipe.SERIALIZER);
        var blockItem = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(BLOCK, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> ARMOR.forEach(i -> entries.accept(i)));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> entries.accept(blockItem));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> {
            for (var item : List.of(COKE, STEEL, STRIP, WAXED)) entries.accept(item);
        });
    }

    private static List<Item> registerArmor() {
        var leather = ArcaneGrimoires.id("waxed_leather");
        Holder<ArmorMaterial> waxed = Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL,
                ArcaneGrimoires.id("waxed_leather"), new ArmorMaterial(Map.of(
                ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 4,
                ArmorItem.Type.LEGGINGS, 3, ArmorItem.Type.BOOTS, 1),
                12, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(WAXED),
                List.of(new ArmorMaterial.Layer(leather)), 0F, 0F));
        return List.of(armor(waxed, ArmorItem.Type.HELMET), armor(waxed, ArmorItem.Type.CHESTPLATE),
                armor(waxed, ArmorItem.Type.LEGGINGS), armor(waxed, ArmorItem.Type.BOOTS));
    }
}
