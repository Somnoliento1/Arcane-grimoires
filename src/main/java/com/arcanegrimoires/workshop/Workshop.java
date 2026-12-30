package com.arcanegrimoires.workshop;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.Progression;
import com.mojang.serialization.Codec;
import java.util.List;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

/** The four artifacts that the gnome engineer builds. */
public final class Workshop {
    static final DataComponentType<Integer> STORED_MANA = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, ArcaneGrimoires.id("stored_mana"),
            DataComponentType.<Integer>builder().persistent(Codec.intRange(0, Progression.MAX_MANA)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final Item GRENADE = item("gear_grenade", new GearGrenadeItem());
    public static final Item GRAPPLE = item("steam_grapple", new SteamGrappleItem());
    public static final Item TURRET = item("pocket_turret", new PocketTurretItem());
    public static final Item CONDENSER = item("mana_condenser", new ManaCondenserItem());

    private Workshop() {}

    private static Item item(String name, Item item) { return Registry.register(BuiltInRegistries.ITEM, ArcaneGrimoires.id(name), item); }

    public static void register() {
        FabricDefaultAttributeRegistry.register(ArcaneEntities.POCKET_TURRET, PocketTurretEntity.createAttributes());
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries ->
                List.of(GRENADE, GRAPPLE, TURRET, CONDENSER).forEach(entries::accept));
    }
}
