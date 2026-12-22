package com.arcanegrimoires.mixin;
import com.arcanegrimoires.magic.MagicRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(FlowingFluid.class)
public abstract class SurfTrailMixin {
    @Inject(method="tick",at=@At("HEAD"),cancellable=true)
    private void arcaneSurfTrail(Level world, BlockPos pos, FluidState state, CallbackInfo ci) {
        if (world instanceof ServerLevel server && MagicRuntime.isSurfTrail(server,pos)) ci.cancel();
    }
}
