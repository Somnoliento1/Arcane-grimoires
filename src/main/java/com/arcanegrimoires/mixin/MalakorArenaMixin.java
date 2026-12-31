package com.arcanegrimoires.mixin;

import com.arcanegrimoires.dungeon.Dungeons;
import com.arcanegrimoires.magic.MalakorDomain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Level.class)
abstract class MalakorArenaMixin {
    @Inject(method="destroyBlock",at=@At("HEAD"),cancellable=true)
    private void arcane$preventDrops(BlockPos pos,boolean drops,Entity actor,int depth,CallbackInfoReturnable<Boolean> ci){
        var level=(Level)(Object)this;
        if(MalakorDomain.protectedBlock(level,pos) || Dungeons.protectedBlock(level,pos)) ci.setReturnValue(false);
    }
}

@Mixin(LevelChunk.class)
abstract class MalakorChunkMixin {
    @Shadow @Final private Level level;

    // Includes Level.setBlock, removeBlock and spells that write directly to a chunk.
    @Inject(method="setBlockState",at=@At("HEAD"),cancellable=true)
    private void arcane$preserveShell(BlockPos pos,BlockState state,boolean moving,CallbackInfoReturnable<BlockState> ci){
        if(MalakorDomain.protectedBlock(level,pos) || Dungeons.inside(level) && Dungeons.refuses(level,pos,((LevelChunk)(Object)this).getBlockState(pos),state)) ci.setReturnValue(null);
    }
}

@Mixin(Explosion.class)
abstract class MalakorExplosionMixin {
    @Shadow @Final private Level level;
    @Inject(method="finalizeExplosion",at=@At("HEAD"))
    private void arcane$preserveTerrain(boolean particles,CallbackInfo ci){
        if(MalakorDomain.inVoid(level) || Dungeons.inside(level)) ((Explosion)(Object)this).clearToBlow();
    }
}
