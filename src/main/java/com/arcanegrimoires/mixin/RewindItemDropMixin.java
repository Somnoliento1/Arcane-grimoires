package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemEntity.class)
abstract class RewindItemDropMixin {
    @Inject(method = "isMergable", at = @At("HEAD"), cancellable = true)
    private void arcane$keepRewindDropSeparate(CallbackInfoReturnable<Boolean> callback) {
        if (SpellEffects.isRewindDrop((ItemEntity) (Object) this)) { callback.setReturnValue(false); }
    }

    @WrapOperation(method = "playerTouch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean arcane$trackPickup(Inventory inventory, ItemStack stack, Operation<Boolean> add) {
        int originalCount = stack.getCount();
        boolean pickedUp = add.call(inventory, stack);
        if (stack.getCount() < originalCount) {
            SpellEffects.rewindDropPickedUp((ItemEntity) (Object) this, inventory.player, originalCount);
        }
        return pickedUp;
    }
}
