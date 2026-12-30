package com.arcanegrimoires.workshop;

import com.arcanegrimoires.coliseum.GladiatorNetEntity;
import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.metallurgy.Metallurgy;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Fires a hook that reels its owner to a wall, or a small creature to its owner. */
public final class SteamGrappleItem extends Item {
    static final int COOLDOWN_TICKS = 40;

    SteamGrappleItem() { super(new Properties().durability(250).rarity(Rarity.RARE)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!SpellEffects.canAttack(player) || player.isPassenger() || GladiatorNetEntity.holds(player)) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide()) {
            var hook = new GrappleHookEntity(level, player);
            hook.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, GrappleHookEntity.SPEED, 0);
            level.addFreshEntity(hook);
            level.playSound(null, player, SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, .9F, .7F);
            level.playSound(null, player, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, .25F, 1.6F);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return material.is(Metallurgy.STEEL); }
    @Override public int getEnchantmentValue() { return 1; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires.steam_grapple.use", (int) GrappleHookEntity.RANGE).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.arcane_grimoires.steam_grapple.mob").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.arcane_grimoires.steam_grapple.sneak").withStyle(ChatFormatting.GRAY));
    }
}
