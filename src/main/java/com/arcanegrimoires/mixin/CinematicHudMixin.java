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
    @Inject(method = {"renderHotbarAndDecorations", "renderExperienceLevel", "renderCrosshair"}, at = @At("HEAD"), cancellable = true)
    private void arcane$cinematic(GuiGraphics graphics, DeltaTracker timer, CallbackInfo ci) {
        if (ColossusCinematic.active() || SaberCinematic.active()) ci.cancel();
    }
}
