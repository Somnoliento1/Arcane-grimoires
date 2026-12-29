package com.arcanegrimoires.coliseum;

import com.arcanegrimoires.ArcaneSounds;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** The champion's own net. It takes no mana, so it also serves someone without a grimoire. */
public final class GladiatorNetItem extends Item {
    static final int COOLDOWN_TICKS = 300;

    GladiatorNetItem() { super(new Properties().durability(128).rarity(Rarity.RARE)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!SpellEffects.canAttack(player)) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide()) {
            var net = new GladiatorNetEntity(level, player);
            net.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, 1.5F, .3F);
            level.addFreshEntity(net);
            level.playSound(null, player, ArcaneSounds.NET_THROW, SoundSource.PLAYERS, 1, .9F);
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return material.is(Items.STRING); }
    @Override public int getEnchantmentValue() { return 1; }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires.gladiator_net.use", GladiatorNetEntity.HOLD_TICKS / 20,
                COOLDOWN_TICKS / 20).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.arcane_grimoires.gladiator_net.boss").withStyle(ChatFormatting.GRAY));
    }
}
