package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.ArcaneClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class UtilityUseMixin {
    @Shadow private int rightClickDelay;

    @Inject(method="startUseItem",at=@At("HEAD"),cancellable=true)
    private void arcane$useBook(CallbackInfo ci) {
        if (ArcaneClient.useUtility((Minecraft)(Object)this)) {
            rightClickDelay=4; // Preserve vanilla use cadence when bypassing startUseItem.
            ci.cancel();
        }
    }
}
