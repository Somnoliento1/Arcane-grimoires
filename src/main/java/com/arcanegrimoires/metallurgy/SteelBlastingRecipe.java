package com.arcanegrimoires.metallurgy;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

public record SteelBlastingRecipe(Ingredient iron, Ingredient coke, ItemStack result, int cookingTime)
        implements Recipe<SteelBlastingRecipe.Input> {
    public record Input(ItemStack iron, ItemStack coke) implements RecipeInput {
        public int size() { return 2; }
        public ItemStack getItem(int index) {
            return switch (index) {
                case 0 -> iron;
                case 1 -> coke;
                default -> throw new IndexOutOfBoundsException(index);
            };
        }
    }

    public static final RecipeType<SteelBlastingRecipe> TYPE = new RecipeType<>() {
        @Override public String toString() { return "arcane_grimoires:steel_blasting"; }
    };
    private static final MapCodec<SteelBlastingRecipe> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("iron").forGetter(SteelBlastingRecipe::iron),
            Ingredient.CODEC_NONEMPTY.fieldOf("coke").forGetter(SteelBlastingRecipe::coke),
            ItemStack.CODEC.fieldOf("result").forGetter(SteelBlastingRecipe::result),
            ExtraCodecs.POSITIVE_INT.fieldOf("cookingtime").forGetter(SteelBlastingRecipe::cookingTime)
    ).apply(b, SteelBlastingRecipe::new));

    public static final RecipeSerializer<SteelBlastingRecipe> SERIALIZER = new RecipeSerializer<>() {
        public MapCodec<SteelBlastingRecipe> codec() { return CODEC; }
        public StreamCodec<RegistryFriendlyByteBuf, SteelBlastingRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());
        }
    };

    @Override public boolean matches(Input input, Level world) {
        return iron.test(input.iron()) && coke.test(input.coke());
    }
    @Override public NonNullList<Ingredient> getIngredients() { return NonNullList.of(Ingredient.EMPTY, iron, coke); }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }
    @Override public ItemStack assemble(Input input, HolderLookup.Provider registries) { return result.copy(); }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return result; }
    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER; }
    @Override public RecipeType<?> getType() { return TYPE; }
    @Override public boolean isSpecial() { return true; }
}
