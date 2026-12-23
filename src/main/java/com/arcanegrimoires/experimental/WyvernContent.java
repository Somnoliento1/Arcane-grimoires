package com.arcanegrimoires.experimental;

import com.arcanegrimoires.ArcaneGrimoires;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;

/** Natural spawns use a pack-level check rather than individual biome spawn attempts. */
public final class WyvernContent {
    public static final EntityType<WyvernEntity> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("wyvern"),
            EntityType.Builder.of(WyvernEntity::new, MobCategory.MONSTER)
                    .sized(2.65F, 3.70F).clientTrackingRange(12).updateInterval(2)
                    .build(ArcaneGrimoires.ID + ":wyvern"));

    public static final EntityType<WyvernEgg> EGG = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            ArcaneGrimoires.id("wyvern_egg"), EntityType.Builder.of(WyvernEgg::new, MobCategory.MISC)
                    .sized(.8F, 1F).fireImmune().clientTrackingRange(8).updateInterval(3)
                    .build(ArcaneGrimoires.ID + ":wyvern_egg"));
    static final java.util.Map<WyvernVariant, Item> EGGS = new java.util.EnumMap<>(WyvernVariant.class);

    public static final SoundEvent ROAR = sound("roar");
    public static final SoundEvent GROWL = sound("growl");
    public static final SoundEvent HURT = sound("hurt");
    public static final SoundEvent DEATH = sound("death");
    public static final SoundEvent FLAP = sound("wing_flap");
    public static final SoundEvent BITE = sound("bite");
    public static final SoundEvent BREATH = sound("storm_breath");
    public static final SoundEvent LAND = sound("land");
    public static final SoundEvent TAIL = sound("tail_swipe");

    private WyvernContent() {}

    private static SoundEvent sound(String cue) {
        var id = ArcaneGrimoires.id("wyvern." + cue);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static void register() {
        var scale = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("wyvern_scale"),
                new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
        com.arcanegrimoires.metallurgy.WyvernArmor.register();
        var mediumStone = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("medium_magic_stone"),
                new Item(new Item.Properties().rarity(Rarity.RARE)));
        var highStone = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("high_magic_stone"),
                new Item(new Item.Properties().rarity(Rarity.EPIC)));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.INGREDIENTS).register(entries -> {
            entries.accept(scale);
            entries.accept(mediumStone);
            entries.accept(highStone);
        });
        WyvernNestStructure.register();
        WyvernFlocks.registerNests();
        ServerTickEvents.END_WORLD_TICK.register(WyvernFlocks::tick);
        FabricDefaultAttributeRegistry.register(TYPE, WyvernEntity.createAttributes());
        for (WyvernVariant variant : WyvernVariant.values()) {
            var shell = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("wyvern_egg_" + variant.id),
                    new WyvernEgg.Shell(variant));
            EGGS.put(variant, shell);
        }
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.NATURAL_BLOCKS)
                .register(entries -> EGGS.values().forEach(item -> entries.accept(item)));
        var egg = Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id("wyvern_spawn_egg"),
                new SpawnEggItem(TYPE, 0x2C425C, 0x42C5BD, new Item.Properties()));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> entries.accept(egg));
    }
}
