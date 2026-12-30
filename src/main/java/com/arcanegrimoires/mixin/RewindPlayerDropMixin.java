package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.SpellEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class RewindPlayerDropMixin {
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("RETURN"))
    private void arcane$trackDrop(ItemStack stack, boolean scattered, boolean trace,
            CallbackInfoReturnable<ItemEntity> callback) {
        com.arcanegrimoires.magic.MalakorDomain.deathDrop((ServerPlayer)(Object)this,callback.getReturnValue());
        if(callback.getReturnValue()!=null && callback.getReturnValue().isRemoved()) return;
        SpellEffects.recordRewindDrop((ServerPlayer) (Object) this, callback.getReturnValue());
    }
}
