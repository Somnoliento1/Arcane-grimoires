package com.arcanegrimoires.metallurgy;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.util.Map;

public final class InfusionRecipe extends ShapedRecipe {
    private final ItemStack piece;
    private static final MapCodec<InfusionRecipe> CODEC = ItemStack.CODEC.fieldOf("armor")
            .xmap(InfusionRecipe::new, r -> r.piece);
    public static final RecipeSerializer<InfusionRecipe> SERIALIZER = new RecipeSerializer<>() {
        public MapCodec<InfusionRecipe> codec() { return CODEC; }
        public StreamCodec<RegistryFriendlyByteBuf, InfusionRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
    };

    private InfusionRecipe(ItemStack piece) {
        super("", CraftingBookCategory.EQUIPMENT, ShapedRecipePattern.of(Map.of(
                'G', Ingredient.of(Draconic.stone()), 'D', Ingredient.of(Draconic.INGOT),
                'A', Ingredient.of(piece)), "GGG", "DAD", " D "), infuse(piece));
        this.piece = piece;
    }

    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER; }
    @Override public boolean matches(CraftingInput in, Level level) {
        return super.matches(in, level) && !WyvernArmor.infused(in.getItem(4));
    }
    @Override public ItemStack assemble(CraftingInput in, HolderLookup.Provider lookup) {
        return infuse(in.getItem(4));
    }

    static ItemStack infuse(ItemStack source) {
        if (!(source.getItem() instanceof WyvernArmor armor)) throw new IllegalArgumentException("Expected Wyvern armor");
        var result = temper(source, armor);
        result.set(Draconic.INFUSED, true);
        return result;
    }

    static ItemStack temper(ItemStack source, net.minecraft.world.item.ArmorItem armor) {
        int defense = switch (armor.getEquipmentSlot()) {
            case HEAD -> 5;
            case CHEST -> 12;
            case LEGS -> 8;
            case FEET -> 4;
            default -> throw new IllegalArgumentException("Invalid armor slot");
        };
        var result = source.copyWithCount(1);
        var base = armor.getDefaultAttributeModifiers();
        var mods = source.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, base);
        if (mods.modifiers().isEmpty()) mods = base;
        for (var entry : base.modifiers()) {
            double value = entry.attribute().equals(Attributes.ARMOR) ? defense
                    : entry.attribute().equals(Attributes.ARMOR_TOUGHNESS) ? 5 : .15;
            mods = mods.withModifierAdded(entry.attribute(),
                    new AttributeModifier(entry.modifier().id(), value, AttributeModifier.Operation.ADD_VALUE), entry.slot());
        }
        result.set(DataComponents.ATTRIBUTE_MODIFIERS, mods);
        return result;
    }
}
