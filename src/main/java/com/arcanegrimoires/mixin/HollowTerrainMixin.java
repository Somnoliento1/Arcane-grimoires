package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.Hollow;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderChunkRegion.class)
abstract class HollowTerrainMixin implements BlockAndTintGetter {
    @Inject(method = "getBlockState", at = @At("HEAD"), cancellable = true)
    private void arcane$tornOut(BlockPos pos, CallbackInfoReturnable<BlockState> result) {
        if (Hollow.missing(pos.getX(), pos.getY(), pos.getZ())) { result.setReturnValue(Blocks.AIR.defaultBlockState()); }
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos pos) {
        int light = Hollow.light(this, layer, pos);
        return light >= 0 ? light : getLightEngine().getLayerListener(layer).getLightValue(pos);
    }
}
