package com.arcanegrimoires.mixin;

import com.arcanegrimoires.magic.BookUtility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.ArrayList;
import java.util.List;

@Mixin(Block.class)
abstract class UtilityMiningMixin {
    @ModifyExpressionValue(method="dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private static List<ItemStack> arcane$extraOre(List<ItemStack> drops, BlockState state, Level level,
            BlockPos pos, BlockEntity block, Entity entity, ItemStack tool) {
        if (entity instanceof ServerPlayer p && p.getY()<50 && !p.isCreative() && block==null &&
                !tool.isEmpty() && BookUtility.active(p,"primordial_stone") && BookUtility.stone(state)
                && !BookUtility.enchanted(p,tool,Enchantments.SILK_TOUCH) && p.getRandom().nextInt(100)<15) {
            var doubled=new ArrayList<>(drops);
            for (var stack:drops) doubled.add(stack.copy());
            return doubled;
        }
        return drops;
    }
}
