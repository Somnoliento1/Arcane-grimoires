package com.arcanegrimoires.mixin;

import com.arcanegrimoires.secret.Secrets;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.Optional;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CrafterBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A crafter block has read no page. */
@Mixin(CrafterBlock.class)
abstract class SealedCrafterMixin {
    @ModifyReturnValue(method = "getPotentialResults", at = @At("RETURN"))
    private static Optional<RecipeHolder<CraftingRecipe>> arcane$seal(Optional<RecipeHolder<CraftingRecipe>> found, Level level, CraftingInput input) {
        return found.filter(recipe -> Secrets.automatic(recipe.value().getResultItem(level.registryAccess())));
    }
}
