package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.BookUtility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
abstract class UtilityAnvilMixin extends ItemCombinerMenu {
    @Shadow @Final private DataSlot cost;
    protected UtilityAnvilMixin(MenuType<?> type,int id,Inventory inv,ContainerLevelAccess access) {
        super(type,id,inv,access);
    }

    // Apply after the vanilla rename cap and before both the level limit and menu sync.
    @Inject(method="createResult",at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/DataSlot;get()I",ordinal=1))
    private void arcane$forge(CallbackInfo ci) {
        if (cost.get()>0 && BookUtility.active(player,"phantom_steel"))
            cost.set(Math.max(1,Math.round(cost.get()*.7F)));
    }
}
