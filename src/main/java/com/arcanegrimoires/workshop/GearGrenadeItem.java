package com.arcanegrimoires.workshop;

import com.arcanegrimoires.magic.SpellEffects;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Bursts on contact into flying gears. It breaks no blocks. */
public final class GearGrenadeItem extends Item {
    GearGrenadeItem() { super(new Properties().stacksTo(16).rarity(Rarity.UNCOMMON)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!SpellEffects.canAttack(player)) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide()) {
            var grenade = new GearGrenadeEntity(level, player);
            grenade.setItem(stack);
            grenade.shootFromRotation(player, player.getXRot(), player.getYRot(), -8, 1.05F, .4F);
            level.addFreshEntity(grenade);
            level.playSound(null, player, SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, .7F, .6F);
        }
        player.getCooldowns().addCooldown(this, 16);
        stack.consume(1, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.arcane_grimoires.gear_grenade.use", (int) GearGrenadeEntity.DAMAGE).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.arcane_grimoires.gear_grenade.blocks").withStyle(ChatFormatting.GRAY));
    }
}
