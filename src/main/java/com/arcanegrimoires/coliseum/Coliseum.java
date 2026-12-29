package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** The ruined coliseum's altar and prize. */
public final class Coliseum {
    private static final ResourceLocation ID = ArcaneGrimoires.id("coliseum_altar");
    /** Unbreakable: a spell must not end the trial by erasing its altar. */
    public static final ColiseumAltarBlock ALTAR = Registry.register(BuiltInRegistries.BLOCK, ID,
            new ColiseumAltarBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(-1, 3_600_000).noLootTable()
                    .sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 10 : 0)));
    public static final BlockEntityType<ColiseumAltarEntity> ALTAR_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID,
            FabricBlockEntityTypeBuilder.create(ColiseumAltarEntity::new, ALTAR).build());

    private Coliseum() {}

    public static void register() {
        Item altar = Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(ALTAR, new Item.Properties().rarity(Rarity.EPIC)));
        Item net = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("gladiator_net"), new GladiatorNetItem());
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(entries -> entries.accept(altar));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(entries -> entries.accept(net));
    }
}
