package com.arcanegrimoires.metallurgy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

public final class TemperingChecks {
    public static void verify() {
        // Bootstrap has vanilla registries only. Netherite supplies the same three modifier keys.
        double defense = 0, toughness = 0, knockback = 0;
        for (var item : java.util.List.of(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE,
                Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS)) {
            var source = item.getDefaultInstance();
            source.setDamageValue(57);
            source.set(DataComponents.CUSTOM_NAME, Component.literal("Centinela"));
            source.set(DataComponents.LORE, new ItemLore(java.util.List.of(Component.literal("Wyvern"))));
            var out = InfusionRecipe.temper(source, (ArmorItem)item);
            if (out == source || out.getItem() != item || out.getDamageValue() != 57
                    || !out.getHoverName().equals(source.getHoverName())
                    || !out.get(DataComponents.LORE).equals(source.get(DataComponents.LORE)))
                throw new AssertionError("Lost armor data");
            var modifiers = out.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers();
            if (modifiers.size() != 3) throw new AssertionError("Duplicate modifiers");
            for (var entry : modifiers) {
                if (entry.attribute().equals(Attributes.ARMOR)) {
                    int expected = item == Items.NETHERITE_HELMET ? 5 : item == Items.NETHERITE_CHESTPLATE ? 12
                            : item == Items.NETHERITE_LEGGINGS ? 8 : 4;
                    if (entry.modifier().amount() != expected) throw new AssertionError("Wrong defense for " + item);
                    defense += entry.modifier().amount();
                }
                if (entry.attribute().equals(Attributes.ARMOR_TOUGHNESS)) toughness += entry.modifier().amount();
                if (entry.attribute().equals(Attributes.KNOCKBACK_RESISTANCE)) knockback += entry.modifier().amount();
            }
        }
        if (defense != 29 || toughness != 20 || Math.abs(knockback - .60) > .00001)
            throw new AssertionError("Unexpected set totals: " + defense + "/" + toughness + "/" + knockback);
    }
}
