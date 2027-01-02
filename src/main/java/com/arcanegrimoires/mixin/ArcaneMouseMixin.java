package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.ArcaneClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class ArcaneMouseMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method="turnPlayer",at=@At("HEAD"),cancellable=true)
    private void arcane$lockIntro(double delta, CallbackInfo ci) {
        if(com.arcanegrimoires.client.MalakorRenderer.inIntro() || com.arcanegrimoires.client.vfx.ScribeClashView.held(minecraft.player)) ci.cancel();
    }

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void arcane$prioritizeCombat(long window, int button, int action, int modifiers, CallbackInfo ci) {
        if (window == minecraft.getWindow().getWindow() && ArcaneClient.tryCombatBinding(minecraft, button, 0, action, true)) {
            ci.cancel();
        }
    }
}
