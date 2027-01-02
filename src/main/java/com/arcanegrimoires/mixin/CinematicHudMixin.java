package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.ColossusCinematic;
import com.arcanegrimoires.client.SaberCinematic;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves only the titles on screen during the scenes of the colossus and of Saber. */
@Mixin(Gui.class)
abstract class CinematicHudMixin {
    @org.spongepowered.asm.mixin.Shadow private void renderTitle(GuiGraphics graphics, DeltaTracker timer) { throw new AssertionError(); }

    @Inject(method="setSubtitle",at=@At("TAIL"))
    private void arcane$voice(net.minecraft.network.chat.Component message,CallbackInfo ci){
        com.arcanegrimoires.client.MalakorVoice.say(message);
    }

    @Inject(method="render", at=@At("HEAD"), cancellable=true)
    private void arcane$reliquary(GuiGraphics graphics, DeltaTracker timer, CallbackInfo ci) {
        if(com.arcanegrimoires.client.MalakorRenderer.silentShot()) {
            if(com.arcanegrimoires.client.MalakorRenderer.defeatShot()) renderTitle(graphics,timer);
            ci.cancel(); return;
        }
        if(com.arcanegrimoires.client.MalakorRenderer.inIntro()) {
            renderTitle(graphics,timer);
            com.arcanegrimoires.client.MalakorRenderer.fade(graphics,timer.getGameTimeDeltaPartialTick(true));
            ci.cancel();
        }
    }
    @Inject(method="render",at=@At("TAIL"))
    private void arcane$fadeBack(GuiGraphics graphics, DeltaTracker timer, CallbackInfo ci) {
        com.arcanegrimoires.client.MalakorRenderer.fadeBack(graphics);
    }
    @Inject(method = {"renderHotbarAndDecorations", "renderExperienceLevel", "renderCrosshair"}, at = @At("HEAD"), cancellable = true)
    private void arcane$cinematic(GuiGraphics graphics, DeltaTracker timer, CallbackInfo ci) {
        if (ColossusCinematic.active() || SaberCinematic.active() || com.arcanegrimoires.client.vfx.ScribeClashView.filming()) ci.cancel();
    }
    /** What she says stays in the chat, and is read once the keys are no longer there. */
    @Inject(method = {"renderChat", "renderEffects"}, at = @At("HEAD"), cancellable = true)
    private void arcane$clash(GuiGraphics graphics, DeltaTracker timer, CallbackInfo ci) {
        if (com.arcanegrimoires.client.vfx.ScribeClashView.filming()) ci.cancel();
    }
}
