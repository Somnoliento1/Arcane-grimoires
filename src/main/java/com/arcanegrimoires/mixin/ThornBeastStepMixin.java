package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.ThornBeast;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class ThornBeastStepMixin {
    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void arcane$woodenFootfall(BlockPos pos, BlockState state, CallbackInfo ci) {
        var player = (Player) (Object) this;
        if (!ThornBeast.active(player) || player.isInWater()) return;
        float variation = player.getRandom().nextFloat() * .12F;
        player.playSound(SoundEvents.WOOD_STEP, .40F, .60F + variation);
        player.playSound(SoundEvents.WARDEN_STEP, player.isSprinting() ? .32F : .23F, .75F + variation);
        ci.cancel();
    }
}
