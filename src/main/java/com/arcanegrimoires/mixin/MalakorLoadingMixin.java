package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.MalakorRenderer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ReceivingLevelScreen.class)
abstract class MalakorLoadingMixin {
    // Replace only the drawing. Vanilla still checks chunk readiness and closes the screen.
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void arcane$voidTransition(GuiGraphics graphics,int x,int y,float partial,CallbackInfo ci) {
        if(MalakorRenderer.loadingVoid(graphics)) ci.cancel();
    }
}
