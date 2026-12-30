package com.arcanegrimoires.mixin;

import com.arcanegrimoires.client.vfx.Hollow;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sodium builds the terrain from its own copy of the world. Without Sodium this does nothing; the names are the ones in the game and in development. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
abstract class HollowSodiumMixin {
    @Inject(method = {"getBlockState(III)Lnet/minecraft/class_2680;", "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;"},
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void arcane$tornOut(int x, int y, int z, CallbackInfoReturnable<BlockState> result) {
        if (Hollow.missing(x, y, z)) { result.setReturnValue(Blocks.AIR.defaultBlockState()); }
    }

    @Inject(method = {"method_8314", "getBrightness"}, at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void arcane$fromTheMouth(LightLayer layer, BlockPos pos, CallbackInfoReturnable<Integer> result) {
        int light = Hollow.light((BlockAndTintGetter) this, layer, pos);
        if (light >= 0) { result.setReturnValue(light); }
    }
}
