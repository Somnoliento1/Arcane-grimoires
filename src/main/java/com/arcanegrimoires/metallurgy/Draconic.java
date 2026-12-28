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

public final class Draconic {
    private static final ResourceLocation ID = ArcaneGrimoires.id("draconic_crucible");
    public static final Item INGOT = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("draconic_steel_ingot"),
            new Item(new Item.Properties().rarity(Rarity.EPIC)));
    public static final CrucibleBlock BLOCK = Registry.register(BuiltInRegistries.BLOCK, ID,
            new CrucibleBlock(BlockBehaviour.Properties.of().strength(5, 1200).requiresCorrectToolForDrops()
                    .noOcclusion().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 10 : 0)));
    public static final BlockEntityType<CrucibleEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID,
            FabricBlockEntityTypeBuilder.create(CrucibleEntity::new, BLOCK).build());
    public static final MenuType<CrucibleMenu> MENU = Registry.register(BuiltInRegistries.MENU, ID,
            new MenuType<>(CrucibleMenu::new, FeatureFlags.VANILLA_SET));
    public static final net.minecraft.core.component.DataComponentType<Boolean> INFUSED = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE, ArcaneGrimoires.id("dragon_infused"),
            net.minecraft.core.component.DataComponentType.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL).build());

    public static Item stone() { return BuiltInRegistries.ITEM.get(ArcaneGrimoires.id("high_magic_stone")); }

    static void register() {
        var blockItem = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(BLOCK, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(e -> e.accept(blockItem));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(e -> e.accept(INGOT));
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, ArcaneGrimoires.id("dragon_infusion"), InfusionRecipe.SERIALIZER);
    }
}
