package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.BookUtility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.core.BlockPos;

@Mixin(FishingHook.class)
abstract class UtilityFishingMixin {
    @Shadow private int timeUntilLured;
    @Unique private int arcane$previousWait;

    @Inject(method="catchingFish",at=@At("HEAD"))
    private void arcane$beforeWait(BlockPos pos, CallbackInfo ci) {
        arcane$previousWait=timeUntilLured;
    }

    @Inject(method="catchingFish",at=@At("RETURN"))
    private void arcane$shortenWait(BlockPos pos, CallbackInfo ci) {
        // Only halve a newly rolled wait, after Lure. Leave nibble and reel-in timing alone.
        if (arcane$previousWait<=0 && timeUntilLured>1 &&
                BookUtility.active(((FishingHook)(Object)this).getOwner(),"abyssal_tides"))
            timeUntilLured=(timeUntilLured+1)/2;
    }
}
