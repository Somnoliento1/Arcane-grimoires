package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.ThornBeast;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class ThornBeastDimensionsMixin {
    @Inject(method = "getDefaultDimensions", at = @At("RETURN"), cancellable = true)
    private void arcane$sizeBeast(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        Player player = (Player) (Object) this;
        float growth = ThornBeast.growth(player);
        if (growth == 0) return;
        var dimensions = cir.getReturnValue().scale(ThornBeast.widthCorrection(player), 1);
        float eyeDrop = ThornBeast.HEAD_DROP * growth / player.getScale();
        cir.setReturnValue(dimensions.withEyeHeight(dimensions.eyeHeight() - eyeDrop));
    }
}
