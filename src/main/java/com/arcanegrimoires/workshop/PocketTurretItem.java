package com.arcanegrimoires.workshop;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.metallurgy.Metallurgy;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** Unfolds a turret on the ground. The item stays in the hand and winds itself up again. */
public final class PocketTurretItem extends Item {
    static final int COOLDOWN_TICKS = 1800;

    PocketTurretItem() { super(new Properties().durability(48).rarity(Rarity.RARE)); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || !SpellEffects.canAttack(player) || player.getCooldowns().isOnCooldown(this)) return InteractionResult.FAIL;
        var level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        BlockPos feet = level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty() ? clicked : clicked.relative(context.getClickedFace());
        Vec3 spot = Vec3.atBottomCenterOf(feet);
        if (!level.noCollision(ArcaneEntities.POCKET_TURRET.getSpawnAABB(spot.x, spot.y, spot.z))) return InteractionResult.FAIL;
        if (level instanceof ServerLevel) {
            var turret = new PocketTurretEntity(ArcaneEntities.POCKET_TURRET, level);
            turret.deploy(player, spot, context.getRotation());
            level.addFreshEntity(turret);
            context.getItemInHand().hurtAndBreak(1, player, LivingEntity.getSlotForHand(context.getHand()));
        }
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return material.is(Metallurgy.STEEL); }
    @Override public int getEnchantmentValue() { return 1; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires.pocket_turret.use", PocketTurretEntity.LIFE_TICKS / 20, COOLDOWN_TICKS / 20).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.arcane_grimoires.pocket_turret.aim").withStyle(ChatFormatting.GRAY));
    }
}
