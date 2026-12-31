package com.arcanegrimoires.mixin;

import com.arcanegrimoires.secret.Secrets;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.sugar.Local;

/** The relics of the ninth techniques only take shape for whoever has read their page. The inventory grid uses this too. */
@Mixin(CraftingMenu.class)
abstract class SealedCraftingMixin {
    @WrapOperation(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/ResultContainer;setItem(ILnet/minecraft/world/item/ItemStack;)V"))
    private static void arcane$seal(ResultContainer result, int slot, ItemStack crafted, Operation<Void> set, @Local(argsOnly = true) Player player) {
        set.call(result, slot, Secrets.craftable(player, crafted) ? crafted : ItemStack.EMPTY);
    }
}
